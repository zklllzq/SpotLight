package com.xmankevin.lightspot.data.podcast.generation

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.podcast.PodcastRunner
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import com.xmankevin.lightspot.data.prefs.PodcastScriptOrigin
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastSynthesisOrigin
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.TtsAudioWithRounds
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.fakes.FakeVectorStore
import com.xmankevin.lightspot.util.audio.AudioEncoder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.sin

/**
 * [PodcastService] 特征化：真实 DataStore（Robolectric）+ 真实 [InferenceTaskCoordinator] + 真实 M4A 编码，
 * 只把 LLM 改写 / TTS / 云端生成（[PodcastRunner]）、端侧队列、资讯仓库与全文引擎换成 fake，
 * 驱动「生成一条文章播客」主路径并锁定 PodcastEntry 落库形态。
 *
 * 可注入边界：TTS 与 LLM 均经 [PodcastServiceRuntime.aiRunners]（[PodcastRunner]）进入，
 * 系统 TTS native 不在本测试内执行。
 */
@RunWith(RobolectricTestRunner::class)
class PodcastServiceCharacterizationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fakeScript = "这是一段由测试注入的播客脚本。它足够长，能让系统 TTS 与 M4A 编码链路跑完整段流程。"

    private class Rig(
        val service: PodcastService,
        val podcastDataStore: PodcastDataStore,
        val onDeviceLlmDataStore: OnDeviceLlmDataStore,
        val volcEngineTtsDataStore: VolcEngineTtsDataStore,
        val coordinator: InferenceTaskCoordinator,
        val podcastRunner: PodcastRunner,
        val statusHistory: List<PodcastStatus>,
        val rebuildRequests: List<String>,
    )

    private fun articleItem(link: String) = FeedItem(
        title = "测试文章标题",
        link = link,
        description = "测试文章 RSS 描述正文，用于播客改写输入。",
        pubDate = "",
        source = "测试源",
    )

    private fun articleEntry(link: String, style: PodcastStyle = PodcastStyle.SINGLE_NARRATE) = PodcastEntry(
        id = "podcast-" + UUID.randomUUID().toString().take(8),
        type = PodcastType.ARTICLE,
        style = style,
        title = "测试文章标题",
        articleLink = link,
        articleTitle = "测试文章标题",
        articleSource = "测试源",
        status = PodcastStatus.GENERATING,
        createdAt = System.currentTimeMillis(),
    )

    /** 0.5s 低幅正弦 16-bit LE 单声道 PCM，足以让 M4A 编码器产出可读容器。 */
    private fun fakePcm(sampleRate: Int = AudioEncoder.DEFAULT_SAMPLE_RATE): ByteArray {
        val samples = sampleRate / 2
        val pcm = ByteArray(samples * 2)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        repeat(samples) { i ->
            buf.putShort((sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 6000).toInt().toShort())
        }
        return pcm
    }

    private fun buildRig(link: String, modelChoice: String): Rig = runBlocking {
        val podcastDataStore = PodcastDataStore(context, ListSqlStore(context))
        val settings = PodcastSettingsDataStore(context)
        val volc = VolcEngineTtsDataStore(context)
        val onDeviceLlm = OnDeviceLlmDataStore(context)
        val deepSeek = DeepSeekDataStore(context)
        onDeviceLlm.setModelChoiceForCapability(com.xmankevin.lightspot.data.prefs.AiCapability.PODCAST, modelChoice)
        settings.setHardwareAacEncodingEnabled(false)

        val coordinator = InferenceTaskCoordinator()
        val router = mockk<LlmTaskRouter>()
        every { router.dataStore } returns onDeviceLlm
        val podcastRunner = mockk<PodcastRunner>()
        val aiRunners = mockk<AiCapabilityRunners>()
        every { aiRunners.podcast } returns podcastRunner
        val onDeviceTaskQueue = mockk<OnDeviceTaskQueue>()
        coEvery {
            onDeviceTaskQueue.runPodcast<PodcastEntry>(any(), any(), any(), any(), any(), any())
        } coAnswers { arg<suspend () -> PodcastEntry>(5).invoke() }
        val feedRepository = mockk<FeedRepository>()
        coEvery { feedRepository.getCachedOnly() } returns listOf(articleItem(link))
        coEvery { feedRepository.getArticleBlockCache(any()) } returns null
        coEvery { feedRepository.descriptionHtmlOf(any()) } returns null
        coEvery { feedRepository.getTranslationCache(any()) } returns null
        val articleContentEngine = mockk<ArticleContentEngine>()
        coEvery { articleContentEngine.fetchFullTextFromNetwork(any()) } returns null

        val statusHistory = mutableListOf<PodcastStatus>()
        val rebuildRequests = mutableListOf<String>()
        val runtime = PodcastServiceRuntime(
            stores = PodcastServiceStores(
                podcastDataStore = podcastDataStore,
                podcastSettingsDataStore = settings,
                volcEngineTtsDataStore = volc,
                onDeviceLlmDataStore = onDeviceLlm,
                deepSeekDataStore = deepSeek,
                inboxTriageDataStore = InboxTriageDataStore(context, ListSqlStore(context)),
                favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(context, ListSqlStore(context)),
                articleInsightDataStore = ArticleInsightDataStore(context),
                vectorStore = FakeVectorStore(),
            ),
            inferenceTaskCoordinator = coordinator,
            onDeviceEmbedding = mockk<OnDeviceEmbedding>(relaxed = true),
            llmTaskRouterProvider = { router },
            aiRunnersProvider = { aiRunners },
            onDeviceTaskQueueProvider = { onDeviceTaskQueue },
            feedRepositoryProvider = { feedRepository },
            articleContentEngineProvider = { articleContentEngine },
            requestArticleDetailSnapshotRebuild = { rebuiltLink ->
                rebuildRequests += rebuiltLink
                // savePodcastEntry 先落库再回调：此处读到的即刚写入的状态，构成状态序列
                runBlocking {
                    podcastDataStore.getAll().first().filter { it.articleLink == rebuiltLink }
                        .maxByOrNull { it.createdAt }?.status?.let { statusHistory += it }
                }
            },
        )
        val service = PodcastService(
            context = context,
            foregroundTaskExecutor = mockk<ForegroundTaskExecutor>(relaxed = true),
            runtime = runtime,
        )
        Rig(service, podcastDataStore, onDeviceLlm, volc, coordinator, podcastRunner, statusHistory, rebuildRequests)
    }

    private fun stubOnDeviceRewriteAndTts(runner: PodcastRunner, script: String = fakeScript) {
        coEvery {
            runner.rewriteContentForPodcast(any(), any(), any(), any(), any(), any())
        } coAnswers { Result.success(com.xmankevin.lightspot.data.llm.podcast.PodcastScriptGeneration(script)) }
        coEvery {
            runner.synthesizeSpeechWithRounds(any(), any(), any(), any(), any())
        } coAnswers {
            val text = firstArg<String>()
            val onRoundPcm = arg<(suspend (Int, ByteArray, Long, Int) -> Unit)?>(4)
            val pcm = fakePcm()
            onRoundPcm?.invoke(0, pcm, 500L, pcm.size)
            Result.success(
                TtsAudioWithRounds(
                    pcm = ByteArray(0),
                    sampleRate = AudioEncoder.DEFAULT_SAMPLE_RATE,
                    rounds = listOf(PodcastRoundInfo(roundId = "r0", speaker = "narrator", text = text, audioByteSize = pcm.size.toLong())),
                    encodedTotalPcmBytes = pcm.size.toLong(),
                ),
            )
        }
    }

    private suspend fun stored(rig: Rig, id: String): PodcastEntry? =
        rig.podcastDataStore.getAll().first().firstOrNull { it.id == id }

    /** 排空主线程队列，避免 Robolectric UnExecutedRunnables 掩盖断言。 */
    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun onDeviceArticlePodcast_generatingThenSuccess_persistsRelativeM4aPathAndScript() = runBlocking {
        val link = "https://lightspot.test/podcast/on-device"
        val rig = buildRig(link, ModelChoice.ALWAYS_ON_DEVICE)
        stubOnDeviceRewriteAndTts(rig.podcastRunner)
        val entry = articleEntry(link)

        val result = rig.service.generatePodcast(entry)
        idleMain()

        assertEquals(result.failureReason, PodcastStatus.SUCCESS, result.status)
        assertEquals(listOf(PodcastStatus.GENERATING, PodcastStatus.SUCCESS), rig.statusHistory)
        assertEquals(listOf(link, link), rig.rebuildRequests)

        val saved = stored(rig, entry.id)
        assertNotNull(saved)
        saved!!
        assertEquals(PodcastStatus.SUCCESS, saved.status)
        assertEquals(PodcastStyle.SINGLE_NARRATE, saved.style)
        assertEquals(fakeScript, saved.script)
        assertEquals(PodcastScriptOrigin.ON_DEVICE_LLM, saved.scriptOrigin)
        assertEquals(PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE, saved.synthesisOrigin)
        assertNull(saved.failureReason)
        // SUCCESS 以入参 entry.copy 落库，不把 GENERATING 快照里的 generationStartedAt 带回（现网契约）
        assertEquals(0L, saved.generationStartedAt)
        assertEquals(listOf("r0"), saved.rounds?.map { it.roundId })

        // 音频路径以 filesDir 相对形式落库，且文件真实存在、达到最小可读容器大小
        assertEquals("podcasts/${entry.id}.m4a", saved.audioFilePath)
        val media = File(context.filesDir, saved.audioFilePath!!)
        assertTrue("M4A 应已写盘：${media.path}", media.isFile)
        assertTrue("M4A 应 ≥256B（SUCCESS 入库前断言）", media.length() >= 256L)
        assertTrue("时长应由 PCM 推得（>0）", (saved.audioDurationMs ?: 0L) > 0L)
        assertNotNull("intro 铺底应写入 preRoundAudioBytes", saved.preRoundAudioBytes)

        coVerify(exactly = 1) { rig.podcastRunner.rewriteContentForPodcast(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { rig.podcastRunner.synthesizeSpeechWithRounds(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) {
            rig.podcastRunner.runCloudPodcastGeneration(
                content = any(),
                style = any(),
                maxChars = any(),
                taskType = any(),
                apiKey = any(),
                volcAccount = any(),
                speed = any(),
                reportTaskId = any(),
                doubaoOnlyDebug = any(),
                topicQuery = any(),
                topicTags = any(),
                dailyBroadcast = any(),
            )
        }
    }

    @Test
    fun onDeviceArticlePodcast_rewriteFailure_persistsFailedWithReason_andWritesNoAudio() = runBlocking {
        val link = "https://lightspot.test/podcast/rewrite-fail"
        val rig = buildRig(link, ModelChoice.ALWAYS_ON_DEVICE)
        coEvery {
            rig.podcastRunner.rewriteContentForPodcast(any(), any(), any(), any(), any(), any())
        } coAnswers { Result.failure(RuntimeException("端侧改写失败（测试注入）")) }
        val entry = articleEntry(link)

        val result = rig.service.generatePodcast(entry)
        idleMain()

        assertEquals(PodcastStatus.FAILED, result.status)
        assertEquals("端侧改写失败（测试注入）", result.failureReason)
        assertEquals(0L, result.generationStartedAt)
        assertEquals(listOf(PodcastStatus.GENERATING, PodcastStatus.FAILED), rig.statusHistory)

        val saved = stored(rig, entry.id)
        assertNotNull(saved)
        assertEquals(PodcastStatus.FAILED, saved!!.status)
        assertEquals("端侧改写失败（测试注入）", saved.failureReason)
        assertNull(saved.audioFilePath)
        assertFalse(File(context.filesDir, "podcasts/${entry.id}.m4a").exists())
        coVerify(exactly = 0) { rig.podcastRunner.synthesizeSpeechWithRounds(any(), any(), any(), any(), any()) }
    }

    @Test
    fun cloudDualPodcast_capabilityDisabledAtRunner_persistsFailedWithGateMessage() = runBlocking {
        val link = "https://lightspot.test/podcast/capability-off"
        val rig = buildRig(link, ModelChoice.CLOUD_ONLY)
        rig.volcEngineTtsDataStore.setAccount(
            VolcEngineTtsDataStore.SavedAccount("test-volc-key", "test-app", "test-ak", "test-inst"),
        )
        coEvery {
            rig.podcastRunner.runCloudPodcastGeneration(
                content = any(),
                style = any(),
                maxChars = any(),
                taskType = any(),
                apiKey = any(),
                volcAccount = any(),
                speed = any(),
                reportTaskId = any(),
                doubaoOnlyDebug = any(),
                topicQuery = any(),
                topicTags = any(),
                dailyBroadcast = any(),
            )
        } coAnswers { Result.failure(AiCapabilityDisabledException()) }
        val entry = articleEntry(link, style = PodcastStyle.SINGLE_NARRATE)

        val result = rig.service.generatePodcast(entry)
        idleMain()

        // 纯云端强制双人；Runner 门禁拒绝后条目按 FAILED 落库并透出门禁文案
        assertEquals(PodcastStatus.FAILED, result.status)
        assertEquals(AiCapabilityDisabledException().message, result.failureReason)
        assertEquals(listOf(PodcastStatus.GENERATING, PodcastStatus.FAILED), rig.statusHistory)
        val saved = stored(rig, entry.id)
        assertEquals(PodcastStatus.FAILED, saved?.status)
        assertNull(saved?.audioFilePath)
        assertFalse(File(context.filesDir, "podcasts/${entry.id}.mp3").exists())
        coVerify(exactly = 1) {
            rig.podcastRunner.runCloudPodcastGeneration(
                content = any(),
                style = PodcastStyle.DUAL_DIALOGUE,
                maxChars = any(),
                taskType = any(),
                apiKey = any(),
                volcAccount = match { it.apiKey == "test-volc-key" },
                speed = any(),
                reportTaskId = entry.id,
                doubaoOnlyDebug = any(),
                topicQuery = any(),
                topicTags = any(),
                dailyBroadcast = any(),
            )
        }
        coVerify(exactly = 0) { rig.podcastRunner.rewriteContentForPodcast(any(), any(), any(), any(), any(), any()) }
    }

    /**
     * 无 NET_CAPABILITY_INTERNET → [PodcastService.isNetworkAvailable] 为 false；
     * [ModelChoice.ON_DEVICE_WHEN_OFFLINE] 走端侧并强制单人播报。
     */
    @Test
    fun onDeviceWhenOffline_withoutNetwork_routesOnDevice_andCorrectsStyleToSingleNarrate() = runBlocking {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        assertTrue(
            "须无 INTERNET 能力才能稳定覆盖无网分支（Robolectric 可能给非 null activeNetwork）",
            caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        )
        val link = "https://lightspot.test/podcast/offline"
        val rig = buildRig(link, ModelChoice.ON_DEVICE_WHEN_OFFLINE)
        stubOnDeviceRewriteAndTts(rig.podcastRunner)
        val entry = articleEntry(link, style = PodcastStyle.DUAL_DIALOGUE)

        val result = rig.service.generatePodcast(entry)
        idleMain()

        assertEquals(PodcastStatus.SUCCESS, result.status)
        assertEquals("无网络时端侧：双人条目须校正为单人播报", PodcastStyle.SINGLE_NARRATE, result.style)
        assertEquals(PodcastScriptOrigin.ON_DEVICE_LLM, result.scriptOrigin)
        assertEquals(PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE, result.synthesisOrigin)
        assertEquals("podcasts/${entry.id}.m4a", result.audioFilePath)
        coVerify(exactly = 0) {
            rig.podcastRunner.runCloudPodcastGeneration(
                content = any(),
                style = any(),
                maxChars = any(),
                taskType = any(),
                apiKey = any(),
                volcAccount = any(),
                speed = any(),
                reportTaskId = any(),
                doubaoOnlyDebug = any(),
                topicQuery = any(),
                topicTags = any(),
                dailyBroadcast = any(),
            )
        }
    }
}
