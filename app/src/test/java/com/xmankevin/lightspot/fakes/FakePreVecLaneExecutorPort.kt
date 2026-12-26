package com.xmankevin.lightspot.fakes

import android.content.Context
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.prevec.PreVecLane
import com.xmankevin.lightspot.data.llm.prevec.PreVecLaneExecutorPort
import com.xmankevin.lightspot.data.llm.prevec.PreVecLaneHost
import com.xmankevin.lightspot.data.llm.prevec.PreVecNotifierHost
import com.xmankevin.lightspot.data.llm.prevec.PreVecSchedulerHost
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex

/**
 * [PreVecLaneExecutorPort] 的可编程 fake：门控 / 让路 / 看门狗 / Embedding 加载均由测试拨档，
 * 并记录心跳、失败标记、历史落盘等副作用，供单车道行为断言。
 *
 * 与真实调度器一致的契约：[markPreVecLaneFailed] 会把车道状态写成 Failed（执行器随后据此退出）。
 */
internal class FakePreVecLaneExecutorPort(
    override val stores: PreVecSchedulerHost,
    override val runtime: PreVecLaneHost,
    override val notifier: PreVecNotifierHost,
) : PreVecLaneExecutorPort {

    data class HistoryFlush(
        val lane: PreVecLane,
        val totalLoadMs: Long,
        val encodeStageEvents: List<InferenceStageEvent>,
        val captureBatchIds: Set<String>,
        val batchProcessedItemCount: Int,
        val batchTotalDurationMs: Long,
    )

    override val preVectorizationMutex = Mutex()
    override var activePreVectorizationBatchJob: Job? = null
    override var diagnosticGateFailStreak: Int = 0

    // ── 可拨档行为 ──
    var paused = false
    var blockedByOnDeviceWork = false
    var gatesPassed = true
    var embeddingLoadOk = true
    var batchLimit = 10
    var cooldownMs = 0L
    var cooldownCalls = 0
    var loadedBackend = ""
    var watchdogStall: (phase: String) -> Boolean = { false }
    var niAwaitingLinks: Set<String> = emptySet()
    var needEnhanceCount: suspend (List<FeedItem>) -> Int = { 0 }

    // ── 副作用记录 ──
    val heartbeats = mutableListOf<String>()
    val failures = mutableListOf<Pair<PreVecLane, String>>()
    val historyFlushes = mutableListOf<HistoryFlush>()
    val embeddingEnsureLanes = mutableListOf<PreVecLane>()
    var encodeProgressTouches = 0
        private set
    var yieldClearCalls = 0
        private set
    var pausedClearCalls = 0
        private set
    var gateChecks = 0
        private set

    override fun isRunModePaused(): Boolean = paused

    override fun loadedEmbeddingBackend(): String = loadedBackend

    override fun touchSchedulerHeartbeat(phase: String) {
        heartbeats += phase
    }

    override fun touchLastPreVecEncodeProgress() {
        encodeProgressTouches++
    }

    override fun beginNativeFirstProgressWindow() = Unit

    override fun endNativeFirstProgressWindow() = Unit

    /** 暂停态等待：模拟外部把模式切回可运行（退后台 / 锁屏），不触发看门狗。 */
    override suspend fun awaitPreVectorizationPausedClear(phase: String): Boolean {
        pausedClearCalls++
        paused = false
        return false
    }

    override suspend fun awaitPreVectorizationGatesOrForceProceed(phase: String, gateFailStreak: Int): Boolean {
        gateChecks++
        return gatesPassed
    }

    /** 让路等待：模拟端侧任务结束，阻塞解除后返回 false（未触发看门狗）。 */
    override suspend fun awaitPreVectorizationYieldClear(phase: String): Boolean {
        yieldClearCalls++
        blockedByOnDeviceWork = false
        return false
    }

    override fun checkPreVectorizationWatchdogStall(phase: String): Boolean = watchdogStall(phase)

    override suspend fun currentPreVectorizationCooldownMs(): Long {
        cooldownCalls++
        return cooldownMs
    }

    override fun currentPreVectorizationBatchLimit(): Int = batchLimit

    override fun isBlockedByOnDeviceWorkForCurrentMode(): Boolean = blockedByOnDeviceWork

    override fun shouldYieldPreVectorizationBatch(): Boolean = paused || blockedByOnDeviceWork

    override fun eligibleForPreVectorization(
        items: List<FeedItem>,
        favoriteLinks: Set<String>,
        todayCutoff: Long,
    ): List<FeedItem> = items

    override suspend fun countNiAwaitingBackgroundPreVectorization(): Int = niAwaitingLinks.size

    override suspend fun computeNeedEnhanceCount(candidates: List<FeedItem>): Int = needEnhanceCount(candidates)

    override fun markPreVecLaneFailed(lane: PreVecLane, reason: String) {
        failures += lane to reason
        notifier.updateBackgroundPreVectorizationState { s ->
            fun failed(t: BackgroundPreVectorizationTaskState) =
                t.copy(status = BackgroundPreVectorizationStatus.Failed, failureReason = reason)
            when (lane) {
                PreVecLane.STANDARD -> s.copy(standard = failed(s.standard))
                PreVecLane.ENHANCEMENT -> s.copy(enhancement = failed(s.enhancement))
            }
        }
    }

    override suspend fun preVectorizationCardLabelsAtBatchStartForCurrentMode(): Pair<String, String>? = null

    override suspend fun refreshPreVectorizationBackendLabels(lane: PreVecLane) = Unit

    override suspend fun ensureEmbeddingForPreVectorization(lane: PreVecLane): Boolean {
        embeddingEnsureLanes += lane
        return embeddingLoadOk
    }

    override fun niPreVectorizationPriorityLinksSnapshot(): Set<String> = emptySet()

    override suspend fun resolveEffectiveNiEncodeLinks(awaitingEncodeLinks: Set<String>): Set<String> = awaitingEncodeLinks

    override suspend fun resolveNiBoostFeedItems(
        cached: List<FeedItem>,
        effectiveNiEncodeLinks: Set<String>,
    ): List<FeedItem> = cached.filter { it.link in effectiveNiEncodeLinks }

    override fun clearNiPendingPreVectorizationFeedItem(link: String) = Unit

    override suspend fun pruneNiPreVectorizationPriorityLinks() = Unit

    override suspend fun linksAwaitingNiBackgroundPreVectorization(): Set<String> = niAwaitingLinks

    override suspend fun syncNiPendingCopiesFromMain(): Int = 0

    override suspend fun flushLaneHistory(
        lane: PreVecLane,
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        captureBatchIds: Set<String>,
        batchProcessedItemCount: Int,
        batchTotalDurationMs: Long,
    ): Boolean {
        historyFlushes += HistoryFlush(
            lane, totalLoadMs, encodeStageEvents, captureBatchIds, batchProcessedItemCount, batchTotalDurationMs,
        )
        return true
    }
}

/**
 * 单车道测试台：真实 [PreVecSchedulerHost] / [PreVecLaneHost] / [PreVecNotifierHost] 装配 fake 仓库、
 * fake 向量库与 fake 语义编码器；车道状态经 [notifier] 写入 [state]，每次写入都记入 [standardHistory]。
 */
internal class FakePreVecLaneRig private constructor(
    val state: MutableStateFlow<BackgroundPreVectorizationState>,
    val vectorStore: FakeVectorStore,
    val feedRepository: FeedRepository,
    val favoritesDataStore: FavoritesDataStore,
    val llmTaskRouter: LlmTaskRouter,
    val semanticSearchHelper: SemanticSearchHelper,
    val stores: PreVecSchedulerHost,
    val runtime: PreVecLaneHost,
    val notifier: PreVecNotifierHost,
    /** 每次 [PreVecNotifierHost.updateBackgroundPreVectorizationState] 后的标准车道快照（进度事件序列）。 */
    val standardHistory: MutableList<BackgroundPreVectorizationTaskState>,
    val notifierEvents: MutableList<String>,
) {

    /** fake 语义编码器收到的每批 link（保持调用顺序）。 */
    val encodedBatches = mutableListOf<List<String>>()
    val encodedLinks: List<String> get() = encodedBatches.flatten()

    /** 编码行为：默认写入向量库 + 推进 executedCount + 记 chunk 计时；测试可换成抛错 / 长阻塞。 */
    var encodeBehavior: suspend (items: List<FeedItem>, batchId: String) -> Unit = { items, batchId ->
        items.forEach { vectorStore.insert(it.link, floatArrayOf(1f)) }
        notifier.updateBackgroundPreVectorizationState { s ->
            s.copy(standard = s.standard.copy(executedCount = s.standard.executedCount + items.size))
        }
        chunkTimings[batchId] = listOf(
            SemanticSearchHelper.PreVecChunkTiming(
                chunkIndex = 1,
                totalChunks = 1,
                chunkSize = items.size,
                durationMs = 20L,
            ),
        )
    }

    private val chunkTimings = mutableMapOf<String, List<SemanticSearchHelper.PreVecChunkTiming>>()

    val port: FakePreVecLaneExecutorPort = FakePreVecLaneExecutorPort(stores, runtime, notifier)

    val standard: BackgroundPreVectorizationTaskState get() = state.value.standard

    companion object {
        fun build(
            appContext: Context,
            appScope: CoroutineScope,
            cached: () -> List<FeedItem>,
            favoriteLinks: () -> Set<String> = { emptySet() },
            capabilityDisabled: () -> Boolean = { false },
        ): FakePreVecLaneRig {
            val state = MutableStateFlow(BackgroundPreVectorizationState.default())
            val vectorStore = FakeVectorStore()
            val feedRepository = mockk<FeedRepository>()
            val favoritesDataStore = mockk<FavoritesDataStore>()
            val llmTaskRouter = mockk<LlmTaskRouter>()
            val semanticSearchHelper = mockk<SemanticSearchHelper>()
            val onDeviceLlmDataStore = mockk<OnDeviceLlmDataStore>()
            val favoriteAutoSummaryDataStore = mockk<FavoriteAutoSummaryDataStore>()
            val vectorizedLinksDataStore = mockk<VectorizedLinksDataStore>()

            coEvery { feedRepository.getCachedOnly() } coAnswers { cached() }
            coEvery { feedRepository.getTranslationsForLinks(any()) } returns emptyMap()
            coEvery { feedRepository.withDescriptionHtml(any<List<FeedItem>>()) } coAnswers { firstArg() }
            coEvery { favoritesDataStore.getFavoriteLinks() } coAnswers { favoriteLinks() }
            coEvery { llmTaskRouter.isCapabilityDisabled(any()) } coAnswers { capabilityDisabled() }
            coEvery { onDeviceLlmDataStore.getEmbeddingBackendMode() } returns "cpu"
            coEvery { favoriteAutoSummaryDataStore.getAll() } returns emptyMap()
            coEvery { vectorizedLinksDataStore.getEnhancedLinks() } returns emptySet()
            coEvery { vectorizedLinksDataStore.setEnhancedLinks(any()) } returns Unit
            coEvery { vectorizedLinksDataStore.addEnhancedLinks(any()) } returns Unit

            val stores = PreVecSchedulerHost(
                feedRepository = feedRepository,
                favoritesDataStore = favoritesDataStore,
                vectorizedLinksDataStore = vectorizedLinksDataStore,
                favoriteAutoSummaryDataStore = favoriteAutoSummaryDataStore,
                notInterestedDataStore = mockk<NotInterestedDataStore>(relaxed = true),
                notInterestedVectorStore = FakeVectorStore(),
                notInterestedVectorPendingDataStore = mockk<NotInterestedVectorPendingDataStore>(relaxed = true),
                notInterestedFeedItemSnapshotStore = mockk<NotInterestedFeedItemSnapshotStore>(relaxed = true),
                vectorStore = vectorStore,
                rssSourceDataStore = mockk<RssSourceDataStore>(relaxed = true),
                aiUserProfileDataStore = mockk<AiUserProfileDataStore>(relaxed = true),
                llmTaskRouter = llmTaskRouter,
                onDeviceLlmManager = mockk<OnDeviceLlmManager>(relaxed = true),
                onDeviceLlmDataStore = onDeviceLlmDataStore,
                semanticSearchHelper = semanticSearchHelper,
            )
            val runtime = PreVecLaneHost(
                onDeviceTaskQueue = mockk<OnDeviceTaskQueue>(relaxed = true),
                inferenceTaskCoordinator = mockk<InferenceTaskCoordinator>(relaxed = true),
                onDeviceEmbedding = mockk<OnDeviceEmbedding>(relaxed = true),
                appScope = appScope,
                appContext = appContext,
                backgroundPreVectorizationState = state,
                uiPerformanceProtected = MutableStateFlow(false),
                aiProfileScheduler = { null },
                isOnDeviceTaskQueueInitialized = { false },
                isInferenceTaskCoordinatorInitialized = { false },
                isMainLlmModelLoadActive = { false },
                hasActiveBackgroundPreVectorizationWork = { false },
                isPreVectorizationEmbeddingLoadActive = { false },
                isPreVectorizationEncodeActive = { false },
                isPreVectorizationGateWaitActive = { false },
            )
            val standardHistory = mutableListOf<BackgroundPreVectorizationTaskState>()
            val notifierEvents = mutableListOf<String>()
            val notifier = PreVecNotifierHost(
                shouldHoldKeepAliveOverlayNow = { false },
                isPreVecSchedulerInitialized = { true },
                onBecameInteractive = { notifierEvents += "onBecameInteractive" },
                setUiPerformanceProtected = { notifierEvents += "setUiPerformanceProtected=$it" },
                armPreVectorizationBackgroundKeepAlive = { notifierEvents += "armKeepAlive" },
                disarmPreVectorizationBackgroundKeepAlive = { notifierEvents += "disarmKeepAlive" },
                refreshPreVectorizationPipelineLabelsForConfiguredMode = { },
                updateBackgroundPreVectorizationState = { transform ->
                    state.update(transform)
                    standardHistory += state.value.standard
                },
                applyPreVectorizationScheduleForCurrentUi = { task, _ -> task },
                setPreVectorizationEmbeddingLoadActive = { notifierEvents += "embeddingLoadActive=$it" },
                setPreVectorizationEncodeActive = { notifierEvents += "encodeActive=$it" },
                setPreVectorizationGateWaitActive = { notifierEvents += "gateWaitActive=$it" },
                syncPreVectorizationLaneStatusesForCurrentUi = { notifierEvents += "syncLaneStatuses" },
                refreshPreVectorizationNotificationIfKeepAlive = { notifierEvents += "refreshNotification" },
                syncPreVectorizationBackgroundKeepAlive = { notifierEvents += "syncKeepAlive" },
            )
            val rig = FakePreVecLaneRig(
                state, vectorStore, feedRepository, favoritesDataStore, llmTaskRouter, semanticSearchHelper,
                stores, runtime, notifier, standardHistory, notifierEvents,
            )
            coEvery {
                semanticSearchHelper.ensureVectorsForItems(any(), any(), any(), any())
            } coAnswers {
                val items = firstArg<List<FeedItem>>()
                val batchId = arg<String>(3)
                rig.encodedBatches += items.map { it.link }
                rig.encodeBehavior(items, batchId)
            }
            every { semanticSearchHelper.drainChunkTimingsForBatch(any()) } answers {
                rig.chunkTimings.remove(firstArg()) ?: emptyList()
            }
            return rig
        }
    }
}
