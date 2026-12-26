package com.xmankevin.lightspot.data.podcast.generation

import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialMissingException
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.debugpack.podcastCloudUsesDoubaoOnly
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.llm.CloudPodcastGenResult
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolvePodcastHybridCloudPipelineLabel
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.podcast.PodcastInferenceStages
import com.xmankevin.lightspot.data.llm.podcast.PodcastWebSearchPolicy
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.inference.TtsStageRecorder
import com.xmankevin.lightspot.data.llm.orchestration.inferenceArticleTitleForPodcast
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.podcast.PodcastAudioOriginPolicy
import com.xmankevin.lightspot.data.prefs.PodcastScriptOrigin
import com.xmankevin.lightspot.data.prefs.PodcastSynthesisOrigin
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.util.audio.AudioEncoder
import com.xmankevin.lightspot.native.SystemTtsService
import com.xmankevin.lightspot.data.podcast.PodcastIntroBed
import com.xmankevin.lightspot.data.prefs.TtsAudioWithRounds
import com.xmankevin.lightspot.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.File
import java.io.RandomAccessFile
import com.xmankevin.lightspot.data.source.DailySourceItemSelector
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.summary.MultiSummarySourceFormatter
import com.xmankevin.lightspot.data.insight.topic.TopicPodcastSourceMetaFormatter
import com.xmankevin.lightspot.data.insight.topic.TopicSourceMatcher
import com.xmankevin.lightspot.data.insight.topic.TopicSourceSelectionSupport
import com.xmankevin.lightspot.data.llm.podcast.PodcastScriptGeneration
import com.xmankevin.lightspot.data.llm.inference.taskFailed
/**
 * 播客生成服务：编排内容改写和 TTS 合成的完整管线。
 * 单人/双人支持：纯云端（火山引擎，正文截断直送豆包语音）、纯端侧（Main 改写 + 系统 TTS）、
 * 以及播客专用的「端云协同」（DeepSeek 脚本 + 系统 TTS + M4A，不经火山 TTS）。
 */
class PodcastService(
    private val context: Context,
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
    private val runtime: PodcastServiceRuntime,
) {
    private companion object {
        const val TAG = "PodcastService"
    }
    private val podcastDir = File(context.filesDir, "podcasts").apply { mkdirs() }
    private val systemTtsM4aEncoder = PodcastSystemTtsM4aEncoder(context)
    /**
     * 将已落盘的媒体路径规范成 **filesDir 相对路径**（如 `podcasts/xxx.m4a`）。
     *
     * 使用 canonical 路径做 [File.relativeTo]，避免符号链接或未规范路径导致的异常或出现 `../`；
     * 统一为 `/`，与各处 `File(filesDir, path)` 拼装一致。
     */
    private fun relativeAudioPathForPersist(mediaFile: File): String {
        val baseDir = context.filesDir.canonicalFile
        val target = mediaFile.canonicalFile
        val rel = target.relativeTo(baseDir).path.replace('\\', '/')
        if (rel.isBlank() || rel.startsWith("..")) {
            Log.e(TAG, "relativeAudioPathForPersist: 无法映射到 filesDir base=$baseDir target=$target rel=$rel")
            throw RuntimeException("播客音频路径无法映射到应用内部目录")
        }
        return rel
    }
    /**
     * 在写入 DataStore（SUCCESS）之前，先把文件系统元数据刷新到存储，减轻「条目已成功但播放端短时打开失败」的竞态。
     */
    private fun syncPodcastMediaToStorage(mediaFile: File) {
        runCatching {
            RandomAccessFile(mediaFile, "rwd").use { it.fd.sync() }
        }.onFailure { e ->
            Log.w(TAG, "syncPodcastMediaToStorage: ${mediaFile.path}", e)
        }
    }
    /** SUCCESS 入库前断言：必须为普通文件且达到最小可读容器大小，避免空白/半截文件却已标成功。 */
    private fun assertPodcastMediaReadyForPlayback(mediaFile: File) {
        if (!mediaFile.isFile) {
            throw RuntimeException("播客音频文件不存在: ${mediaFile.path}")
        }
        val len = mediaFile.length()
        if (len < 256L) {
            throw RuntimeException("播客音频文件异常短（${len}B），可能尚未写完或编码失败")
        }
    }
    /** 云端/端侧管线在 [savePodcastEntry] SUCCESS 之前的统一收口：flush + 校验 + 相对路径字符串。 */
    private fun persistedPathAfterLocalEncode(
        mediaFile: File,
        coordinator: InferenceTaskCoordinator,
        taskId: String,
    ): String {
        var relPath = ""
        PodcastInferenceStages.recordSave(coordinator, taskId) {
            syncPodcastMediaToStorage(mediaFile)
            assertPodcastMediaReadyForPlayback(mediaFile)
            relPath = relativeAudioPathForPersist(mediaFile)
        }
        return relPath
    }
    private suspend fun savePodcastEntry(dataStore: PodcastDataStore, entry: PodcastEntry) {
        dataStore.save(entry)
        if (entry.type == PodcastType.ARTICLE && entry.status == PodcastStatus.SUCCESS) {
            val link = entry.articleLink
            if (!link.isNullOrBlank()) {
                runtime.onArticlePodcastSaved(link, entry.articleTitle.orEmpty(), entry.articleSource.orEmpty())
            }
        }
        if (entry.type == PodcastType.ARTICLE) {
            val link = entry.articleLink
            if (!link.isNullOrBlank()) {
                runtime.requestArticleDetailSnapshotRebuild(link)
            }
        }
    }
    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Generate a podcast for the given entry.
     * Updates the entry status in PodcastDataStore as it progresses.
     */
    suspend fun generatePodcast(entry: PodcastEntry): PodcastEntry = withContext(Dispatchers.IO) {
        val dataStore = runtime.stores.podcastDataStore
        val settings = runtime.stores.podcastSettingsDataStore
        val useHardwareAac = settings.hardwareAacEncodingEnabled.first()
        val volcDs = runtime.stores.volcEngineTtsDataStore
        val coordinator = runtime.inferenceTaskCoordinator
        val llmTaskRouter = runtime.llmTaskRouter
        val podcastCloudDisplayLabel = llmTaskRouter.resolveCloudPipelineLabelForCapability(AiCapability.PODCAST)
        val podcastHybridPipelineLabel = llmTaskRouter.resolvePodcastHybridCloudPipelineLabel()

        val taskTypeLabel = when (entry.type) {
            PodcastType.ARTICLE -> "文章播客"
            PodcastType.DAILY -> "每日播客"
            PodcastType.TOPIC -> "话题播客"
        }
        val podcastChoiceForStyle = runtime.stores.onDeviceLlmDataStore.modelChoicePodcast.first()
        /** 本任务是否实际使用端侧转写：始终端侧，或无网络时端侧且当前无网。有网且「无网络时使用端侧」则走纯云端双人播客。 */
        val useOnDeviceRewrite = podcastChoiceForStyle == ModelChoice.ALWAYS_ON_DEVICE ||
            (podcastChoiceForStyle == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !isNetworkAvailable())
        // 纯云端（火山 PodcastTTS）仅双人对话；端云协同 / 端侧 / 无网端侧均为单人播报。
        val isPureCloudVolcTts = !useOnDeviceRewrite && podcastChoiceForStyle != ModelChoice.CLOUD_TEXT_SYSTEM_TTS
        val effectiveStyle = if (isPureCloudVolcTts) PodcastStyle.DUAL_DIALOGUE else PodcastStyle.SINGLE_NARRATE
        if (effectiveStyle != entry.style) {
            Log.i(TAG, "[播客] 风格与条目不一致，已按设置校正: entry.style=${entry.style} → effectiveStyle=$effectiveStyle（端侧转写=${useOnDeviceRewrite}）")
        }
        val backend = when {
            podcastChoiceForStyle == ModelChoice.CLOUD_ONLY -> "云端"
            podcastChoiceForStyle == ModelChoice.ON_DEVICE_WHEN_OFFLINE && isNetworkAvailable() -> "云端"
            else -> "端侧"
        }
        Log.i(TAG, "[播客] 任务开始编排: taskId=${entry.id}, type=$taskTypeLabel, backend=$backend, style=${entry.style}, effectiveStyle=$effectiveStyle")
        coordinator.setPodcastInfoForTask(entry.id, entry.type.name, effectiveStyle.name)
        // 推理列表卡片只由本方法登记：下面先 taskEnqueued，再 ensureTurnOrHeld 开工。
        // runPodcast(externalCoordinatorLifecycle = true) 的工人不得再 taskStarted/taskCompleted，
        // 否则离开资讯页后卡片会被二次开工打出队列，成功后也写不出历史。
        val doubaoOnlyDebug = podcastCloudUsesDoubaoOnly()

        try {
            val scriptLengthTier = when (entry.type) {
                PodcastType.ARTICLE -> settings.articleScriptLengthTier.first()
                PodcastType.DAILY -> settings.dailyScriptLengthTier.first()
                PodcastType.TOPIC -> settings.topicScriptLengthTier.first()
            }
            /** 脚本目标字数（字）：由用户档位决定，仅写入 prompt 引导成稿，不截断 gather 输入或 TTS 成稿。 */
            val maxChars = when (scriptLengthTier) {
                "brief" -> 1500
                "detailed" -> 6000
                else -> 3000
            }
            Log.i(TAG, "[播客] 参数: scriptLengthTier=$scriptLengthTier, maxChars=$maxChars")

            val isHybridCloudTextSystemTts =
                podcastChoiceForStyle == ModelChoice.CLOUD_TEXT_SYSTEM_TTS &&
                    effectiveStyle == PodcastStyle.SINGLE_NARRATE
            val useCloudInferenceTaskCard = when (effectiveStyle) {
                PodcastStyle.DUAL_DIALOGUE -> true
                PodcastStyle.SINGLE_NARRATE -> !useOnDeviceRewrite
            }
            val initialPodcastPhase = if (entry.type == PodcastType.TOPIC) {
                SummaryInferenceStages.PHASE_SOURCE_SELECTION
            } else if (useCloudInferenceTaskCard) {
                "生成中"
            } else {
                "收集素材⋯"
            }
            if (useCloudInferenceTaskCard) {
                enqueueCloudPodcastTask(
                    coordinator,
                    entry,
                    taskTypeLabel,
                    hybridBackend = isHybridCloudTextSystemTts,
                )
            } else {
                enqueueOnDevicePodcastTaskEarly(
                    coordinator = coordinator,
                    entry = entry,
                    taskTypeLabel = taskTypeLabel,
                )
            }
            val nowGen = System.currentTimeMillis()
            val generating = entry.copy(status = PodcastStatus.GENERATING, generationStartedAt = nowGen)
            savePodcastEntry(dataStore, generating)
            foregroundTaskExecutor.ensureTurnOrHeld(entry.id, initialPodcastPhase)

            val sourceMatchedItems: List<FeedItem>? = when (entry.type) {
                PodcastType.TOPIC -> selectTopicPodcastItems(
                    entry = entry,
                    coordinator = coordinator,
                    useOnDeviceRewrite = useOnDeviceRewrite,
                    isHybridCloudTextSystemTts = isHybridCloudTextSystemTts,
                    isPureCloudVolcTts = isPureCloudVolcTts,
                    podcastCloudDisplayLabel = podcastCloudDisplayLabel,
                )
                PodcastType.DAILY -> selectDailyPodcastItems(entry)
                else -> null
            }

            when (effectiveStyle) {
                PodcastStyle.DUAL_DIALOGUE -> {
                    val t0Gather = System.currentTimeMillis()
                    Log.i(TAG, "[播客-双人] 开始收集正文 (type=${entry.type})")
                    coordinator.updatePhase(entry.id, "收集素材⋯")
                    val sourceText = gatherSourceText(entry, sourceMatchedItems)
                    Log.i(TAG, "[播客-双人] gatherSourceText=${System.currentTimeMillis() - t0Gather}ms, 正文长度=${sourceText.length}")
                    if (sourceText.isBlank()) throw RuntimeException("无可用正文，请确认文章/每日/话题内容已加载")
                    val taskType = when (entry.type) {
                        PodcastType.ARTICLE -> LlmTaskRouter.TaskType.PODCAST_ARTICLE
                        PodcastType.DAILY -> LlmTaskRouter.TaskType.PODCAST_DAILY
                        PodcastType.TOPIC -> LlmTaskRouter.TaskType.PODCAST_TOPIC
                    }
                    // 双人对话仅「纯云端」（火山引擎多音色 TTS）支持；端云协同 / 纯端侧已在 effectiveStyle 处强制单人。
                    coordinator.updateModelPipeline(entry.id, "云端", CloudPipelineLabel.volcengineOnly())
                    Log.i(TAG, "[播客-云-双人] pipeline=${CloudPipelineLabel.volcengineOnly()}")
                    val volcAccount = volcDs.getAccount()
                    if (!volcAccount.isComplete) throw CloudCredentialMissingException.volc()
                    val deepSeekKey = runtime.stores.deepSeekDataStore.getEffectiveApiKey()
                            val cloudResult = runtime.aiRunners.podcast.runCloudPodcastGeneration(
                                content = sourceTextWithCloudSearch(sourceText, entry, sourceMatchedItems),
                                style = PodcastStyle.DUAL_DIALOGUE,
                                maxChars = maxChars,
                                taskType = taskType,
                                apiKey = deepSeekKey.takeIf { it.isNotBlank() },
                                volcAccount = volcAccount,
                                speed = 1f,
                                reportTaskId = entry.id,
                                doubaoOnlyDebug = doubaoOnlyDebug,
                                topicQuery = entry.topicQuery,
                                topicTags = entry.topicTags,
                                dailyBroadcast = entry.type == PodcastType.DAILY,
                            ).getOrThrow()
                    val dualMp3 = File(podcastDir, "${entry.id}.mp3")
                    dualMp3.writeBytes(cloudResult.audioBytes)
                    val audioRelPathDualMp3 = persistedPathAfterLocalEncode(dualMp3, coordinator, entry.id)
                    val durationMs = runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(dualMp3.absolutePath)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally {
                            retriever.release()
                        }
                    }.getOrElse { 0L }
                    Log.i(TAG, "[播客-云-双人] 已写入 MP3: ${dualMp3.absolutePath}, durationMs=$durationMs")
                    val success = TopicPodcastSourceMetaFormatter.applyTopicSourceMeta(
                        entry.copy(
                            status = PodcastStatus.SUCCESS,
                            style = effectiveStyle,
                            script = cloudResult.script,
                            rounds = cloudResult.rounds.ifEmpty { null },
                            preRoundAudioBytes = cloudResult.preRoundAudioBytes,
                            audioFilePath = audioRelPathDualMp3,
                            audioDurationMs = durationMs,
                            generatedAt = System.currentTimeMillis(),
                            scriptOrigin = PodcastScriptOrigin.CLOUD_LLM,
                            synthesisOrigin = PodcastSynthesisOrigin.VOLC_CLOUD_DUAL,
                            generatedByVersionCode = maxOf(BuildConfig.VERSION_CODE, 14807),
                            introAssetVersion = PodcastIntroBed.ASSET_VERSION,
                            narrationStartMs = null,
                        ),
                        sourceMatchedItems,
                    )
                    savePodcastEntry(dataStore, success)
                    success
                }

                PodcastStyle.SINGLE_NARRATE -> {
                    val t0Single = System.currentTimeMillis()
                    Log.i(TAG, "[播客] 单人播报: 开始收集正文 (type=${entry.type})，送入改写的正文不设上限")
                    coordinator.updatePhase(entry.id, "收集素材⋯")
                    val sourceText = gatherSourceText(entry, sourceMatchedItems)
                    Log.i(TAG, "[播客] 阶段耗时: gatherSourceText=${System.currentTimeMillis() - t0Single}ms, 正文长度=${sourceText.length}")

                    if (!useOnDeviceRewrite) {
                        val taskType = when (entry.type) {
                            PodcastType.ARTICLE -> LlmTaskRouter.TaskType.PODCAST_ARTICLE
                            PodcastType.DAILY -> LlmTaskRouter.TaskType.PODCAST_DAILY
                            PodcastType.TOPIC -> LlmTaskRouter.TaskType.PODCAST_TOPIC
                        }
                        val pipelineDescCloud = when {
                            isHybridCloudTextSystemTts -> podcastHybridPipelineLabel
                            else -> CloudPipelineLabel.volcengineOnly()
                        }
                        val runModeLabel = if (isHybridCloudTextSystemTts) {
                            com.xmankevin.lightspot.data.llm.InferenceBackendLabels.HYBRID_BACKEND
                        } else {
                            "云端"
                        }
                        coordinator.updateModelPipeline(entry.id, runModeLabel, pipelineDescCloud)
                        Log.i(TAG, "[播客-云] pipeline=$pipelineDescCloud hybrid=$isHybridCloudTextSystemTts")
                        val deepSeekKey = runtime.stores.deepSeekDataStore.getEffectiveApiKey()
                        val speed = settings.playbackSpeed.first()
                        if (isHybridCloudTextSystemTts) {
                            if (deepSeekKey.isBlank()) {
                                throw CloudCredentialMissingException.deepSeek()
                            }
                            val successEntry = runtime.llmTaskRouter.reportCloudTask(
                                taskType = "播客（单人云端）",
                                articleTitle = inferenceArticleTitleForPodcast(entry) ?: entry.title,
                                articleLink = entry.articleLink,
                                taskIdOverride = entry.id,
                                cloudPipelineDescription = podcastHybridPipelineLabel,
                            ) {
                                withContext(Dispatchers.IO) {
                                    try {
                                        coordinator.updatePhase(entry.id, "云端改写脚本⋯")
                                        val scriptGeneration = runtime.aiRunners.podcast.generateCloudPodcastDeepSeekScript(
                                            content = sourceTextWithCloudSearch(sourceText, entry, sourceMatchedItems),
                                            style = PodcastStyle.SINGLE_NARRATE,
                                            maxChars = maxChars,
                                            apiKey = deepSeekKey,
                                            doubaoOnlyDebug = false,
                                            topicQuery = entry.topicQuery,
                                            topicTags = entry.topicTags,
                                        ).getOrThrow()
                                        val script = scriptGeneration.script
                                        coordinator.updatePhase(entry.id, "语音合成中")
                                        val speakerId = runtime.stores.onDeviceLlmDataStore.podcastSingleVoice.first()
                                        val ttsRecorder = TtsStageRecorder(
                                            coordinator,
                                            entry.id,
                                            context,
                                            "播客（单人云端）",
                                        )
                                        val m4aFile = File(podcastDir, "${entry.id}.m4a")
                                        var pack: TtsAudioWithRounds? = null
                                        val encodeOutcome = systemTtsM4aEncoder.encodeSystemTtsToM4a(
                                            m4aFile = m4aFile,
                                            sampleRate = AudioEncoder.DEFAULT_SAMPLE_RATE,
                                            useHardwareAac = useHardwareAac,
                                            coordinator = coordinator,
                                            taskId = entry.id,
                                            podcastType = entry.type,
                                        ) { emit ->
                                            pack = runtime.aiRunners.podcast.synthesizeSpeechWithRounds(
                                                script,
                                                speakerId,
                                                ttsStageRecorder = ttsRecorder,
                                                onRoundPcm = { _, pcm, _, _ -> emit(pcm) },
                                            ).getOrThrow()
                                        }
                                        if (!encodeOutcome.success) {
                                            return@withContext Result.failure(RuntimeException("M4A 编码失败"))
                                        }
                                        val audioPack = pack ?: return@withContext Result.failure(RuntimeException("TTS 合成失败"))
                                        Log.i(
                                            TAG,
                                            "[播客-云-端云协同] 已写入 M4A: ${m4aFile.absolutePath}, durationMs=${encodeOutcome.durationMs}, 总耗时=${System.currentTimeMillis() - t0Single}ms",
                                        )
                                        val success = TopicPodcastSourceMetaFormatter.applyTopicSourceMeta(
                                            entry.copy(
                                                status = PodcastStatus.SUCCESS,
                                                style = effectiveStyle,
                                                script = script,
                                                scriptPromptVersion = scriptGeneration.promptVersion,
                                                rounds = audioPack.rounds.ifEmpty { null },
                                                preRoundAudioBytes = encodeOutcome.preRoundAudioBytes,
                                                audioFilePath = persistedPathAfterLocalEncode(m4aFile, coordinator, entry.id),
                                                audioDurationMs = encodeOutcome.durationMs,
                                                generatedAt = System.currentTimeMillis(),
                                                scriptOrigin = PodcastScriptOrigin.CLOUD_LLM,
                                                synthesisOrigin = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
                                                generatedByVersionCode = maxOf(BuildConfig.VERSION_CODE, 14807),
                                                introAssetVersion = PodcastIntroBed.ASSET_VERSION,
                                                narrationStartMs = PodcastAudioOriginPolicy.narrationStartMsFromPreRoundBytes(
                                                    encodeOutcome.preRoundAudioBytes,
                                                    AudioEncoder.DEFAULT_SAMPLE_RATE,
                                                ),
                                            ),
                                            sourceMatchedItems,
                                        )
                                        savePodcastEntry(dataStore, success)
                                        Result.success(success)
                                    } catch (e: Exception) {
                                        Result.failure(e)
                                    }
                                }
                            }.getOrThrow()
                            successEntry
                        } else {
                            throw RuntimeException(
                                "纯云端播客仅支持双人对话；请在「AI 能力管理 → AI 播客」选择端云协同或端侧模式以使用单人播报",
                            )
                        }
                    } else {
                        // 纯端侧（改写 + TTS 均在端侧）：通过 OnDeviceTaskQueue 入队；Debug 版本不设超时以测试实际耗时
                        val t0OnDevice = System.currentTimeMillis()
                        val pipelineTimeoutMs = when (scriptLengthTier) {
                            "brief" -> 16 * 60_000L
                            "detailed" -> 25 * 60_000L
                            else -> 20 * 60_000L
                        }
                        val success = runtime.onDeviceTaskQueue.runPodcast(
                            articleTitle = entry.articleTitle,
                            articleLink = entry.articleLink,
                            taskIdOverride = entry.id,
                            taskTypeLabel = taskTypeLabel,
                            externalCoordinatorLifecycle = true,
                        ) {
                            coordinator.updateModelPipeline(entry.id, backend, "Main → TTS")
                            Log.i(TAG, "[播客-端侧] runLabel=$backend, pipeline=Main → TTS")
                            val runBlock: suspend () -> PodcastEntry = {
                                Log.i(TAG, "[播客-端侧] 队列中执行: 开始文案改写")
                                val t0Rewrite = System.currentTimeMillis()
                                val scriptGeneration = rewriteForPodcast(sourceText, entry, maxChars)
                                val script = scriptGeneration.script
                                // 勿调用 reportModelPipelineForTask：JNI 在 draft+main 同载时会报 draftmodel，卡片会误显示 Draft→Main→TTS；播客改写语义为 Main→TTS（见块首 updateModelPipeline）
                                Log.i(TAG, "[播客-端侧] 阶段耗时: rewriteForPodcast=${System.currentTimeMillis() - t0Rewrite}ms, 脚本长度=${script.length}")
                                Log.i(TAG, "[播客-端侧] 开始 TTS 合成")
                                val speakerId = runtime.stores.onDeviceLlmDataStore.podcastSingleVoice.first()
                                val t0Tts = System.currentTimeMillis()
                                val ttsRecorder = TtsStageRecorder(
                                    coordinator,
                                    entry.id,
                                    context,
                                    taskTypeLabel,
                                )
                                val m4aFile = File(podcastDir, "${entry.id}.m4a")
                                var pack: TtsAudioWithRounds? = null
                                val encodeOutcome = systemTtsM4aEncoder.encodeSystemTtsToM4a(
                                    m4aFile = m4aFile,
                                    sampleRate = AudioEncoder.DEFAULT_SAMPLE_RATE,
                                    useHardwareAac = useHardwareAac,
                                    coordinator = coordinator,
                                    taskId = entry.id,
                                    podcastType = entry.type,
                                ) { emit ->
                                    pack = runtime.aiRunners.podcast.synthesizeSpeechWithRounds(
                                        script,
                                        speakerId,
                                        ttsStageRecorder = ttsRecorder,
                                        onRoundPcm = { _, pcm, _, _ -> emit(pcm) },
                                    ).getOrThrow()
                                }
                                val audioPack = pack ?: throw RuntimeException("TTS 合成失败")
                                Log.i(
                                    TAG,
                                    "[播客-端侧] 阶段耗时: TTS+M4A=${System.currentTimeMillis() - t0Tts}ms, " +
                                        "monoPcmBytes=${encodeOutcome.totalMonoPcmBytes}, sampleRate=${audioPack.sampleRate}, " +
                                        "字幕段=${audioPack.rounds.size}, 总耗时=${System.currentTimeMillis() - t0OnDevice}ms, path=${m4aFile.absolutePath}",
                                )
                                if (!encodeOutcome.success) throw RuntimeException("M4A 编码失败")
                                TopicPodcastSourceMetaFormatter.applyTopicSourceMeta(
                                    entry.copy(
                                        status = PodcastStatus.SUCCESS,
                                        style = effectiveStyle,
                                        script = script,
                                        scriptPromptVersion = scriptGeneration.promptVersion,
                                        rounds = audioPack.rounds.ifEmpty { null },
                                        preRoundAudioBytes = encodeOutcome.preRoundAudioBytes,
                                        audioFilePath = persistedPathAfterLocalEncode(m4aFile, coordinator, entry.id),
                                        audioDurationMs = encodeOutcome.durationMs,
                                        generatedAt = System.currentTimeMillis(),
                                        scriptOrigin = PodcastScriptOrigin.ON_DEVICE_LLM,
                                        synthesisOrigin = PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE,
                                        generatedByVersionCode = maxOf(BuildConfig.VERSION_CODE, 14807),
                                        introAssetVersion = PodcastIntroBed.ASSET_VERSION,
                                        narrationStartMs = PodcastAudioOriginPolicy.narrationStartMsFromPreRoundBytes(
                                            encodeOutcome.preRoundAudioBytes,
                                            AudioEncoder.DEFAULT_SAMPLE_RATE,
                                        ),
                                    ),
                                    sourceMatchedItems,
                                )
                            }
                            val pipelineResult = if (BuildConfig.DEBUG) runBlock() else withTimeoutOrNull(pipelineTimeoutMs) { runBlock() }
                            if (pipelineResult == null) {
                                throw RuntimeException("端侧播客生成超时（${pipelineTimeoutMs / 1000}秒），请稍后重试")
                            }
                            pipelineResult
                        }
                        savePodcastEntry(dataStore, success)
                        coordinator.taskCompleted(entry.id)
                        success
                    }
                }
            }
        } catch (e: CancellationException) {
            coordinator.taskCancelled(entry.id)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "[播客] 生成失败: taskId=${entry.id}, style=${entry.style}, error=${e.message}", e)
            coordinator.taskFailed(entry.id, e.message)
            fun isAuthError(msg: String?): Boolean {
                if (msg.isNullOrBlank()) return false
                val m = msg.lowercase()
                return m.contains("401") || m.contains("unauthorized") || m.contains("invalid api") || m.contains("api key")
            }
            val fullMsg = sequence { yield(e.message); var c = e.cause; while (c != null) { yield(c.message); c = c.cause } }.joinToString(" ").trim()
            val is404Ws = fullMsg.contains("'404") || fullMsg.contains(" 404 ")
            val is400Ws = fullMsg.contains("'400") || fullMsg.contains(" 400 ")
            val isResourceIdEmpty = fullMsg.contains("resource id empty", ignoreCase = true)
            val isEofAfterUpgrade = e is java.io.EOFException || fullMsg.contains("EOFException") || fullMsg.contains("EOF")
            val hint = when {
                e is HttpException && e.code() == 401 -> "播客文案改写使用的 DeepSeek API Key 无效或已过期，请到「设置 → 云端大模型」检查并重新保存 DeepSeek API Key"
                isResourceIdEmpty -> "播客语音需要资源 ID（文档：volc.service_type.10050）。若仍报错请到「设置 → 云端大模型」中检查火山引擎豆包语音配置"
                is404Ws -> "播客语音 WebSocket 请求地址返回 404，请对照火山引擎文档确认请求地址是否正确：https://www.volcengine.com/docs/6561/1668014"
                is400Ws -> "播客语音请求被拒绝（400），请对照文档检查请求格式与参数，或填写资源 ID：https://www.volcengine.com/docs/6561/1668014"
                isEofAfterUpgrade -> "播客语音连接在建立后被关闭，请检查「设置 → 云端大模型」中火山引擎 API Key、App-Key、App-Id、Access-Key 是否与控制台一致，或稍后重试"
                e.message?.contains("未配置", ignoreCase = true) == true -> e.message
                isAuthError(e.message) || isAuthError(e.cause?.message) || isAuthError(fullMsg) -> "API Key 无效或已过期，请到「设置 → 云端大模型」检查并重新保存 Key"
                e.message?.contains("端侧", ignoreCase = true) == true -> e.message
                else -> (e.message ?: e.toString())
            }
            Log.e(TAG, "Podcast generation failed for ${entry.id}: $hint", e)
            val failed = entry.copy(status = PodcastStatus.FAILED, failureReason = hint, generationStartedAt = 0L)
            savePodcastEntry(dataStore, failed)
            return@withContext failed
        }
    }

    private fun podcastMainModelPhaseLabel(
        useOnDeviceRewrite: Boolean,
        isHybridCloudTextSystemTts: Boolean,
        isPureCloudVolcTts: Boolean,
        podcastCloudDisplayLabel: String,
    ): String = when {
        useOnDeviceRewrite -> "Main"
        isHybridCloudTextSystemTts -> podcastCloudDisplayLabel
        isPureCloudVolcTts -> CloudPipelineLabel.VOLCENGINE_DISPLAY
        else -> podcastCloudDisplayLabel
    }

    private suspend fun selectDailyPodcastItems(entry: PodcastEntry): List<FeedItem> {
        val date = entry.dailyDate ?: return emptyList()
        val triageSnapshot = runtime.stores.inboxTriageDataStore.loadHomeDisplaySnapshot()
        return runtime.feedRepository.getDailySourceItemsForDate(date, triageSnapshot)
    }

    private suspend fun selectTopicPodcastItems(
        entry: PodcastEntry,
        coordinator: InferenceTaskCoordinator,
        useOnDeviceRewrite: Boolean,
        isHybridCloudTextSystemTts: Boolean,
        isPureCloudVolcTts: Boolean,
        podcastCloudDisplayLabel: String,
    ): List<FeedItem> = com.xmankevin.lightspot.data.llm.withInferenceContext(entry.id) {
        coordinator.updatePhase(entry.id, SummaryInferenceStages.PHASE_SOURCE_SELECTION)
        val query = entry.topicQuery ?: return@withInferenceContext emptyList()
        val matchTokens = TopicSourceMatcher.parseMatchTokensFromQueryAndTags(query, entry.topicTags)
        val triageSnapshot = runtime.stores.inboxTriageDataStore.loadHomeDisplaySnapshot()
        val candidates = DailySourceItemSelector.filterEligibleItems(
            runtime.feedRepository.getCachedOnly(),
            triageSnapshot,
        )
        val useEmbeddingKnn = TopicSourceSelectionSupport.prepareEmbeddingSelection(
            llmTaskRouter = runtime.llmTaskRouter,
            matchTokensNonEmpty = matchTokens,
            taskId = entry.id,
            coordinator = coordinator,
        )
        if (useEmbeddingKnn) {
            coordinator.markEmbeddingSummaryPipeline(
                entry.id,
                podcastMainModelPhaseLabel(
                    useOnDeviceRewrite,
                    isHybridCloudTextSystemTts,
                    isPureCloudVolcTts,
                    podcastCloudDisplayLabel,
                ),
            )
        }
        TopicSourceSelectionSupport.runTopicSelectionStages(
            taskId = entry.id,
            useEmbeddingKnn = useEmbeddingKnn,
            coordinator = coordinator,
        ) { stageRecorder ->
            TopicSourceMatcher.select(
                candidates = candidates,
                tokens = matchTokens,
                embedExtraTerms = emptyList(),
                vectorStore = runtime.stores.vectorStore,
                embedding = runtime.onDeviceEmbedding,
                cap = DailySourceItemSelector.DAILY_SOURCE_ITEM_CAP,
                stageRecorder = stageRecorder,
            )
        }
    }

    /** 收集正文，不设长度上限，供改写按用户档位产出限定字数的脚本。 */
    private suspend fun gatherSourceText(
        entry: PodcastEntry,
        sourceMatchedItems: List<FeedItem>? = null,
    ): String {
        val repo = runtime.feedRepository
        val items = repo.getCachedOnly()
        val coordinator = runtime.inferenceTaskCoordinator
        val result = when (entry.type) {
            PodcastType.ARTICLE -> {
                val link = entry.articleLink ?: return "".also { Log.w(TAG, "[播客] gatherSourceText: ARTICLE 无 articleLink") }
                val item = items.find { it.link == link }
                    ?: FeedItem(
                        link = link,
                        title = entry.articleTitle ?: entry.title,
                        description = "",
                        pubDate = entry.articlePubDate.orEmpty(),
                        source = entry.articleSource.orEmpty(),
                    )
                val built = ArticlePodcastSourceBuilder(repo, runtime.articleContentEngine, runtime.stores.favoriteAutoSummaryDataStore, runtime.stores.articleInsightDataStore).build(
                    item = item,
                    link = link,
                    onPhase = { phase -> runtime.inferenceTaskCoordinator.updatePhase(entry.id, phase) },
                )
                Log.d(
                    TAG,
                    "[播客] gatherSourceText: ARTICLE link=$link, sourceKind=${built.sourceKind}, " +
                        "synced=${built.syncedFromNetwork}, resultLen=${built.text.length}",
                )
                built.text
            }
            PodcastType.DAILY -> {
                val date = entry.dailyDate ?: ""
                val dayItems = sourceMatchedItems
                    ?: run {
                        val triageSnapshot = runtime.stores.inboxTriageDataStore.loadHomeDisplaySnapshot()
                        repo.getDailySourceItemsForDate(date, triageSnapshot)
                    }
                val raw = MultiSummarySourceFormatter.formatTitleDescription(dayItems)
                Log.d(TAG, "[播客] gatherSourceText: DAILY date=$date, items=${dayItems.size}, resultLen=${raw.length}")
                if (raw.isBlank()) Log.w(TAG, "[播客] gatherSourceText: DAILY 无当日文章，请先刷新首页加载该日资讯")
                raw
            }
            PodcastType.TOPIC -> {
                val query = entry.topicQuery ?: return "".also { Log.w(TAG, "[播客] gatherSourceText: TOPIC 无 topicQuery") }
                val matched = sourceMatchedItems
                    ?: return "".also { Log.w(TAG, "[播客] gatherSourceText: TOPIC 缺少预选材结果") }
                coordinator.updatePhase(entry.id, SummaryInferenceStages.PHASE_SOURCE_SELECTION)
                val header = buildString {
                    append("话题: $query")
                    entry.topicTags?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { tags ->
                        append("\n[话题标签: ${tags.joinToString(", ")}]")
                    }
                    append("\n\n")
                }
                val body = MultiSummarySourceFormatter.formatFavoriteSummarySource(
                    matched,
                    runtime.stores.favoriteAutoSummaryDataStore.getAll(),
                )
                val raw = header + body
                Log.d(
                    TAG,
                    "[播客] gatherSourceText: TOPIC query=$query, tags=${entry.topicTags?.size ?: 0}, " +
                        "matched=${matched.size}, resultLen=${raw.length}",
                )
                if (matched.isEmpty()) {
                    Log.w(TAG, "[播客] gatherSourceText: TOPIC 缓存中无匹配「$query」的文章，请先在首页或搜索中加载相关内容")
                }
                raw
            }
        }
        Log.i(TAG, "[播客] gatherSourceText 完成: type=${entry.type}, resultLen=${result.length}")
        return result
    }

    /**
     * 云端转写才补联网资料。端侧写稿不走这里。
     */
    private suspend fun sourceTextWithCloudSearch(
        sourceText: String,
        entry: PodcastEntry,
        items: List<FeedItem>?,
    ): String {
        val corpus = items.orEmpty()
            .map { "${it.title}\n${it.description}" }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(sourceText).filter { it.isNotBlank() } }
        val supplement = PodcastWebSearchPolicy.cloudSupplement(
            webSearchEnabled = runtime.stores.onDeviceLlmDataStore.webSearchEnabled.first(),
            deepSeekDataStore = runtime.stores.deepSeekDataStore,
            type = entry.type,
            topicQuery = entry.topicQuery,
            topicTags = entry.topicTags,
            articleTitle = entry.articleTitle ?: entry.title,
            corpusTexts = corpus,
        )
        return PodcastWebSearchPolicy.attach(sourceText, supplement)
    }

    /**
     * 使用 LLM 将内容改写为播客脚本。走 LlmTaskRouter（云端用 DeepSeek API Key，端侧用 SUMMARY 模型）。
     */
    private suspend fun rewriteForPodcast(content: String, entry: PodcastEntry, maxChars: Int): PodcastScriptGeneration {
        val onDeviceLlm = runtime.stores.onDeviceLlmDataStore
        val podcastChoice = onDeviceLlm.modelChoicePodcast.first()
        val useCloudRewrite = (podcastChoice == com.xmankevin.lightspot.data.prefs.ModelChoice.CLOUD_ONLY)
        Log.i(TAG, "[播客] rewriteForPodcast: contentLen=${content.length}, maxChars=$maxChars, 云端改写=$useCloudRewrite")
        // 云端改写只用用户保存的 DeepSeek Key；没填就失败，不回退任何内置值。
        val effectiveDeepSeekKey = runtime.stores.deepSeekDataStore.getEffectiveApiKey()
        if (useCloudRewrite && effectiveDeepSeekKey.isBlank()) {
            throw CloudCredentialMissingException.deepSeek()
        }
        val taskType = when (entry.type) {
            PodcastType.ARTICLE -> LlmTaskRouter.TaskType.PODCAST_ARTICLE
            PodcastType.DAILY -> LlmTaskRouter.TaskType.PODCAST_DAILY
            PodcastType.TOPIC -> LlmTaskRouter.TaskType.PODCAST_TOPIC
        }
        val result = runtime.aiRunners.podcast.rewriteContentForPodcast(
            content = content,
            maxChars = maxChars,
            apiKey = effectiveDeepSeekKey.takeIf { it.isNotBlank() },
            taskType = taskType,
            topicQuery = entry.topicQuery,
            topicTags = entry.topicTags,
        ).getOrThrow()
        Log.i(TAG, "[播客] rewriteForPodcast 完成: scriptLen=${result.script.length}, sourceLen=${content.length}, maxChars=$maxChars")
        return result
    }

    /**
     * 端侧播客：在选材/收集素材（含 Embedding 预载）前先入队，避免推理列表数秒无卡片。
     * [OnDeviceTaskQueue.runPodcast] 复用同一 taskId 时会跳过重复入队。
     */
    private fun enqueueOnDevicePodcastTaskEarly(
        coordinator: InferenceTaskCoordinator,
        entry: PodcastEntry,
        taskTypeLabel: String,
    ) {
        val snap = coordinator.queueState.value
        val tasksAhead = (snap.runningTasks + snap.queuedTasks).size
        coordinator.taskEnqueued(
            taskId = entry.id,
            taskType = taskTypeLabel,
            backend = "端侧",
            queuePosition = tasksAhead,
            articleTitle = inferenceArticleTitleForPodcast(entry) ?: entry.title,
            articleLink = entry.articleLink,
        )
    }
    /**
     * 云端播客：写入推理任务列表（不经 [OnDeviceTaskQueue]）。
     */
    private fun enqueueCloudPodcastTask(
        coordinator: InferenceTaskCoordinator,
        entry: PodcastEntry,
        taskTypeLabel: String,
        hybridBackend: Boolean = false,
    ) {
        coordinator.taskEnqueued(
            taskId = entry.id,
            taskType = taskTypeLabel,
            backend = if (hybridBackend) {
                com.xmankevin.lightspot.data.llm.InferenceBackendLabels.HYBRID_BACKEND
            } else "云端",
            queuePosition = 0,
            articleTitle = inferenceArticleTitleForPodcast(entry) ?: entry.title,
            articleLink = entry.articleLink,
        )
    }
}
