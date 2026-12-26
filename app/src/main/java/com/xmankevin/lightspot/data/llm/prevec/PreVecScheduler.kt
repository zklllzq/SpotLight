package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import com.xmankevin.lightspot.data.llm.orchestration.laneState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentMap
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentSet
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationPreparingStallContext
import com.xmankevin.lightspot.data.llm.prevec.formatPreVectorizationPreparingStallLog
import com.xmankevin.lightspot.data.llm.prevec.hasCloudSummaryQueuedForDiagnostics
import com.xmankevin.lightspot.data.llm.isBackgroundPreVectorizationMainLaneNotRunning
import com.xmankevin.lightspot.data.llm.isPreVectorizationEmbeddingDeferPausedReason
import com.xmankevin.lightspot.data.llm.prevec.isPreVectorizationPreparingNotificationSubstate
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationBackendLabelsForDisplay
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.shouldCancelPreVectorizationNativeFirstProgressStall
import com.xmankevin.lightspot.data.llm.shouldFirePreVectorizationWatchdog
import com.xmankevin.lightspot.data.llm.prevec.shouldLogPreVectorizationPreparingStall
import com.xmankevin.lightspot.data.llm.shouldSkipPreVectorizationWatchdogDuringNativeWork
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

internal const val PREVEC_TAG = "LightSpot/VectorPrecompute"

/** 标准 / 增强 两条预向量化车道。 */
internal enum class PreVecLane { STANDARD, ENHANCEMENT }

/**
 * L4 预向量化调度器（重写）：
 * - 订阅 [PreVecRunModeGate] 三态模式（PAUSED_INTERACTIVE / RUNNING_CONCESSION / RUNNING_FULL）；
 * - 标准/增强两条车道经 [PreVecLaneExecutor] 共用一套 gate→load→batch→yield 流程；
 * - 后端遵循 [EmbeddingBackendPolicy]（产品目标 1），加载失败快速报原因（产品目标 4）；
 * - 不感兴趣向量整理：awaiting encode 路径受 L1；CPU 合并路径不受前台 pause。
 */
class PreVecScheduler internal constructor(
    internal val stores: PreVecSchedulerHost,
    internal val runtime: PreVecLaneHost,
    internal val notifier: PreVecNotifierHost,
) {

    /** 预向量化批处理互斥；不感兴趣整理使用独立锁，避免前台被预向量化批阻塞。 */
    val preVectorizationMutex = Mutex()
    internal val notInterestedConsolidationMutex = Mutex()

    internal var mainLoopJob: Job? = null

    internal val laneExecutor = PreVecLaneExecutor(this)

    @Volatile
    internal var lastPreVecEncodeProgressMs = 0L

    /** 本轮 native 批 / 加载 / encode 的首进度时钟。空闲和上一轮进度不得占用这个锚点。 */
    @Volatile
    internal var nativeFirstProgressAnchorMs = 0L

    @Volatile
    internal var activePreVectorizationBatchJob: Job? = null

    @Volatile
    internal var lastSchedulerHeartbeatMs = 0L

    /** 资格扫空需连续确认，避免单轮 snapshot 抖动就把保活/浮层拆掉。 */
    internal var noPendingConfirmations = 0

    @Volatile
    internal var diagnosticPhase = "init"

    @Volatile
    internal var diagnosticGateFailStreak = 0

    @Volatile
    internal var preparingSinceMs = 0L

    @Volatile
    internal var lastPreparingStallLogMs = 0L

    /** 最近一次按用户档位解析出的 Embedding 计划第一档；未加载时冷却/看门狗用它判断是否 Hexagon。 */
    @Volatile
    internal var cachedEmbeddingPlanFront: String? = null

    internal val notInterestedConsolidationWake = Channel<Unit>(Channel.CONFLATED)
    internal var notInterestedConsolidationJob: Job? = null

    /** 需标准批优先 encode 的不感兴趣 link；不参与 L1 Paused 同步。 */
    internal val notInterestedPreVectorizationPriorityLinks =
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** 标记不感兴趣时 pin 的 FeedItem（feed 列表 prune 后仍可用于 NI 补向量化）。 */
    internal val niPendingPreVectorizationFeedItems =
        java.util.concurrent.ConcurrentHashMap<String, FeedItem>()

    /** 增量登记（刷新/收藏/退后台）唤醒主循环，避免再起并行 scheduleForItems 协程。 */
    internal val incrementalWorkWake = Channel<Unit>(Channel.CONFLATED)

    internal val requestPreVectorizationExecutionCount = AtomicLong(0)
    internal val idleWakeFromSignalCount = AtomicLong(0)
    internal val idleWakeFromTimeoutCount = AtomicLong(0)

    // ── 门控模式转移编排（由 core/graph 装配层注册到 PreVecRunModeGate.Listener 后转发至此） ──

    /** 进入 PAUSED_INTERACTIVE：必须立即停止 encode 并把车道同步为 Paused（产品目标 2，任意场景切回前台/冷启动均生效）。 */
    fun onEnterPausedInteractive(wasAppForeground: Boolean) {
        stopEncodeForInteractiveUi(
            if (wasAppForeground) "unlock-or-screen-on-interactive" else "app-foreground-interactive",
        )
        notifier.onBecameInteractive()
        if (!wasAppForeground) {
            notifier.onBecameInteractive()
        }
    }

    /** 进入 RUNNING_CONCESSION：前台低占用继续；若后台重批仍在跑，取消后按小批重取，避免回前台继续拖慢 UI。 */
    fun onEnterConcession(wasAppForeground: Boolean) {
        Log.i(PREVEC_TAG, "onEnterConcession: foreground continue (low-impact) wasAppForeground=$wasAppForeground")
        notifier.onBecameInteractive()
        if (!wasAppForeground) {
            cancelActiveBatch()
            notifier.onBecameInteractive()
        }
        resumePausedLanesForRunnableMode()
        runtime.appScope.launch(Dispatchers.IO) {
            awaitPreVecEnsureRunningSlot()
            wakeIncrementalPreVectorization()
            wakeNotInterestedConsolidationIfPending()
            ensureRunning("enter-concession")
        }
    }

    /** 进入 RUNNING_FULL（退后台/锁屏）：恢复车道并唤醒主循环全速执行（产品目标 3）。 */
    fun onEnterFull(wasInteractive: Boolean, appForegroundChanged: Boolean) {
        notifier.setUiPerformanceProtected(false)
        if (runtime.isOnDeviceTaskQueueInitialized()) {
            runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
        }
        resumePausedLanesForRunnableMode()
        // 武装窗口只挂 1px 浮层；FGS 通知等扫出余量或开始 encode 后再拉。
        notifier.armPreVectorizationBackgroundKeepAlive()
        if (wasInteractive) {
            Log.i(PREVEC_TAG, "onEnterFull: ui became non-interactive, trigger incremental")
            triggerIncremental()
        }
        if (wasInteractive || appForegroundChanged) {
            wakeIncrementalPreVectorization()
        }
        wakeNotInterestedConsolidationIfPending()
        runtime.appScope.launch(Dispatchers.IO) {
            ensureNiAwaitingPreVectorizationScheduled("enter-full")
            notifier.refreshPreVectorizationPipelineLabelsForConfiguredMode()
        }
        ensureRunning("enter-full")
    }

    /** 锁屏 → 解锁：把互斥/端侧 defer 暂停的车道恢复 Running，并唤醒主循环。 */
    fun onScreenUnlocked() {
        notifier.updateBackgroundPreVectorizationState { state ->
            fun retryIfDeferPaused(
                task: com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState,
            ): com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState {
                if (task.status == BackgroundPreVectorizationStatus.Paused &&
                    isPreVectorizationEmbeddingDeferPausedReason(task.failureReason) &&
                    task.totalCount > task.executedCount
                ) {
                    return task.copy(
                        status = BackgroundPreVectorizationStatus.Running,
                        failureReason = null,
                    )
                }
                return task
            }
            state.copy(
                standard = notifier.scheduleTask(
                    retryIfDeferPaused(state.standard),
                ),
                enhancement = notifier.scheduleTask(
                    retryIfDeferPaused(state.enhancement),
                    isEnhancementLane = true,
                ),
            )
        }
        wakeIncrementalPreVectorization()
        if (!PreVecRunModeGate.isPaused() &&
            (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldEnsurePreVecRunningBeforeStartupReady() ||
                PreVecRunModeGate.activityResumed.value)
        ) {
            ensureRunning("screen-unlocked")
        }
    }

    /** Activity onResume 补刷且仍处暂停态：再次确保 encode 已停。 */
    fun onForcedPausedRefresh() {
        stopEncodeForInteractiveUi("screen-unchanged-interactive")
    }

    /** 暂停态：取消进行中的 encode/批 Job，并将车道同步为 Paused（统一取消机制：协程 cancel + chunk 边界协作检查）。 */
    fun stopEncodeForInteractiveUi(reason: String) {
        Log.i(PREVEC_TAG, "stopEncodeForInteractiveUi: $reason")
        notifier.setPreVectorizationEmbeddingLoadActive(false)
        notifier.setPreVectorizationEncodeActive(false)
        notifier.setPreVectorizationGateWaitActive(false)
        cancelActiveBatch()
        notifier.syncPreVectorizationLaneStatusesForCurrentUi()
        notifier.refreshPreVectorizationNotificationIfKeepAlive()
    }

    fun cancelActiveBatch() {
        activePreVectorizationBatchJob?.cancel()
        activePreVectorizationBatchJob = null
        notifier.setPreVectorizationEmbeddingLoadActive(false)
        notifier.setPreVectorizationEncodeActive(false)
        PreVecAlarmWatchdog.cancelWatchdog(runtime.appContext)
    }

    internal fun touchSchedulerHeartbeat(phase: String) {
        diagnosticPhase = phase
        lastSchedulerHeartbeatMs = System.currentTimeMillis()
    }

    /** 用户更改向量化后端设置后：重置 Failed/带原因暂停车道，并重启调度。 */
    fun resetFailedLanesForBackendSettingChange(reason: String) {
        notifier.updateBackgroundPreVectorizationState { state ->
            fun reset(
                task: com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState,
            ): com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState =
                if (task.status == BackgroundPreVectorizationStatus.Failed ||
                    (task.status == BackgroundPreVectorizationStatus.Paused && !task.failureReason.isNullOrBlank())
                ) {
                    BackgroundPreVectorizationState.default().standard.copy(
                        taskName = task.taskName,
                        pipelineDescription = task.pipelineDescription,
                    )
                } else {
                    task
                }
            state.copy(
                standard = reset(state.standard),
                enhancement = reset(state.enhancement),
            )
        }
        Log.i(PREVEC_TAG, "resetFailedLanesForBackendSettingChange: $reason")
        ensureRunning(reason)
    }


    /** 冷启动后拉起主循环（无需进入首页）；前台可见且开关关时主循环在开工窗内等待（产品目标 2 含冷启动）。 */
    private suspend fun awaitPreVecEnsureRunningSlot() {
        delay(
            com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.remainingPreVecEnsureDelayMs(
                com.xmankevin.lightspot.core.startup.ColdStartFeedGate.processUptimeMs(),
            ),
        )
        if (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
                .shouldWaitHomeFeedIdleBeforePreVecEnsureRunning()
        ) {
            while (com.xmankevin.lightspot.core.startup.ColdStartFeedGate.homeFeedInteractionBusy) {
                delay(250L)
            }
        }
    }

    /** 冷启动后拉起主循环（无需进入首页）；前台可见且开关关时主循环在开工窗内等待（产品目标 2 含冷启动）。 */
    fun startMainLoop() {
        runtime.appScope.launch(Dispatchers.IO) {
            if (!com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldEnsurePreVecRunningBeforeStartupReady()) {
                PreVecRunModeGate.activityResumed.first { it }
                awaitPreVecEnsureRunningSlot()
            }
            try {
                val links = stores.notInterestedDataStore.getNotInterestedLinks()
                val backfilled = stores.feedRepository.backfillNotInterestedFeedItemSnapshots(links)
                if (backfilled > 0) {
                    Log.i(PREVEC_TAG, "startMainLoop: backfilled NI feed snapshots=$backfilled")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(PREVEC_TAG, "startMainLoop: NI feed snapshot backfill failed", e)
            }
            com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
                .notifyInferenceWorkStateChanged("app-init")
            ensureRunning("app-init")
            startNotInterestedVectorConsolidation()
        }
    }

    /**
     * 推理阻塞解除后，按向量库快照重新登记待向量化/待增强并唤醒主循环。
     * 由 [DeferredBackgroundWorkResume] 统一调用，勿在单能力完成处散落触发。
     */
    fun resumePendingPreVectorizationAfterBlockingWork(reason: String) {
        runtime.appScope.launch(Dispatchers.IO) {
            if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return@launch
            if (!stores.onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED)) return@launch
            resetRetryableFailedPreVectorizationLanes()
            val snapshot = snapshotPendingPreVectorizationWork() ?: run {
                clearPreVectorizationPendingPlaceholderUi()
                return@launch
            }
            Log.i(
                PREVEC_TAG,
                "resumePendingPreVectorizationAfterBlockingWork: reason=$reason " +
                    "unvectorized=${snapshot.unvectorizedCount} needEnhance=${snapshot.needEnhanceCount}",
            )
            publishPreVectorizationPendingUi(snapshot)
            requestPreVectorizationExecution(reason)
        }
    }

    /** 用户从推理任务列表重试失败的后台车道；已完成的 executedCount 保留，批内仅续跑剩余条目。 */
    fun retryFailedBackgroundLane(lane: BackgroundPreVecLane) {
        runtime.appScope.launch(Dispatchers.IO) {
            if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return@launch
            when (lane) {
                BackgroundPreVecLane.Standard -> retryFailedMainPreVectorLane(PreVecLane.STANDARD, lane)
                BackgroundPreVecLane.Enhancement -> retryFailedMainPreVectorLane(PreVecLane.ENHANCEMENT, lane)
                BackgroundPreVecLane.NotInterested -> retryFailedNotInterestedLane()
            }
        }
    }

    internal suspend fun retryFailedMainPreVectorLane(preVecLane: PreVecLane, uiLane: BackgroundPreVecLane) {
        if (!stores.onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED)) return
        val task = runtime.backgroundPreVectorizationState.value.laneState(uiLane)
        val retried = transitionFailedPreVectorTaskToUserRetry(task) ?: return
        Log.i(
            PREVEC_TAG,
            "retryFailedBackgroundLane: lane=${uiLane.key} executed=${retried.executedCount}/" +
                "${retried.totalCount}",
        )
        notifier.updateBackgroundPreVectorizationState { state ->
            val scheduled = when (uiLane) {
                BackgroundPreVecLane.Standard ->
                    notifier.scheduleTask(retried)
                BackgroundPreVecLane.Enhancement ->
                    notifier.scheduleTask(
                        retried,
                        isEnhancementLane = true,
                    )
                BackgroundPreVecLane.NotInterested -> retried
            }
            when (uiLane) {
                BackgroundPreVecLane.Standard -> state.copy(standard = scheduled)
                BackgroundPreVecLane.Enhancement -> state.copy(enhancement = scheduled)
                BackgroundPreVecLane.NotInterested -> state.copy(notInterestedVectors = scheduled)
            }
        }
        DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("user-retry-${uiLane.key}")
        requestPreVectorizationExecution("user-retry-${preVecLane.name.lowercase()}")
    }

    internal fun retryFailedNotInterestedLane() {
        val task = runtime.backgroundPreVectorizationState.value.notInterestedVectors
        val retried = transitionFailedPreVectorTaskToUserRetry(task) ?: return
        notifier.updateBackgroundPreVectorizationState { state ->
            state.copy(notInterestedVectors = retried)
        }
        wakeNotInterestedConsolidation()
    }

    /** 用户标记「不感兴趣」后唤醒低优先级整理循环。 */
    fun wakeNotInterestedConsolidation() {
        notInterestedConsolidationWake.trySend(Unit)
    }

    fun registerNiPreVectorizationPriority(link: String, feedItem: FeedItem? = null) {
        if (link.isBlank()) return
        val newlyAdded = notInterestedPreVectorizationPriorityLinks.add(link)
        val pinnedNow = feedItem != null
        if (feedItem != null) {
            niPendingPreVectorizationFeedItems[link] = feedItem
        }
        if (newlyAdded || pinnedNow) {
            Log.i(
                PREVEC_TAG,
                "registerNiPreVectorizationPriority: link=${link.take(48)} pinned=$pinnedNow " +
                    "priorityTotal=${notInterestedPreVectorizationPriorityLinks.size}",
            )
        }
    }

    fun unregisterNiPreVectorizationPriority(link: String) {
        if (link.isBlank()) return
        val removed = notInterestedPreVectorizationPriorityLinks.remove(link)
        niPendingPreVectorizationFeedItems.remove(link)
        if (removed) {
            Log.i(
                PREVEC_TAG,
                "unregisterNiPreVectorizationPriority: link=${link.take(48)} " +
                    "priorityTotal=${notInterestedPreVectorizationPriorityLinks.size}",
            )
        }
    }

    internal suspend fun resolveEffectiveNiEncodeLinks(
        awaitingEncodeLinks: Set<String>,
    ): Set<String> {
        val priority = snapshotConcurrentSet(notInterestedPreVectorizationPriorityLinks)
        val candidates = resolveNiBatchTargetLinks(awaitingEncodeLinks, priority)
        return NotInterestedVectorRepository.filterLinksNeedingMainVectorEncode(candidates)
    }

    internal fun niPendingPreVectorizationFeedItemsSnapshot(): Map<String, FeedItem> =
        snapshotConcurrentMap(niPendingPreVectorizationFeedItems)

    internal fun clearNiPendingPreVectorizationFeedItem(link: String) {
        if (link.isNotBlank()) {
            niPendingPreVectorizationFeedItems.remove(link)
        }
    }

    internal suspend fun resolveNiBoostFeedItems(
        cached: List<FeedItem>,
        effectiveNiEncodeLinks: Set<String>,
    ): List<FeedItem> {
        if (effectiveNiEncodeLinks.isEmpty()) return emptyList()
        val pinned = niPendingPreVectorizationFeedItemsSnapshot()
        val cachedLinks = cached.map { it.link }.toSet()
        val missing = effectiveNiEncodeLinks - cachedLinks - pinned.keys
        if (missing.isNotEmpty()) {
            val recovered = stores.feedRepository.recoverNotInterestedFeedItemsForPreVectorization(missing)
            recovered.forEach { registerNiPreVectorizationPriority(it.link, it) }
            if (recovered.isNotEmpty()) {
                Log.i(
                    PREVEC_TAG,
                    "resolveNiBoostFeedItems: recovered=${recovered.size} missing=${missing.size}",
                )
            }
        }
        val updatedPinned = niPendingPreVectorizationFeedItemsSnapshot()
        val updatedCached = if (missing.isNotEmpty()) {
            stores.feedRepository.getCachedOnly()
        } else {
            cached
        }
        return buildNiBoostItems(
            cached = updatedCached,
            awaitingEncodeLinks = effectiveNiEncodeLinks,
            pinnedFeedItems = updatedPinned,
            resolvedByLink = emptyMap(),
        )
    }

    /** 有待 encode 的 NI 文章时登记标准预向量化并唤醒主循环（feed 已 prune 亦适用）。 */
    suspend fun ensureNiAwaitingPreVectorizationScheduled(reason: String) {
        val awaiting = NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization()
        val effective = resolveEffectiveNiEncodeLinks(awaiting)
        if (effective.isEmpty()) return
        effective.forEach { registerNiPreVectorizationPriority(it) }
        val cached = stores.feedRepository.getCachedOnly()
        val items = resolveNiBoostFeedItems(cached, effective)
        if (items.isNotEmpty()) {
            scheduleForNotInterestedItems(items)
            Log.i(PREVEC_TAG, "ensureNiAwaitingPreVectorizationScheduled: reason=$reason items=${items.size}")
            return
        }
        Log.w(
            PREVEC_TAG,
            "ensureNiAwaitingPreVectorizationScheduled: reason=$reason awaiting=${effective.size} " +
                "no FeedItem after side-cache recovery sample=${effective.take(2).joinToString { it.take(48) }}",
        )
    }

    internal fun niPreVectorizationPriorityLinksSnapshot(): Set<String> =
        snapshotConcurrentSet(notInterestedPreVectorizationPriorityLinks)

    internal suspend fun pruneNiPreVectorizationPriorityLinks() {
        val marked = stores.notInterestedDataStore.getNotInterestedLinks()
        val ni = stores.notInterestedVectorStore
        val niHasLinks = if (ni.isAvailable() && notInterestedPreVectorizationPriorityLinks.isNotEmpty()) {
            ni.containsIds(snapshotConcurrentSet(notInterestedPreVectorizationPriorityLinks))
        } else {
            emptySet()
        }
        notInterestedPreVectorizationPriorityLinks.removeIf { link ->
            !shouldRetainNiPreVectorizationPriority(link, marked, link in niHasLinks)
        }
        niPendingPreVectorizationFeedItems.keys.removeIf { link ->
            link !in notInterestedPreVectorizationPriorityLinks
        }
    }

    internal suspend fun countNiAwaitingBackgroundPreVectorization(): Int =
        resolveEffectiveNiEncodeLinks(
            NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization(),
        ).size

    internal fun isPreVectorizationQueuedOrRunningForNi(state: BackgroundPreVectorizationState): Boolean {
        fun active(task: BackgroundPreVectorizationTaskState): Boolean =
            task.status != BackgroundPreVectorizationStatus.NotStarted &&
                task.status != BackgroundPreVectorizationStatus.Unavailable &&
                task.status != BackgroundPreVectorizationStatus.Completed &&
                task.status != BackgroundPreVectorizationStatus.Failed &&
                task.totalCount > task.executedCount
        return active(state.standard) || active(state.enhancement)
    }

    /** 同步 pending → 后台任务卡片；不调用 applyPreVectorizationScheduleForCurrentUi。 */
    suspend fun refreshNotInterestedConsolidationUi() {
        pruneNiPreVectorizationPriorityLinks()
        val pending = stores.notInterestedVectorPendingDataStore.getPendingConsolidation()
        val bgState = runtime.backgroundPreVectorizationState.value
        val awaiting = if (pending) {
            NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization()
        } else {
            emptySet()
        }
        val needsNiEncode = pending && resolveEffectiveNiEncodeLinks(awaiting).isNotEmpty()
        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = pending,
            scopeCount = if (pending) NotInterestedVectorRepository.consolidationScopeCount() else 0,
            awaitingEncodeNonEmpty = needsNiEncode,
            mainLaneRunning = pending &&
                !isBackgroundPreVectorizationMainLaneNotRunning(bgState),
            preVectorizationQueuedOrRunning = pending && isPreVectorizationQueuedOrRunningForNi(bgState),
        )
        notifier.updateBackgroundPreVectorizationState { s ->
            if (patch.resetToDefault) {
                s.copy(notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors)
            } else {
                s.copy(
                    notInterestedVectors = s.notInterestedVectors.copy(
                        totalCount = patch.totalCount,
                        status = patch.status,
                        failureReason = patch.failureReason,
                    ),
                )
            }
        }
        if (pending && needsNiEncode && !isPreVectorizationQueuedOrRunningForNi(
                runtime.backgroundPreVectorizationState.value,
            )
        ) {
            ensureNiAwaitingPreVectorizationScheduled("refresh-ni-ui")
        }
    }

    internal fun wakeNotInterestedConsolidationIfPending() {
        runtime.appScope.launch(Dispatchers.IO) {
            if (stores.notInterestedVectorPendingDataStore.getPendingConsolidation()) {
                refreshNotInterestedConsolidationUi()
                wakeNotInterestedConsolidation()
            }
        }
    }

    /** 锁屏解锁等场景唤醒空闲中的主循环（不重复启动 job）。 */
    fun wakeIncrementalPreVectorization() {
        incrementalWorkWake.trySend(Unit)
    }

    fun ensureRunning(reason: String) {
        incrementalWorkWake.trySend(Unit)
        if (PreVecRunModeGate.isPaused()) {
            logPreVecGateState("ensureRunning-$reason-deferred")
            Log.i(PREVEC_TAG, "ensureRunning: $reason deferred (paused-interactive, wake queued)")
            if (mainLoopJob?.isActive != true) {
                scheduleMainLoop()
            }
            return
        }
        // native encode 进行中时禁止再起一条主循环（log：Hans 冻结期间误重启会导致 watchdog 取消仍在跑的批）。
        if (mainLoopJob?.isActive != true &&
            (runtime.isPreVectorizationEncodeActive() ||
                activePreVectorizationBatchJob?.isActive == true)
        ) {
            logPreVecGateState("ensureRunning-$reason-encode-in-flight")
            Log.i(
                PREVEC_TAG,
                "ensureRunning: $reason encode in flight (wake only, skip duplicate main loop)",
            )
            return
        }
        if (mainLoopJob?.isActive == true) {
            logPreVecGateState("ensureRunning-$reason-active")
            Log.i(PREVEC_TAG, "ensureRunning: $reason (job already active, wake sent)")
            return
        }
        logPreVecGateState("ensureRunning-$reason-start")
        Log.i(PREVEC_TAG, "ensureRunning: $reason (starting job)")
        scheduleMainLoop()
    }

    /** encode chunk 完成：刷新看门狗计时，避免长 chunk 被误判为 stall。 */
    fun noteEncodeProgressFromItemsEncoded() {
        touchLastPreVecEncodeProgress()
        touchSchedulerHeartbeat("encode-chunk")
    }

    /** 本轮 native 工作开始：首进度超时只从这一刻算。 */
    internal fun beginNativeFirstProgressWindow() {
        nativeFirstProgressAnchorMs = System.currentTimeMillis()
    }

    /** 本轮 native 工作结束：清掉锚点，避免下一轮沿用。 */
    internal fun endNativeFirstProgressWindow() {
        nativeFirstProgressAnchorMs = 0L
    }


    /** 看门狗 stall：取消批 Job、清 encode/load 标志并重启主循环，避免 encodeActive 僵尸锁。 */
    internal fun recoverFromPreVectorizationWatchdogStall(
        phase: String,
        logMessage: String,
        wakeReason: String,
    ) {
        logPreVecGateState(phase)
        Log.w(PREVEC_TAG, logMessage)
        lastPreVecEncodeProgressMs = System.currentTimeMillis()
        cancelActiveBatch()
        releaseAndReacquirePreVecWakeLock(wakeReason)
        ensureRunning("watchdog-recover-$phase")
    }

    /** stall 时无缝 refresh WakeLock，破除 OEM Doze / ColorOS ForceRelease 假持锁。 */
    internal fun releaseAndReacquirePreVecWakeLock(reason: String) {
        Log.d(PREVEC_TAG, "watchdog: refreshWakeLock for $reason")
        if (runtime.isOnDeviceTaskQueueInitialized()) {
            com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock.refresh(
                runtime.appContext,
            )
        }
    }

    /** 批执行中是否应让路：暂停态一律让路；CONCESSION 让位所有端侧操作；FULL 仅让位运行中的端侧推理。 */
    internal fun shouldYieldPreVectorizationBatch(): Boolean {
        if (PreVecRunModeGate.isPaused()) return true
        return isBlockedByOnDeviceWorkForCurrentMode()
    }

    /** 单批 encode 上限：FULL 加大吞吐；CONCESSION 缩小并在转场保护窗进一步收缩。 */
    internal fun currentPreVectorizationBatchLimit(): Int {
        return resolvePreVecBatchLimit(
            mode = PreVecRunModeGate.mode.value,
            screenInteractive = PreVecRunModeGate.screenInteractive.value,
            uiPerformanceProtected = runtime.uiPerformanceProtected.value,
        )
    }

    internal suspend fun awaitAnyPreVectorizationYieldSignalChange() {
        try {
            withTimeout(500L) {
                merge(
                    PreVecRunModeGate.mode.drop(1),
                    runtime.inferenceTaskCoordinator.queueState.drop(1),
                    runtime.onDeviceTaskQueue.backgroundTasksPaused.drop(1),
                    runtime.uiPerformanceProtected.drop(1),
                ).first()
            }
        } catch (_: TimeoutCancellationException) {
            // AI 速览 Job、摘要任务等无 Flow 信号时的兜底唤醒
        }
    }

    internal suspend fun awaitPreVectorizationYieldClear(phase: String): Boolean {
        val deadline = System.currentTimeMillis() + PreVecTimeouts.YIELD_MAX_WAIT_MS
        var lastGateLogMs = 0L
        while (isBlockedByOnDeviceWorkForCurrentMode()) {
            if (checkPreVectorizationWatchdogStall(phase)) return true
            val now = System.currentTimeMillis()
            if (now >= deadline) {
                logPreVecGateState(phase)
                Log.w(
                    PREVEC_TAG,
                    "watchdog: yield wait timeout ${PreVecTimeouts.YIELD_MAX_WAIT_MS}ms in $phase, proceeding encode anyway",
                )
                runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
                break
            }
            if (now - lastGateLogMs >= 10_000L) {
                logPreVecGateState(phase)
                lastGateLogMs = now
            }
            awaitAnyPreVectorizationYieldSignalChange()
        }
        return false
    }

    /** 暂停态：等待变为可运行（退后台/锁屏/开关开启），不设超时硬闯。 */
    internal suspend fun awaitPreVectorizationPausedClear(phase: String): Boolean {
        var lastGateLogMs = 0L
        while (PreVecRunModeGate.isPaused()) {
            touchSchedulerHeartbeat("$phase-paused-wait")
            if (checkPreVectorizationWatchdogStall(phase)) return true
            val now = System.currentTimeMillis()
            if (now - lastGateLogMs >= 10_000L) {
                logPreVecGateState(phase)
                lastGateLogMs = now
            }
            awaitAnyPreVectorizationYieldSignalChange()
        }
        return false
    }

    /** 后台 gate 连续失败超过阈值后强制放行，避免长期卡在「准备中/加载模型」（产品目标 3 防卡死）。 */
    internal suspend fun awaitPreVectorizationGatesOrForceProceed(phase: String, gateFailStreak: Int): Boolean {
        runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
        if (preVectorizationGatesPassed(phase)) return true
        if (!PreVecRunModeGate.isPaused() && gateFailStreak >= PreVecTimeouts.GATE_FORCE_PROCEED_ROUNDS) {
            logPreVecGateState(phase)
            Log.w(PREVEC_TAG, "gate stall: force proceed after $gateFailStreak rounds in $phase")
            return true
        }
        return false
    }

    internal suspend fun preVectorizationCardLabelsAtBatchStartForCurrentMode(): Pair<String, String>? =
        resolvePreVectorizationBackendLabelsForDisplay(
            configuredMode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode(),
            loadedBackend = MnnEmbeddingNative.getEmbeddingBackend(),
        )

    internal suspend fun refreshPreVectorizationBackendLabels(lane: PreVecLane) {
        val labels = resolvePreVectorizationBackendLabelsForDisplay(
            configuredMode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode(),
            loadedBackend = MnnEmbeddingNative.getEmbeddingBackend(),
        )
        notifier.updateBackgroundPreVectorizationState { s ->
            when (lane) {
                PreVecLane.STANDARD -> s.copy(
                    standard = s.standard.copy(backend = labels.first, modelPipeline = labels.second),
                )
                PreVecLane.ENHANCEMENT -> s.copy(
                    enhancement = s.enhancement.copy(backend = labels.first, modelPipeline = labels.second),
                )
            }
        }
    }

    /** 预向量化候选：仅当天文章 + 全部收藏（突破时间限制）。 */
    internal fun eligibleForPreVectorization(
        items: List<FeedItem>,
        favoriteLinks: Set<String>,
        todayCutoff: Long,
    ): List<FeedItem> =
        items.filter { it.link in favoriteLinks || parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff }

    // ── Embedding 加载（L2 策略 + L3 档位 + 快速失败） ──

    /** 等 Kotlin/native Embedding 互斥锁；此阶段通知显示「等待端侧任务」而非「加载模型」。 */
    internal suspend fun awaitEmbeddingMutexForPreVectorization(phase: String): Boolean {
        notifier.setPreVectorizationGateWaitActive(true)
        try {
            val deadline = System.currentTimeMillis() + PreVecTimeouts.GATE_WAIT_TIMEOUT_MS
            while (true) {
                if (PreVecRunModeGate.isPaused()) {
                    Log.i(PREVEC_TAG, "awaitEmbeddingMutexForPreVectorization: abort paused phase=$phase")
                    return false
                }
                val nativeBusy = MnnEmbeddingNative.queryEmbeddingState() == MnnEmbeddingNative.EMBED_STATE_BUSY
                val kotlinLocked = com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate.isStandaloneEmbeddingMutexLocked()
                if (!nativeBusy && !kotlinLocked) return true
                if (System.currentTimeMillis() >= deadline) {
                    Log.w(
                        PREVEC_TAG,
                        "awaitEmbeddingMutexForPreVectorization: timeout phase=$phase nativeBusy=$nativeBusy kotlinLocked=$kotlinLocked",
                    )
                    return false
                }
                delay(200L)
            }
        } finally {
            notifier.setPreVectorizationGateWaitActive(false)
        }
    }



    @OptIn(ExperimentalCoroutinesApi::class)
    internal suspend fun awaitIdleForIncrementalWork(idleReason: String): Boolean {
        if (!currentCoroutineContext().isActive) return false
        var wakeSource = "timeout"
        select {
            incrementalWorkWake.onReceive {
                wakeSource = "signal"
            }
            onTimeout(60_000) {
                wakeSource = "timeout"
            }
        }
        val count = when (wakeSource) {
            "signal" -> idleWakeFromSignalCount.incrementAndGet()
            else -> idleWakeFromTimeoutCount.incrementAndGet()
        }
        Log.i(
            PREVEC_TAG,
            "idleWake: reason=$idleReason source=$wakeSource count=$count " +
                "signalTotal=${idleWakeFromSignalCount.get()} timeoutTotal=${idleWakeFromTimeoutCount.get()}",
        )
        return currentCoroutineContext().isActive
    }

    internal data class PreVecPendingSnapshot(
        val unvectorizedCount: Int,
        val needEnhanceCount: Int,
    )

    internal suspend fun estimatePreVectorizationIntentCount(
        items: List<FeedItem>,
        bypassEligibilityFilter: Boolean = false,
    ): Int {
        val awaitingEncode = NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization().size
        if (items.isEmpty()) return awaitingEncode
        val cached = items.distinctBy { it.link }
        val candidateCount = if (bypassEligibilityFilter) {
            cached.size
        } else {
            val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
            val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
            cached.count { item ->
                item.link in favoriteLinks || parsePubDateForLabelWithFallback(item.pubDate) >= todayCutoff
            }
        }
        return candidateCount + awaitingEncode
    }

    /** 只统计向量写成之后才出现的收藏一句话或译文。标准向量已含当时摘要的，补登记已增强，不再计数。 */
    internal suspend fun computeNeedEnhanceCount(candidates: List<FeedItem>): Int {
        if (candidates.isEmpty()) return 0
        val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
        val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        val translationMap = stores.feedRepository.getTranslationsForLinks(candidates.map { it.link })
        val summaryByLink = stores.favoriteAutoSummaryDataStore.getAll()
        val enhancedLinks = stores.vectorizedLinksDataStore.getEnhancedLinks()
        val favoriteCandidates = candidates.filter { it.link in favoriteLinks }
        val todayWithTranslation = candidates.filter {
            parsePubDateForLabelWithFallback(it.pubDate) >= todayCutoff && it.link in translationMap
        }
        val enhancementEligible = (favoriteCandidates + todayWithTranslation).distinctBy { it.link }
        if (enhancementEligible.isEmpty()) return 0
        val existingIds = stores.vectorStore.containsIds(enhancementEligible.map { it.link }.toSet())
        val updatedAt = stores.vectorStore.updatedAtByIds(existingIds)
        val selection = selectEnhancement(
            items = enhancementEligible,
            existingIds = existingIds,
            enhancedLinks = enhancedLinks,
            summaryByLink = summaryByLink,
            translationByLink = translationMap,
            vectorUpdatedAtMs = updatedAt,
        )
        if (selection.coveredByBaseVector.isNotEmpty()) {
            stores.vectorizedLinksDataStore.addEnhancedLinks(selection.coveredByBaseVector)
        }
        return selection.needsBlend.size
    }

    // ── 外部触发入口 ──

    /** 触发增量预向量化：供收藏摘要/翻译成功后调用。 */
    fun triggerIncremental() {
        runtime.appScope.launch(Dispatchers.IO) {
            if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return@launch
            val cached = stores.feedRepository.getCachedOnly()
            if (cached.isNotEmpty()) scheduleForItemsNow(cached)
            // 云端翻译的队列结束续跑可能早于译文落库；登记完成后再续跑一次。
            DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("incremental-after-schedule")
        }
    }

    /** 收藏一句话+标签任务完成后触发增量预向量化（先移除 enhancedLinks 强制重增强）。 */
    fun triggerAfterFavoriteSummary(linksToReEnhance: Set<String> = emptySet()) {
        runtime.appScope.launch(Dispatchers.IO) {
            if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return@launch
            if (linksToReEnhance.isEmpty()) return@launch
            stores.vectorizedLinksDataStore.removeEnhancedLinks(linksToReEnhance)
            val cached = stores.feedRepository.getCachedOnly()
            val targetItems = cached.filter { it.link in linksToReEnhance }
            if (targetItems.isNotEmpty()) {
                scheduleForItemsNow(targetItems)
            }
            // 收藏 consume 发生在队列返回之后；队列结束续跑可能早于摘要落库，登记后再续跑。
            DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("favorite-enhance-after-schedule")
        }
    }

    /** 「不感兴趣」补向量化（不受「仅当天+收藏」候选限制）。 */
    fun scheduleForNotInterestedItems(items: List<FeedItem>) {
        items.forEach { registerNiPreVectorizationPriority(it.link, it) }
        scheduleForItems(items, bypassEligibilityFilter = true)
    }

    /** 登记增量预向量化意图并唤醒主循环；暂停态不取批 encode。 */
    fun scheduleForItems(items: List<FeedItem>, bypassEligibilityFilter: Boolean = false) {
        if (items.isEmpty()) return
        runtime.appScope.launch(Dispatchers.IO) {
            scheduleForItemsNow(items, bypassEligibilityFilter)
        }
    }

    internal suspend fun scheduleForItemsNow(
        items: List<FeedItem>,
        bypassEligibilityFilter: Boolean = false,
    ) {
        if (items.isEmpty()) return
        if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) return
        if (!stores.onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED)) {
            notifier.updateBackgroundPreVectorizationState { s ->
                s.copy(
                    standard = s.standard.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                    enhancement = s.enhancement.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                    notInterestedVectors = s.notInterestedVectors.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                )
            }
            return
        }
        val snapshot = snapshotPendingPreVectorizationWork(items, bypassEligibilityFilter) ?: run {
            Log.i(PREVEC_TAG, "scheduleForItems: 无待向量化且无待增强，跳过")
            clearPreVectorizationPendingPlaceholderUi()
            return
        }
        if (snapshot.unvectorizedCount > 0) {
            Log.i(
                PREVEC_TAG,
                "scheduleForItems: 预登记标准车道 unvectorized=${snapshot.unvectorizedCount} " +
                    "input=${items.size} mode=${PreVecRunModeGate.mode.value}",
            )
            publishPreVectorizationPendingPlaceholderUi()
        }
        val ruleLabel = if (bypassEligibilityFilter) "不感兴趣补向量化" else "仅当天+全部收藏"
        Log.i(
            PREVEC_TAG,
            "scheduleForItems: 登记增量 work input=${items.size} unvectorized=${snapshot.unvectorizedCount} " +
                "needEnhance=${snapshot.needEnhanceCount} 规则:$ruleLabel mode=${PreVecRunModeGate.mode.value}",
        )
        publishPreVectorizationPendingUi(snapshot)
        if (bypassEligibilityFilter) {
            refreshNotInterestedConsolidationUi()
        }
        requestPreVectorizationExecution("schedule-for-items")
    }

}
