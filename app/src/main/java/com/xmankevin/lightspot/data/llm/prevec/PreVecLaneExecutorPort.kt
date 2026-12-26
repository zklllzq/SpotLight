package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex

/**
 * [PreVecLaneExecutor] 对调度器与静态协作者（运行模式门控 / native backend / NI 向量库 / 历史写入）的全部依赖面。
 *
 * 生产装配走 [PreVecSchedulerLanePort] 原样转发到 [PreVecScheduler]；单测以 fake 实现驱动单车道行为
 * （执行顺序、成功/失败计数、进度事件、让路/中断分支），不再只靠源码文本锁。
 */
internal interface PreVecLaneExecutorPort {
    val stores: PreVecSchedulerHost
    val runtime: PreVecLaneHost
    val notifier: PreVecNotifierHost
    val preVectorizationMutex: Mutex
    var activePreVectorizationBatchJob: Job?
    var diagnosticGateFailStreak: Int

    /** [PreVecRunModeGate.isPaused]：PAUSED_INTERACTIVE 时取批与 encode 均不允许。 */
    fun isRunModePaused(): Boolean

    /** [MnnEmbeddingNative.getEmbeddingBackend]：已加载 Embedding 的 backend 标签，未加载为空串。 */
    fun loadedEmbeddingBackend(): String

    fun touchSchedulerHeartbeat(phase: String)
    fun touchLastPreVecEncodeProgress()
    fun beginNativeFirstProgressWindow()
    fun endNativeFirstProgressWindow()
    suspend fun awaitPreVectorizationPausedClear(phase: String): Boolean
    suspend fun awaitPreVectorizationGatesOrForceProceed(phase: String, gateFailStreak: Int): Boolean
    suspend fun awaitPreVectorizationYieldClear(phase: String): Boolean
    fun checkPreVectorizationWatchdogStall(phase: String): Boolean
    suspend fun currentPreVectorizationCooldownMs(): Long
    fun currentPreVectorizationBatchLimit(): Int
    fun isBlockedByOnDeviceWorkForCurrentMode(): Boolean
    fun shouldYieldPreVectorizationBatch(): Boolean
    fun eligibleForPreVectorization(items: List<FeedItem>, favoriteLinks: Set<String>, todayCutoff: Long): List<FeedItem>
    suspend fun countNiAwaitingBackgroundPreVectorization(): Int
    suspend fun computeNeedEnhanceCount(candidates: List<FeedItem>): Int
    fun markPreVecLaneFailed(lane: PreVecLane, reason: String)
    suspend fun preVectorizationCardLabelsAtBatchStartForCurrentMode(): Pair<String, String>?
    suspend fun refreshPreVectorizationBackendLabels(lane: PreVecLane)
    suspend fun ensureEmbeddingForPreVectorization(lane: PreVecLane): Boolean
    fun niPreVectorizationPriorityLinksSnapshot(): Set<String>
    suspend fun resolveEffectiveNiEncodeLinks(awaitingEncodeLinks: Set<String>): Set<String>
    suspend fun resolveNiBoostFeedItems(cached: List<FeedItem>, effectiveNiEncodeLinks: Set<String>): List<FeedItem>
    fun clearNiPendingPreVectorizationFeedItem(link: String)
    suspend fun pruneNiPreVectorizationPriorityLinks()

    /** [NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization] */
    suspend fun linksAwaitingNiBackgroundPreVectorization(): Set<String>

    /** [NotInterestedVectorRepository.syncPendingCopiesFromMain] */
    suspend fun syncNiPendingCopiesFromMain(): Int

    /** [BackgroundPreVectorizationHistoryWriter.flushStandardRun] / [BackgroundPreVectorizationHistoryWriter.flushEnhancementRun] */
    suspend fun flushLaneHistory(
        lane: PreVecLane,
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        captureBatchIds: Set<String>,
        batchProcessedItemCount: Int,
        batchTotalDurationMs: Long,
    ): Boolean
}

/** 生产装配：把 [PreVecLaneExecutorPort] 原样转发到 [PreVecScheduler] 与既有静态协作者，行为与直接持有调度器一致。 */
internal class PreVecSchedulerLanePort(private val scheduler: PreVecScheduler) : PreVecLaneExecutorPort {
    override val stores: PreVecSchedulerHost get() = scheduler.stores
    override val runtime: PreVecLaneHost get() = scheduler.runtime
    override val notifier: PreVecNotifierHost get() = scheduler.notifier
    override val preVectorizationMutex: Mutex get() = scheduler.preVectorizationMutex

    override var activePreVectorizationBatchJob: Job?
        get() = scheduler.activePreVectorizationBatchJob
        set(value) {
            scheduler.activePreVectorizationBatchJob = value
        }

    override var diagnosticGateFailStreak: Int
        get() = scheduler.diagnosticGateFailStreak
        set(value) {
            scheduler.diagnosticGateFailStreak = value
        }

    override fun isRunModePaused(): Boolean = PreVecRunModeGate.isPaused()

    override fun loadedEmbeddingBackend(): String = MnnEmbeddingNative.getEmbeddingBackend()

    override fun touchSchedulerHeartbeat(phase: String) = scheduler.touchSchedulerHeartbeat(phase)

    override fun touchLastPreVecEncodeProgress() = scheduler.touchLastPreVecEncodeProgress()

    override fun beginNativeFirstProgressWindow() = scheduler.beginNativeFirstProgressWindow()

    override fun endNativeFirstProgressWindow() = scheduler.endNativeFirstProgressWindow()

    override suspend fun awaitPreVectorizationPausedClear(phase: String): Boolean =
        scheduler.awaitPreVectorizationPausedClear(phase)

    override suspend fun awaitPreVectorizationGatesOrForceProceed(phase: String, gateFailStreak: Int): Boolean =
        scheduler.awaitPreVectorizationGatesOrForceProceed(phase, gateFailStreak)

    override suspend fun awaitPreVectorizationYieldClear(phase: String): Boolean =
        scheduler.awaitPreVectorizationYieldClear(phase)

    override fun checkPreVectorizationWatchdogStall(phase: String): Boolean =
        scheduler.checkPreVectorizationWatchdogStall(phase)

    override suspend fun currentPreVectorizationCooldownMs(): Long = scheduler.currentPreVectorizationCooldownMs()

    override fun currentPreVectorizationBatchLimit(): Int = scheduler.currentPreVectorizationBatchLimit()

    override fun isBlockedByOnDeviceWorkForCurrentMode(): Boolean = scheduler.isBlockedByOnDeviceWorkForCurrentMode()

    override fun shouldYieldPreVectorizationBatch(): Boolean = scheduler.shouldYieldPreVectorizationBatch()

    override fun eligibleForPreVectorization(
        items: List<FeedItem>,
        favoriteLinks: Set<String>,
        todayCutoff: Long,
    ): List<FeedItem> = scheduler.eligibleForPreVectorization(items, favoriteLinks, todayCutoff)

    override suspend fun countNiAwaitingBackgroundPreVectorization(): Int =
        scheduler.countNiAwaitingBackgroundPreVectorization()

    override suspend fun computeNeedEnhanceCount(candidates: List<FeedItem>): Int =
        scheduler.computeNeedEnhanceCount(candidates)

    override fun markPreVecLaneFailed(lane: PreVecLane, reason: String) = scheduler.markPreVecLaneFailed(lane, reason)

    override suspend fun preVectorizationCardLabelsAtBatchStartForCurrentMode(): Pair<String, String>? =
        scheduler.preVectorizationCardLabelsAtBatchStartForCurrentMode()

    override suspend fun refreshPreVectorizationBackendLabels(lane: PreVecLane) =
        scheduler.refreshPreVectorizationBackendLabels(lane)

    override suspend fun ensureEmbeddingForPreVectorization(lane: PreVecLane): Boolean =
        scheduler.ensureEmbeddingForPreVectorization(lane)

    override fun niPreVectorizationPriorityLinksSnapshot(): Set<String> = scheduler.niPreVectorizationPriorityLinksSnapshot()

    override suspend fun resolveEffectiveNiEncodeLinks(awaitingEncodeLinks: Set<String>): Set<String> =
        scheduler.resolveEffectiveNiEncodeLinks(awaitingEncodeLinks)

    override suspend fun resolveNiBoostFeedItems(
        cached: List<FeedItem>,
        effectiveNiEncodeLinks: Set<String>,
    ): List<FeedItem> = scheduler.resolveNiBoostFeedItems(cached, effectiveNiEncodeLinks)

    override fun clearNiPendingPreVectorizationFeedItem(link: String) = scheduler.clearNiPendingPreVectorizationFeedItem(link)

    override suspend fun pruneNiPreVectorizationPriorityLinks() = scheduler.pruneNiPreVectorizationPriorityLinks()

    override suspend fun linksAwaitingNiBackgroundPreVectorization(): Set<String> =
        NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization()

    override suspend fun syncNiPendingCopiesFromMain(): Int = NotInterestedVectorRepository.syncPendingCopiesFromMain()

    override suspend fun flushLaneHistory(
        lane: PreVecLane,
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        captureBatchIds: Set<String>,
        batchProcessedItemCount: Int,
        batchTotalDurationMs: Long,
    ): Boolean = when (lane) {
        PreVecLane.STANDARD -> BackgroundPreVectorizationHistoryWriter.flushStandardRun(
            totalLoadMs,
            encodeStageEvents,
            captureBatchIds = captureBatchIds,
            batchProcessedItemCount = batchProcessedItemCount,
            batchTotalDurationMs = batchTotalDurationMs,
        )
        PreVecLane.ENHANCEMENT -> BackgroundPreVectorizationHistoryWriter.flushEnhancementRun(
            totalLoadMs,
            encodeStageEvents,
            captureBatchIds = captureBatchIds,
            batchProcessedItemCount = batchProcessedItemCount,
            batchTotalDurationMs = batchTotalDurationMs,
        )
    }
}
