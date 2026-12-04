package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.insight.triage.filterTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.insight.triage.resolveInboxTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext

import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator

/**
 * 首页批量 AI 速览 Scheduler：pending 队列、worker、[ForegroundTaskExecutor] 租约、runPending 持久化。
 *
 * **Schedule 编排**（见 [AiInsightScheduleOrchestration]）：
 * - 所有 merge / 启 worker 决策经 [runScheduleSerialized] 串行入口；
 * - [scheduleForFeedItems] / [resumeSchedule] / [handoffAfterInboxTriage] 为对外 API；
 * - Worker 只 dequeue，禁止并发 clear pending。
 */
class AiInsightBatchScheduler(
    internal val coordinator: InferenceTaskCoordinator,
    internal val foregroundTaskExecutor: ForegroundTaskExecutor,
    internal val contextBridge: HomeForegroundSchedulingContextBridge,
    internal val articleInsightRepository: ArticleInsightRepository,
    internal val readLinksDataStore: ReadLinksDataStore,
    internal val runtime: AiInsightBatchSchedulerRuntime,
    internal val scopeProvider: () -> CoroutineScope = { runtime.appScope },
    /** 孤儿排队卡守护跑在哪个调度器上（[watchOrphanInsightCards]）。 */
    internal val orphanWatchDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) {
    companion object {
        internal const val TAG = "LightSpot/AiInsightBatch"
        private const val IDLE_POLL_MS = 320L
        private const val TRIAGE_WAIT_POLL_MS = 500L
        /** worker 运行中合并多次 resume/schedule，避免 schedule 风暴覆盖 worker phase。 */
        private const val SCHEDULE_COALESCE_MS = 120L
    }

    /** worker 独占 UI 进度：冻结 total + 单调 executed，schedule merge 不得回写 phase。 */
    internal data class ActiveBatchUiState(
        var frozenTotal: Int,
        var displayedExecuted: Int,
    )

    internal val exceptionHandler = CoroutineExceptionHandler { _, t -> Log.e(TAG, "Unhandled", t) }
    internal val batchSession = ForegroundBatchWorkSession(
        coordinator = coordinator,
        foregroundTaskExecutor = foregroundTaskExecutor,
        logTag = TAG,
    )
    internal val mutex = Mutex()
    internal var batchJob: Job? = null
    internal var batchRecordId: String? = null
    /** 用户在推理任务列表停止批量速览后，禁止 feed 自动 schedule 再起 worker，直至 [scheduleForFeedItems] 显式调用。 */
    @Volatile
    internal var userStopRequested: Boolean = false
    @Volatile
    internal var activeBatchProgress: ForegroundBatchWorkSession.ProgressAccumulator? = null
    internal val pendingQueue = mutableListOf<FeedItem>()
    internal val processedLinks = mutableSetOf<String>()
    internal val triageSkipLinks = MutableStateFlow<Set<String>>(emptySet())
    /** [updateTriageSkipLinks] 已同步后，schedule 不得再用未 persist 的磁盘快照覆盖 skip。 */
    @Volatile
    internal var triageSkipLinksSynced: Boolean = false
    /**
     * [handoffAfterInboxTriage] 已入队但 [runScheduleSerialized] 的 TriageHandoff 还未执行完期间为 true。
     * 防止此空窗内 FeedUpdate/BlockingWorkCleared（ctx.feedItems 不稳定、items 数量少）抢先 dismiss 排队中卡片，
     * 导致"排队中卡消失→过一会儿运行中卡冒出来"的 UX 断裂。
     */
    @Volatile
    internal var triageHandoffInFlight: Boolean = false
    internal var activeBatchUi: ActiveBatchUiState? = null
    /** 串行化 merge/startWorker，避免 onInboxTriage 与 resume 并发 clear pending → merged=0。 */
    internal val scheduleExecutionMutex = Mutex()
    internal val scheduleRunnerMutex = Mutex()
    /** 防止 schedule/kick 并发各起一个 worker，后者覆盖 batchJob 导致前者 finally 清队列。 */
    internal val workerStartMutex = Mutex()
    @Volatile
    internal var schedulePendingItems: List<FeedItem>? = null
    @Volatile
    internal var schedulePendingTrigger: AiInsightScheduleTrigger = AiInsightScheduleTrigger.FeedUpdate
    @Volatile
    internal var scheduleRunnerActive = false
    /**
     * TriageHandoff 在 worker active 时被 [runScheduleForFeedItems] skip 丢弃的「待恢复 handoff items」。
     * worker terminalCompleted 后用这些原 items 重新 [runScheduleSerialized](TriageHandoff)，
     * 避免分流后待速览条目被漏处理、留到下次冷启动补批。
     * 仅存最近一次被 skip 的 handoff items（多次 skip 取最新，因 handoff items 是全量 feed 快照）。
     */
    @Volatile
    internal var pendingTriageHandoffItems: List<FeedItem>? = null

    /** [enforceInsightCardLiveness] 连续拉起 worker 而 worker 未进入工作的次数；worker 进入工作即清零。 */
    @Volatile
    internal var idleWorkerKicks: Int = 0

    /**
     * 唯一 schedule 入口（异步 coalesce）：feed 刷新、阻塞解除续跑等。
     * Worker 活跃时 debounce；同批 coalesce 取 [AiInsightScheduleTrigger] 最高优先级。
     */
    fun scheduleForFeedItems(items: List<FeedItem>) {
        enqueueCoalescedSchedule(items, AiInsightScheduleTrigger.FeedUpdate, "scheduleForFeedItems")
    }

    /**
     * [ArticleContentAutoCache] 新落盘全文正文后调用：仅传入「刚缓存到全文」的子集，
     * 让 [ArticleInsightRepository.listPendingInsightGenerationItems] 只重判这部分，
     * 避免对全量 feed 重新过字数阈值。节流交给 [enqueueCoalescedSchedule] 已有合并逻辑。
     */
    fun scheduleForArticleBodyCached(items: List<FeedItem>) {
        if (items.isEmpty()) return
        enqueueCoalescedSchedule(items, AiInsightScheduleTrigger.ArticleBodyCached, "article-body-cached")
    }

    /**
     * [ForegroundWorkResumeProvider] 续跑入口：禁止再拆 kick + resume 双路径。
     */
    suspend fun resumeSchedule(trigger: AiInsightScheduleTrigger, reason: String) {
        if (userStopRequested) {
            Log.i(TAG, "resumeSchedule skipped: user stopped reason=$reason trigger=$trigger")
            runLivenessSerialized("user-stopped/$reason", trigger)
            return
        }
        val ctx = contextBridge.current()
        if (ctx == null || ctx.feedItems.isEmpty()) {
            runLivenessSerialized("resume-no-feed/$reason", trigger)
            return
        }
        Log.i(TAG, "resumeSchedule: reason=$reason trigger=$trigger items=${ctx.feedItems.size}")
        if (trigger == AiInsightScheduleTrigger.TriageHandoff) {
            runScheduleSerialized(ctx.feedItems, trigger, reason)
        } else {
            enqueueCoalescedSchedule(ctx.feedItems, trigger, reason)
        }
    }

    /**
     * 分流 batch 正式 handoff：VM 在 skip 同步 + lastAutoBumpKey 更新 + taskCompleted 之后调用。
     * 同步串行 merge + 启 worker，不经过 coalesce  debounce。
     */
    suspend fun handoffAfterInboxTriage(items: List<FeedItem>) {
        // 分流成功收口 = 新一轮速览窗口：取消只停上一批，禁止 sticky userStop 挡住本轮自动触发。
        if (userStopRequested) {
            Log.i(TAG, "handoffAfterInboxTriage: clear sticky userStop for new triage cycle")
            clearUserStopFlag()
        }
        withContext(Dispatchers.IO) {
            triageHandoffInFlight = true
            try {
                Log.i(TAG, "handoffAfterInboxTriage: items=${items.size}")
                ensureBatchRecordIdAlignedWithCoordinator()
                clearStaleInsightDependencyWaits()
                runScheduleSerialized(items, AiInsightScheduleTrigger.TriageHandoff, "triage-handoff")
            } finally {
                triageHandoffInFlight = false
            }
        }
    }

    /** @deprecated 仅保留 Provider 迁移期别名；新代码用 [resumeSchedule]。 */
    fun resumeFromCurrentFeed(reason: String) {
        scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
            resumeSchedule(AiInsightScheduleTrigger.fromResumeReason(reason), reason)
        }
    }

    internal fun enqueueCoalescedSchedule(
        items: List<FeedItem>,
        trigger: AiInsightScheduleTrigger,
        reason: String,
    ) {
        if (items.isEmpty()) return
        scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
            var shouldRun = false
            scheduleRunnerMutex.withLock {
                schedulePendingItems = items
                schedulePendingTrigger = schedulePendingTrigger.mergeWith(trigger)
                if (!scheduleRunnerActive) {
                    scheduleRunnerActive = true
                    shouldRun = true
                }
            }
            if (!shouldRun) return@launch
            try {
                while (true) {
                    if (isWorkerActive()) delay(SCHEDULE_COALESCE_MS)
                    val pulled = scheduleRunnerMutex.withLock {
                        val nextItems = schedulePendingItems
                        val nextTrigger = schedulePendingTrigger
                        schedulePendingItems = null
                        schedulePendingTrigger = AiInsightScheduleTrigger.FeedUpdate
                        if (nextItems == null) null else nextItems to nextTrigger
                    }
                    if (pulled == null) break
                    val (batch, batchTrigger) = pulled
                    Log.i(
                        TAG,
                        "coalescedSchedule: reason=$reason trigger=$batchTrigger " +
                            "workerActive=${isWorkerActive()} items=${batch.size}",
                    )
                    runScheduleSerialized(batch, batchTrigger, reason)
                    val hasMore = scheduleRunnerMutex.withLock { schedulePendingItems != null }
                    if (!hasMore) break
                }
            } finally {
                scheduleRunnerMutex.withLock { scheduleRunnerActive = false }
            }
        }
    }

    internal suspend fun runScheduleSerialized(
        items: List<FeedItem>,
        trigger: AiInsightScheduleTrigger,
        reason: String,
    ) {
        withContext(Dispatchers.IO) {
            val coldStartWaitMs = ColdStartWorkPolicy.remainingAiInsightScheduleDelayMs(
                ColdStartFeedGate.processUptimeMs(),
            )
            if (coldStartWaitMs > 0L) {
                Log.i(TAG, "schedule: wait cold start ${coldStartWaitMs}ms trigger=$trigger reason=$reason")
                delay(coldStartWaitMs)
            }
            scheduleExecutionMutex.withLock {
                runScheduleForFeedItems(items, trigger, reason)
                enforceInsightCardLiveness("schedule/$reason", trigger)
            }
        }
    }

    internal suspend fun runLivenessSerialized(reason: String, trigger: AiInsightScheduleTrigger) {
        withContext(Dispatchers.IO) {
            scheduleExecutionMutex.withLock {
                enforceInsightCardLiveness(reason, trigger)
            }
        }
    }

    fun isWorkerActive(): Boolean = batchJob?.isActive == true

    fun peekOrAllocateBatchRecordId(): String {
        resolveInsightBatchRecordIdFromCoordinator()?.let { resolved ->
            batchRecordId = resolved
            return resolved
        }
        batchRecordId?.let { return it }
        val newId = "bg_ai_insight_${System.currentTimeMillis()}"
        batchRecordId = newId
        return newId
    }

    /** 优先复用协调器队列中已有速览卡 taskId，禁止 worker 重启时换 id 导致列表 key 断裂。 */
    internal fun resolveInsightBatchRecordIdFromCoordinator(): String? =
        coordinator.queueState.value.let { q ->
            (q.runningTasks + q.queuedTasks)
                .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT }
                ?.taskId
        }

    internal fun resolveBatchRecordIdForWorker(): String {
        resolveInsightBatchRecordIdFromCoordinator()?.let { resolved ->
            batchRecordId = resolved
            return resolved
        }
        batchRecordId?.let { return it }
        val newId = "bg_ai_insight_${System.currentTimeMillis()}"
        batchRecordId = newId
        return newId
    }

    fun updateTriageSkipLinks(links: Set<String>) {
        triageSkipLinks.value = links
        triageSkipLinksSynced = true
    }

    suspend fun hasQueuedCardWithoutActiveWorker(): Boolean {
        if (isWorkerActive()) return false
        val q = coordinator.queueState.value
        return (q.runningTasks + q.queuedTasks).any {
            it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT
        }
    }

    fun clearUserStopFlag() {
        userStopRequested = false
    }

    suspend fun cancelFromCleanup(cancelTaskId: String? = null) {
        userStopRequested = true
        ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
        stopBatchWork(
            cancelTaskId = cancelTaskId,
            logReason = "cancelFromCleanup",
            clearUserStopOnFinish = false,
        )
    }

    /**
     * 能力设为「不运行」：写部分历史并终态，**不**设 [userStopRequested]（re-enable 后可自动续跑）。
     */
    suspend fun stopForCapabilityDisabled() {
        Log.i(TAG, "stopForCapabilityDisabled")
        ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
        stopBatchWork(
            cancelTaskId = null,
            logReason = "stopForCapabilityDisabled",
            clearUserStopOnFinish = true,
        )
    }

    suspend fun resumeAfterCapabilityReEnabled() {
        clearUserStopFlag()
        try {
            runtime.articleInsightDataStore.markRescheduleBatchPending()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "resumeAfterCapabilityReEnabled: markRescheduleBatchPending failed", e)
        }
        val ctx = contextBridge.current()
        if (ctx == null || ctx.feedItems.isEmpty()) {
            Log.i(TAG, "resumeAfterCapabilityReEnabled: no feed context")
            return
        }
        Log.i(TAG, "resumeAfterCapabilityReEnabled: feed=${ctx.feedItems.size}")
        scheduleForFeedItems(ctx.feedItems)
    }

    internal suspend fun stopBatchWork(
        cancelTaskId: String?,
        logReason: String,
        clearUserStopOnFinish: Boolean,
    ) {
        val resolvedId = resolveBatchTaskId(cancelTaskId)
        resolvedId?.let { id ->
            if (batchRecordId != id) batchRecordId = id
            coordinator.ensureWorkTerminalSnapshot(id)
            val progress = activeBatchProgress ?: buildCancelProgressSnapshot()
            val hadActiveWorker = batchJob?.isActive == true
            val hasProgress = progress.processedItemCount > 0
            if (hasProgress || hadActiveWorker) {
                batchSession.cancelWithProgress(
                    taskId = id,
                    progress = progress,
                    cancelNative = {
                        runtime.onDeviceTaskQueue.cancelTask(id)
                        runtime.llmTaskRouter.cancelCloudTask(id)
                    },
                )
                batchJob?.cancel()
                if (hadActiveWorker) {
                    Log.i(
                        TAG,
                        "$logReason: worker cancel requested batchId=$id " +
                            "terminal=${batchSession.hasCompletedTerminal(id)} " +
                            "processed=${progress.processedItemCount}",
                    )
                    batchJob?.join()
                    resetLocalBatchStateAfterStop()
                    if (clearUserStopOnFinish) clearUserStopFlag()
                    return
                }
            } else if (!batchSession.hasCompletedTerminal(id)) {
                removeAllInsightCardsFromCoordinator(id)
            }
        }
        resetLocalBatchStateAfterStop()
        if (clearUserStopOnFinish) clearUserStopFlag()
    }

    internal suspend fun resetLocalBatchStateAfterStop() {
        mutex.withLock {
            pendingQueue.clear()
            processedLinks.clear()
        }
        activeBatchProgress = null
        batchRecordId = null
    }

    internal fun resolveBatchTaskId(explicitTaskId: String?): String? {
        explicitTaskId?.takeIf { it.isNotBlank() }?.let { return it }
        batchRecordId?.let { return it }
        return coordinator.queueState.value.let { q ->
            (q.runningTasks + q.queuedTasks)
                .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT }
                ?.taskId
        }
    }

    internal suspend fun buildCancelProgressSnapshot(): ForegroundBatchWorkSession.ProgressAccumulator {
        val acc = ForegroundBatchWorkSession.ProgressAccumulator()
        mutex.withLock {
            processedLinks.forEach { link ->
                acc.recordItemSuccess(link, itemDurationMs = 0L)
            }
        }
        return acc
    }

    /**
     * 在 [scheduleExecutionMutex] 或 [workerStartMutex] 内同步 claim pending 并置 [batchJob]，
     * 再 launch 长跑协程；禁止在 launch 体内才赋值 batchJob（否则 merge 会在 async gap 清空 pending）。
     */
    internal suspend fun startBatchWorkerIfNeeded(
        reason: String,
        trigger: AiInsightScheduleTrigger = AiInsightScheduleTrigger.FeedUpdate,
    ) {
        if (userStopRequested) return
        if (!trigger.bypassesTriageQueueGate &&
            isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
        ) {
            return
        }
        val workQueue: ArrayDeque<FeedItem>
        val supervisor = SupervisorJob()
        workerStartMutex.withLock {
            if (isWorkerActive()) {
                supervisor.cancel()
                return
            }
            ensureBatchRecordIdAlignedWithCoordinator()
            workQueue = mutex.withLock {
                if (pendingQueue.isEmpty()) return@withLock null
                ArrayDeque(pendingQueue).also { pendingQueue.clear() }
            } ?: run {
                supervisor.cancel()
                Log.e(
                    TAG,
                    "startBatchWorker: claim empty after non-empty merge reason=$reason batchId=$batchRecordId",
                )
                return
            }
            batchJob = supervisor
            Log.i(
                TAG,
                "startBatchWorker: reason=$reason batchId=$batchRecordId pending=${workQueue.size} " +
                    "claimed=true",
            )
        }
        val skipLinksForWorker = resolveSkipLinksForItems(workQueue.toList())
        val droppedSkip = dropInsightPendingExcludedBySkip(workQueue, skipLinksForWorker)
        if (droppedSkip > 0) {
            Log.i(
                TAG,
                "startBatchWorker: dropped triageSkip=$droppedSkip reason=$reason batchId=$batchRecordId",
            )
        }
        if (workQueue.isEmpty()) {
            workerStartMutex.withLock {
                if (batchJob === supervisor) {
                    batchJob = null
                }
            }
            supervisor.cancel()
            Log.i(TAG, "startBatchWorker: abort all pending in triage skip bucket reason=$reason")
            return
        }
        scopeProvider().launch(Dispatchers.IO + supervisor + exceptionHandler) {
            try {
                runBatchWorker(workQueue)
            } finally {
                workerStartMutex.withLock {
                    if (batchJob === supervisor) {
                        batchJob = null
                    }
                }
                // 另起协程取调度锁：stopBatchWork 会 join 本 worker，不能在 finally 里同步等锁。
                scopeProvider().launch(Dispatchers.IO + exceptionHandler) {
                    runLivenessSerialized("worker-exit/$reason", AiInsightScheduleTrigger.WorkerRecovery)
                }
            }
        }
    }

    internal fun hasInsightCardInCoordinator(): Boolean =
        coordinator.queueState.value.let { q ->
            (q.runningTasks + q.queuedTasks).any {
                it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT
            }
        }

    /** 依赖链入队的速览卡 taskId 与 scheduler batchRecordId 对齐，避免 batchId=null 另起新卡。 */
    internal fun ensureBatchRecordIdAlignedWithCoordinator() {
        resolveInsightBatchRecordIdFromCoordinator()?.let { resolved ->
            if (batchRecordId != resolved) {
                Log.i(TAG, "ensureBatchRecordId: $batchRecordId -> $resolved")
                batchRecordId = resolved
            }
        }
    }

    internal suspend fun resolveSkipLinksForItems(items: List<FeedItem>): Set<String> {
        if (triageSkipLinksSynced) {
            return filterTriageSkipLinksForFeed(items, triageSkipLinks.value)
        }
        val fromDisk = runtime.inboxTriageDataStore.loadHomeDisplaySnapshot()
            ?.let { snap -> resolveInboxTriageSkipLinksForFeed(items, snap.buckets) }
            .orEmpty()
        if (fromDisk.isNotEmpty()) {
            triageSkipLinks.value = fromDisk
            triageSkipLinksSynced = true
        }
        return fromDisk
    }


    internal suspend fun handleItemRetry(
        item: FeedItem,
        workQueue: ArrayDeque<FeedItem>,
        retryByLink: MutableMap<String, Int>,
        acc: ForegroundBatchWorkSession.ProgressAccumulator,
    ) {
        val fails = retryByLink.getOrDefault(item.link, 0)
        if (fails < 2) {
            retryByLink[item.link] = fails + 1
            workQueue.addLast(item)
        } else {
            retryByLink.remove(item.link)
            mutex.withLock { processedLinks.add(item.link) }
            acc.recordItemProcessedOnly()
        }
    }

    internal suspend fun awaitTriageBeforeItem() {
        val triageBlocking = isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
        if (!triageBlocking) return
        val batchId = batchRecordId
        val yieldedLease = shouldYieldInsightCloudLeaseWhileAwaitingTriage(
            triageBlockingInQueue = true,
            holdsCloudLease = batchId != null && coordinator.holdsForegroundLease(batchId),
        )
        if (yieldedLease && batchId != null) {
            Log.i(TAG, "awaitTriageBeforeItem: yield cloud lease batchId=$batchId")
            foregroundTaskExecutor.releaseTurn(batchId)
        }
        try {
            while (
                isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value) &&
                coroutineContext.isActive &&
                !batchSession.cancelRequested
            ) {
                delay(TRIAGE_WAIT_POLL_MS)
            }
        } finally {
            if (yieldedLease &&
                batchId != null &&
                coroutineContext.isActive &&
                !batchSession.cancelRequested &&
                !isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value) &&
                !coordinator.holdsForegroundLease(batchId)
            ) {
                val (executed, total) = snapshotBatchUiProgress(
                    inFlight = false,
                    workRemaining = 0,
                )
                Log.i(TAG, "awaitTriageBeforeItem: re-acquire cloud lease batchId=$batchId")
                foregroundTaskExecutor.acquireTurn(
                    batchId,
                    aiInsightBatchProgressPhase(executed, total),
                )
            }
        }
    }

    internal suspend fun initActiveBatchUiForWorker(workQueueSize: Int): Pair<Int, Int> = mutex.withLock {
        val completed = processedLinks.size
        val total = (completed + workQueueSize).coerceAtLeast(1)
        activeBatchUi = ActiveBatchUiState(frozenTotal = total, displayedExecuted = completed)
        completed to total
    }

    internal suspend fun snapshotBatchUiProgress(
        inFlight: Boolean,
        workRemaining: Int,
    ): Pair<Int, Int> = mutex.withLock {
        val completed = processedLinks.size
        val pending = workRemaining
        val inflight = if (inFlight) 1 else 0
        val dynamicTotal = (completed + pending + inflight).coerceAtLeast(1)
        val dynamicExecuted = (completed + inflight).coerceIn(0, dynamicTotal)
        val ui = activeBatchUi
        if (ui == null) {
            return@withLock dynamicExecuted to dynamicTotal
        }
        val rawExecuted = (completed + inflight).coerceIn(0, ui.frozenTotal)
        ui.displayedExecuted = maxOf(ui.displayedExecuted, rawExecuted)
        ui.displayedExecuted to ui.frozenTotal
    }

    internal fun publishBatchProgress(recordId: String, executed: Int, total: Int) {
        coordinator.updateBatchProgressPhase(recordId, executed, total)
    }

    // 须在全部字段初始化之后：守护协程会读调度状态。
    init {
        watchOrphanInsightCards()
    }
}
