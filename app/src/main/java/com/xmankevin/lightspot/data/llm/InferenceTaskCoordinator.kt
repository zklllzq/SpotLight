package com.xmankevin.lightspot.data.llm

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentMap

import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceMetricsSnapshot
import com.xmankevin.lightspot.data.llm.cloud.CloudTaskMetricsLedger
import com.xmankevin.lightspot.data.llm.inference.InferenceDurationTracker
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
import com.xmankevin.lightspot.data.llm.inference.InferenceTaskCoordinatorMetrics
import com.xmankevin.lightspot.data.llm.inference.MnnContextMetrics
import com.xmankevin.lightspot.data.llm.inference.captureWorkTerminalSnapshot
import com.xmankevin.lightspot.data.llm.inference.enqueueDependencyChain
import com.xmankevin.lightspot.data.llm.inference.InferenceFailureReasonStore
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.llm.inference.formatBackendForDisplay
import com.xmankevin.lightspot.data.llm.inference.shouldCaptureOnDeviceMnnMetrics
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistory
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityLifecycle
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.InferenceHistoryRecorder
import com.xmankevin.lightspot.data.llm.orchestration.InferenceForegroundLeaseGate
import com.xmankevin.lightspot.data.llm.orchestration.InferenceLeaseRegistry
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskStateManager
import com.xmankevin.lightspot.data.llm.orchestration.aiInsightBatchProgressPhase
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageBlockingAiInsightInQueue
import com.xmankevin.lightspot.data.llm.orchestration.mergeMonotonicBatchProgress
import com.xmankevin.lightspot.data.llm.orchestration.InferenceForegroundQueueStructure
import com.xmankevin.lightspot.data.llm.orchestration.toForegroundStructure
import com.xmankevin.lightspot.data.llm.orchestration.toForegroundLeaseInputs
import com.xmankevin.lightspot.data.llm.orchestration.findForegroundTask
import com.xmankevin.lightspot.data.llm.inference.dequeueCancelledTask
/**
 * 推理任务协调器：统一管理推理任务的进度上报和状态。
 * 供 OnDeviceTaskQueue、LlmTaskRouter 等上报进度，供 UI 订阅展示。
 * 任务完成时写入历史记录，供推理任务列表页展示。
 */
class InferenceTaskCoordinator(
    private val historyStore: InferenceTaskHistoryDataStore? = null,
    internal val stageRecorder: InferenceStageRecorder? = null,
    internal val capabilityDisabledChecker: ((AiCapability) -> Boolean)? = null,
    private val dependencyReleaseNotifier: ((String, ForegroundWorkSlot?, List<InferenceTaskState>) -> Unit)? = null,
    internal val backgroundWorkStateNotifier: ((String) -> Unit)? = null,
    internal val interruptedTaskStore: com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore? = null,
) : InferenceProgressReporter {
    companion object {
        internal const val TAG = "InferenceTaskCoordinator"
        private const val RECENTLY_DEPARTED_CAPACITY = 64

        internal fun traceTaskLog(taskId: String, priority: Int, message: String) {
            if (taskId.isBlank()) return
            InferenceTaskExecutionLogCapture.append(taskId, priority, TAG, message)
            if (!BuildConfig.DEBUG) return
            runCatching {
                when (priority) {
                    Log.VERBOSE -> Log.v(TAG, message)
                    Log.DEBUG -> Log.d(TAG, message)
                    Log.INFO -> Log.i(TAG, message)
                    Log.WARN -> Log.w(TAG, message)
                    Log.ERROR -> Log.e(TAG, message)
                    else -> Log.d(TAG, message)
                }
            }
        }

        /** 首页收件箱批量分流（与 [InboxTriageRunner.triageInboxBuckets] 一致）；全局同时仅允许一条该类型任务。 */
        const val TASK_TYPE_INBOX_TRIAGE = "AI 分流"

        /** 首页批量 AI 速览：全局同时仅允许一条前台任务（整批一篇队列卡片）。 */
        const val TASK_TYPE_AI_INSIGHT = "AI 速览"

        /** 读者 AI 画像：全量/增量/后补刷新；全局同时仅允许一条前台任务。 */
        const val TASK_TYPE_AI_USER_PROFILE = "AI 画像"

        /** 单篇收藏：模型生成一句话总结 + 标签（与 [FavoriteSummaryRunner.generateFavoriteOneLineSummaryAndTags] 一致）。 */
        const val TASK_TYPE_FAVORITE_SUMMARY_FULL = "收藏一句话+标签"

        /** 单篇收藏：已有 AI 速览结论，仅向模型请求标签。 */
        const val TASK_TYPE_FAVORITE_TAGS_REUSE = "收藏标签（速览复用）"

        /** Main / Main Lite OpenCL 分块冷编译（无 decode tokens）。 */
        const val TASK_TYPE_OPENCL_CHUNK_COMPILE = "OpenCL 分块编译"

        /** 标签 → 主题归类（[TopicClassificationRunner]）；云端 / 端侧队列均排到队尾，让路于用户可见任务。 */
        const val TASK_TYPE_TOPIC_CLASSIFY = "主题分类"

        /** 同一 [articleLink] 在队列中同时仅允许一条收藏摘要任务（全量或速览复用二选一）。 */
        val FAVORITE_SUMMARY_TASK_TYPES: Set<String> = setOf(
            TASK_TYPE_FAVORITE_SUMMARY_FULL,
            TASK_TYPE_FAVORITE_TAGS_REUSE,
        )

        fun isFavoriteSummaryTaskType(taskType: String): Boolean =
            taskType in FAVORITE_SUMMARY_TASK_TYPES

        fun isOpenClChunkCompileTask(taskType: String): Boolean =
            taskType == TASK_TYPE_OPENCL_CHUNK_COMPILE || taskType.contains("OpenCL 分块")

        fun parseMnnContextMetrics(contextJson: String?) =
            InferenceTaskCoordinatorMetrics.parseMnnContextMetrics(contextJson)

        internal fun mergeMnnContextJson(existingJson: String?, incomingJson: String): String =
            InferenceTaskCoordinatorMetrics.mergeMnnContextJson(existingJson, incomingJson)

        internal fun resolveTokenMetricsForHistory(
            backend: String,
            mnnMetrics: MnnContextMetrics,
            cloudTotalTokens: Int?,
            cloudTokensPerSec: Double?,
            durationMs: Long,
        ): Pair<Int?, Double?> = InferenceTaskCoordinatorMetrics.resolveTokenMetricsForHistory(
            backend, mnnMetrics, cloudTotalTokens, cloudTokensPerSec, durationMs,
        )

        internal fun isCloudLane(backend: String): Boolean =
            InferenceTaskCoordinatorMetrics.isCloudLane(backend)

        internal fun isOnDeviceLane(backend: String): Boolean =
            InferenceTaskCoordinatorMetrics.isOnDeviceLane(backend)

        internal fun blocksSameForegroundLane(running: InferenceTaskState, newBackend: String): Boolean =
            InferenceTaskCoordinatorMetrics.blocksSameForegroundLane(running, newBackend)

        fun pickNextTaskToPromote(
            queuedTasks: List<InferenceTaskState>,
            completedTask: InferenceTaskState?,
        ): InferenceTaskState? = InferenceTaskCoordinatorMetrics.pickNextTaskToPromote(queuedTasks, completedTask)

    }

    /** 队首插入（insertAtFront 且已有排队任务时使用）。 */
    internal fun insertQueuedTaskAfter(
        queuedTasks: List<InferenceTaskState>,
        runningTasks: List<InferenceTaskState>,
        newTask: InferenceTaskState,
        afterTaskId: String?,
    ): List<InferenceTaskState> {
        val insertIndex = when {
            afterTaskId == null -> queuedTasks.size
            else -> {
                val inQueue = queuedTasks.indexOfFirst { it.taskId == afterTaskId }
                when {
                    inQueue >= 0 -> inQueue + 1
                    runningTasks.any { it.taskId == afterTaskId } -> 0
                    else -> queuedTasks.size
                }
            }
        }
        val merged = queuedTasks.toMutableList()
        merged.add(insertIndex.coerceIn(0, merged.size), newTask)
        return merged.mapIndexed { index, task -> task.copy(queuePosition = index + 1) }
    }

    /** 保证 [InferenceTaskState.dependencyPredecessorTaskId] 拓扑（委托 stateManager）。 */
    internal fun enforceDependencyPredecessorOrder(state: InferenceTaskQueueState): InferenceTaskQueueState =
        stateManager.enforceDependencyPredecessorOrder(state)

    internal fun finalizeForegroundQueueState(state: InferenceTaskQueueState): InferenceTaskQueueState =
        stateManager.finalizeForegroundQueueState(state)

    private fun demoteNonActiveRunningTasks(state: InferenceTaskQueueState): InferenceTaskQueueState =
        stateManager.demoteNonActiveRunningTasks(state)

    private fun demoteDependencyWaitingFromRunning(state: InferenceTaskQueueState): InferenceTaskQueueState =
        stateManager.demoteDependencyWaitingFromRunning(state)

    internal fun insertQueuedAtFront(
        state: InferenceTaskQueueState,
        task: InferenceTaskState,
    ): InferenceTaskQueueState = stateManager.insertQueuedAtFront(state, task)

    internal fun enqueueForegroundTask(
        state: InferenceTaskQueueState,
        newTask: InferenceTaskState,
        backend: String,
        isBackgroundBatch: Boolean,
    ): InferenceTaskQueueState = stateManager.enqueueForegroundTask(state, newTask, backend, isBackgroundBatch)

    /** 完成/失败/取消后：仅移除任务并重排队列序号；不预提升进运行组（由 worker [taskStarted] 驱动）。 */
    internal fun stateAfterRemoval(
        state: InferenceTaskQueueState,
        removedTaskId: String,
    ): InferenceTaskQueueState {
        val newRunning = state.runningTasks.filter { it.taskId != removedTaskId }.distinctBy { it.taskId }
        val newQueued = state.queuedTasks
            .filter { it.taskId != removedTaskId }
            .distinctBy { it.taskId }
            .mapIndexed { i, t -> t.copy(queuePosition = i + 1) }
        val withoutRemoved = state.copy(runningTasks = newRunning, queuedTasks = newQueued)
        val removedTask = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == removedTaskId }
        if (removedTask != null) recordDeparted(removedTaskId)
        val (releasedState, releasedDependents) = releaseDependentsOfRemovedPredecessor(
            withoutRemoved,
            removedTaskId,
        )
        val finalState = finalizeForegroundQueueState(releasedState)
        if (releasedDependents.isNotEmpty()) {
            dependencyReleaseNotifier?.invoke(
                removedTaskId,
                removedTask?.taskType?.let { foregroundWorkSlotForTaskType(it) },
                releasedDependents,
            )
        }
        return finalState
    }

    /**
     * 最近出队的任务 id（有界）。入队时据此区分「前序已出队」与「前序尚未入队」——
     * 后者是合法的先声明后入队，由 [finalizeForegroundQueueState] 拓扑重排。
     */
    private val recentlyDepartedTaskIds = LinkedHashSet<String>()

    private fun recordDeparted(taskId: String) {
        synchronized(recentlyDepartedTaskIds) {
            recentlyDepartedTaskIds.remove(taskId)
            recentlyDepartedTaskIds.add(taskId)
            if (recentlyDepartedTaskIds.size > RECENTLY_DEPARTED_CAPACITY) {
                recentlyDepartedTaskIds.remove(recentlyDepartedTaskIds.first())
            }
        }
    }

    internal fun hasDeparted(taskId: String): Boolean =
        synchronized(recentlyDepartedTaskIds) { taskId in recentlyDepartedTaskIds }

    /** 入队时声明的前序已出队：任务不挂依赖入队，并走与 [stateAfterRemoval] 相同的续跑通知。 */
    internal fun notifyEnqueuedWithDepartedPredecessor(predecessorId: String, task: InferenceTaskState) {
        dependencyReleaseNotifier?.invoke(predecessorId, null, listOf(task))
    }

    /**
     * 前序任务出队（完成/失败/取消）后，自动解除所有 [dependencyPredecessorTaskId] 指向它的后继等待。
     * 适用于画像→分流、分流→速览及任意声明式依赖链，避免各业务 worker 散落 taskDependencyCleared。
     *
     * @return 更新后的队列状态 + 被解除依赖的后继列表（供 [ForegroundWorkResumeRegistry] kick worker）。
     */
    private fun releaseDependentsOfRemovedPredecessor(
        state: InferenceTaskQueueState,
        removedPredecessorId: String,
    ): Pair<InferenceTaskQueueState, List<InferenceTaskState>> =
        stateManager.releaseDependentsOfRemovedPredecessor(state, removedPredecessorId)

    /** L2 调度层：状态管理器（_queueState + activeTaskIds 迁入；状态转移方法留本类经其 API 操作）。 */
    internal val stateManager = InferenceTaskStateManager()

    val queueState: StateFlow<InferenceTaskQueueState> get() = stateManager.queueState

    /** 运行组里仍持有前台租约的端侧任务（预向量化让路用；不含已完成未清残留）。 */
    fun hasActiveForegroundOnDeviceRunning(): Boolean {
        val activeIds = stateManager.snapshotActiveTaskIds()
        return queueState.value.runningTasks.any {
            !InferenceBackendLabels.isCloudLikeBackend(it.backend) &&
                !it.isBackgroundBatch &&
                it.taskId in activeIds
        }
    }

    /**
     * Per-task state flow：仅在该 task 状态变化时发射，避免 N 个列表项各自订阅 [queueState] 做 N 次 map。
     * 由 [updateQueueStateWithDiff] 在每次队列状态变更后同步。
     */
    private val taskStateFlows = ConcurrentHashMap<String, MutableStateFlow<InferenceTaskState?>>()

    fun taskStateFlow(taskId: String): StateFlow<InferenceTaskState?> =
        taskStateFlows.getOrPut(taskId) {
            MutableStateFlow(stateManager.currentQueueState().findForegroundTask(taskId))
        }

    /**
     * 包装 [stateManager.updateQueueState]：变更后 diff 旧新状态，仅更新发生变化的 per-task flow。
     * 这样 [rememberForegroundQueueTask] 订阅的 per-task flow 不会因无关 task 的 phase/progress 变化而触发 map。
     */
    internal inline fun updateQueueStateWithDiff(crossinline transform: (InferenceTaskQueueState) -> InferenceTaskQueueState) {
        val oldState = stateManager.currentQueueState()
        stateManager.updateQueueState { transform(it) }
        val newState = stateManager.currentQueueState()
        if (oldState === newState) return
        syncTaskStateFlows(oldState, newState)
    }

    private fun syncTaskStateFlows(old: InferenceTaskQueueState, new: InferenceTaskQueueState) {
        val oldTasks = (old.runningTasks + old.queuedTasks).associateBy { it.taskId }
        val newTasks = (new.runningTasks + new.queuedTasks).associateBy { it.taskId }
        newTasks.forEach { (taskId, task) ->
            val flow = taskStateFlows[taskId] ?: return@forEach
            if (flow.value != task) flow.value = task
        }
        oldTasks.keys.forEach { taskId ->
            if (taskId !in newTasks) {
                val flow = taskStateFlows[taskId] ?: return@forEach
                if (flow.value != null) flow.value = null
                // task 已移出队列，清理 entry 避免长期累积；UI 若仍订阅会经 getOrPut 重建（初始值=null，与清理前一致）
                taskStateFlows.remove(taskId)
            }
        }
    }

    internal val foregroundHistoryModeByTaskId = ConcurrentHashMap<String, ForegroundHistoryMode>()
    internal val workTerminalSnapshotByTaskId = ConcurrentHashMap<String, WorkTerminalSnapshot>()
    /** L3 记录层：历史记录写入器（historyStore + batch 状态三 map 迁入；lazy 等 scope 就绪）。 */
    internal val historyRecorder by lazy { InferenceHistoryRecorder(historyStore, scope) }

    /** 单测与不变量校验：当前活跃前台 taskId 快照。 */
    internal fun snapshotActiveTaskIds(): Set<String> = stateManager.snapshotActiveTaskIds()

    fun registerForegroundWork(
        taskId: String,
        taskType: String,
        historyMode: ForegroundHistoryMode = defaultForegroundHistoryMode(taskType),
    ) {
        foregroundHistoryModeByTaskId[taskId] = historyMode
    }

    /** 递增 batch 代际；旧 worker 在 dequeue 时须校验 [isCurrentBatchGeneration]。 */
    fun bumpBatchGeneration(taskId: String): Long {
        val next = historyRecorder.incBatchGeneration(taskId)
        traceTaskLog(taskId, Log.INFO, "batch_generation_bump: taskId=$taskId generation=$next")
        return next
    }

    fun currentBatchGeneration(taskId: String): Long = historyRecorder.getBatchGeneration(taskId)

    fun isCurrentBatchGeneration(taskId: String, generation: Long): Boolean =
        currentBatchGeneration(taskId) == generation

    /** 能力禁用 / batch 取消前：保留 terminal snapshot，禁止先 [taskCancelled] 清缓存。 */
    fun ensureWorkTerminalSnapshot(taskId: String) {
        captureWorkTerminalSnapshot(taskId)
    }

    internal fun resolveTerminalTask(
        taskId: String,
        stateSnapshot: InferenceTaskQueueState,
    ): WorkTerminalSnapshot? {
        val live = stateSnapshot.runningTasks.firstOrNull { it.taskId == taskId }
            ?: stateSnapshot.queuedTasks.firstOrNull { it.taskId == taskId }
        if (live != null) {
            return WorkTerminalSnapshot(
                taskId = live.taskId,
                taskType = live.taskType,
                backend = live.backend,
                articleTitle = live.articleTitle,
                articleLink = live.articleLink,
                modelPipeline = live.modelPipeline,
                pipelineDescription = live.pipelineDescription,
            )
        }
        return workTerminalSnapshotByTaskId[taskId]
    }

    /** L2 调度层：前台租约注册表（cloud/on_device 双 lane holder + lock 迁入）。 */
    internal val leaseRegistry = InferenceLeaseRegistry()

    /** L2 调度层：租约授予门禁与阻塞诊断（同一把 [InferenceLeaseRegistry.lock]）。 */
    private val leaseGate = InferenceForegroundLeaseGate(stateManager, leaseRegistry) { taskId, priority, message ->
        traceTaskLog(taskId, priority, message)
    }

    internal fun foregroundLaneIsCloud(backend: String): Boolean = leaseGate.laneIsCloud(backend)

    internal fun tryGrantForegroundLease(taskId: String): Boolean = leaseGate.tryGrant(taskId)

    fun releaseForegroundLease(taskId: String) = leaseGate.release(taskId)

    fun holdsForegroundLease(taskId: String): Boolean = leaseRegistry.holdsForegroundLease(taskId)

    /**
     * [ForegroundTaskExecutor.awaitTurn] 长时间拿不到租约时的阻塞原因（仅诊断，不改变状态）。
     * 返回 null 表示当前检查路径下无明确阻塞（可能为竞态下一拍即成功）。
     */
    fun diagnoseForegroundLeaseBlockReason(taskId: String): String? = leaseGate.diagnoseBlockReason(taskId)

    /** 只读：排队任务此刻拿不到前台租约（与 [tryGrantForegroundLease] 同一判定）。 */
    fun isForegroundLeaseBlocked(taskId: String): Boolean = leaseGate.isBlocked(taskId)

    /** 最后一次进度更新时间（D1：用于应用从后台恢复时检测任务是否卡死） */
    @Volatile
    internal var lastProgressUpdateMs: Long = 0L

    /** L3 记录层：耗时计时器（taskStartedAtMap / taskEnqueuedAtMap 迁入，PerItem 不含排队 / BatchCard 含整批生命周期）。 */
    internal val durationTracker = InferenceDurationTracker()

    /** 任务运行模式+链路，完成/失败时写入 record 后移除。Pair(runningModeLabel, pipelineDescription)。 */
    internal val taskPipelineMap = ConcurrentHashMap<String, Pair<String?, String?>>()

    /** 7 天 / 收藏 / 每日摘要：embedding 选材时卡片 phase 前缀；value 为主模型展示名（Main / DeepSeek V4 Pro）。 */
    internal val embeddingSummaryMainLabelByTaskId = ConcurrentHashMap<String, String>()

    /** AI 搜索任务完成前写入的结果 link 列表，taskCompleted 时写入 record 并移除。 */
    internal val searchResultLinksByTaskId = ConcurrentHashMap<String, List<String>>()

    /** 播客任务元数据，taskCompleted/taskFailed 时写入 record 并移除。Pair(podcastType, podcastStyle)。 */
    internal val podcastInfoByTaskId = ConcurrentHashMap<String, Pair<String, String>>()

    /** AI 速览 batch 进度单调槽：防止 schedule/worker 争写导致 executed/total 回退。 */
    internal val batchMonotonicProgress = ConcurrentHashMap<String, Pair<Int, Int>>()
    /** 用户已点停止：禁止分流进度把「停止中」盖掉。 */
    internal val cancellingTaskIds = ConcurrentHashMap.newKeySet<String>()

    /** batch 历史落库前即时预览：消除 finishForegroundWork 与 DataStore flow 之间的列表空白帧。 */
    internal val batchHistoryPreviewByTaskId = ConcurrentHashMap<String, InferenceTaskRecord>()
    private val _batchHistoryPreviewTick = MutableStateFlow(0)
    val batchHistoryPreviewTick: StateFlow<Int> = _batchHistoryPreviewTick.asStateFlow()

    fun snapshotBatchHistoryPreviews(): Map<String, InferenceTaskRecord> =
        snapshotConcurrentMap(batchHistoryPreviewByTaskId)

    fun clearBatchHistoryPreview(taskId: String) {
        if (batchHistoryPreviewByTaskId.remove(taskId) != null) {
            _batchHistoryPreviewTick.value++
        }
    }

    internal fun publishBatchHistoryPreview(record: InferenceTaskRecord) {
        batchHistoryPreviewByTaskId[record.taskId] = record
        _batchHistoryPreviewTick.value++
    }

    internal fun buildBatchHistoryPreviewRecord(
        snapshot: WorkTerminalSnapshot,
        stats: BatchWorkStats,
        outcome: ForegroundWorkOutcome,
        durationMs: Long,
    ): InferenceTaskRecord {
        val terminal = foregroundWorkOutcomeToBatchTerminal(outcome)
        val (success, partialSuccess) = BatchForegroundInferenceHistory.recordSuccessFlags(terminal)
        return InferenceTaskRecord(
            taskId = snapshot.taskId,
            taskType = snapshot.taskType,
            backend = snapshot.backend,
            articleTitle = stats.articleTitle ?: snapshot.articleTitle,
            articleLink = snapshot.articleLink,
            completedAt = System.currentTimeMillis(),
            durationMs = durationMs,
            success = success,
            partialSuccess = partialSuccess,
            itemCount = stats.processedItemCount,
            modelPipeline = snapshot.modelPipeline,
            pipelineDescription = snapshot.pipelineDescription,
            failureReason = stats.failureReason,
        )
    }

    /** L3 记录层：云侧分步耗时 / Token 用量账本，taskCompleted 时写入 record。 */
    internal val cloudMetricsLedger = CloudTaskMetricsLedger()

    /** 任务完成前缓存的 MNN 上下文 JSON，避免 unload/下一任务覆盖 [MnnNative.getLastContextJson]。 */
    internal val mnnContextJsonByTaskId = ConcurrentHashMap<String, String>()

    /** 任务进入「选材中」phase 的时间戳，用于最短展示时长。 */
    private val sourceSelectionPhaseShownAtMs = ConcurrentHashMap<String, Long>()

    internal val scope = CoroutineScope(Dispatchers.IO)

    internal val interruptedLedger = com.xmankevin.lightspot.data.llm.queue.OnDeviceInterruptedTaskLedger(interruptedTaskStore, scope)
    /**
     * 队列派生投影：只在投影值变化时发射。
     *
     * 必须 [SharingStarted.Eagerly]：资讯页生成播客后用户会离开该页再打开列表。
     * [SharingStarted.WhileSubscribed] 在无人订阅时 `.value` 停在初始空表，列表首帧和
     * 历史修剪都会把仍在 [queueState] 里的任务当成不存在。
     */
    private fun <T> queueProjection(initial: T, project: (InferenceTaskQueueState) -> T): StateFlow<T> =
        queueState.map(project).distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, initial)

    /** 推理任务列表用骨架流：仅当前台任务 id 列表/顺序变化时发射；单任务 phase/progress 更新走各 Lazy 项内的 [rememberForegroundQueueTask]。 */
    val foregroundQueueStructure: StateFlow<InferenceForegroundQueueStructure> =
        queueProjection(InferenceForegroundQueueStructure(), InferenceTaskQueueState::toForegroundStructure)

    /** 租约判定的输入变化时发射，供摘要卡等待态重新判定。 */
    val foregroundLeaseInputs: StateFlow<List<String>> =
        queueProjection(emptyList(), InferenceTaskQueueState::toForegroundLeaseInputs)

    /** 运行中/排队任务 id 集合；仅入队/出队变化时发射，供已中断列表去重与运行期缓存修剪。 */
    val activeQueueTaskIds: StateFlow<Set<String>> =
        queueProjection(emptySet()) { state -> (state.runningTasks + state.queuedTasks).map { it.taskId }.toSet() }

    fun cacheMnnContextJson(taskId: String, contextJson: String) {
        if (contextJson.isBlank()) return
        mnnContextJsonByTaskId.merge(taskId, contextJson) { old, inc ->
            mergeMnnContextJson(old, inc)
        }
    }

    internal fun resolveMnnContextJson(taskId: String, backend: String): String? {
        if (!shouldCaptureOnDeviceMnnMetrics(backend)) return null
        return mnnContextJsonByTaskId.remove(taskId)?.takeIf { it.isNotBlank() }
    }

    fun setCloudMetricsForTask(
        taskId: String,
        httpStatus: Int? = null,
        firstTokenMs: Long? = null,
        streamMs: Long? = null,
        apiEndpoint: String? = null,
    ) {
        cloudMetricsLedger.mergeStepMetrics(taskId, httpStatus, firstTokenMs, streamMs, apiEndpoint)
    }

    /** DeepSeek Chat 响应 `usage` 写入任务 metrics，供 [taskCompleted] 落入历史记录。 */
    fun setCloudTokenMetricsForTask(
        taskId: String,
        totalTokens: Int,
        tokensPerSec: Double?,
    ) {
        cloudMetricsLedger.mergeTokenMetrics(taskId, totalTokens, tokensPerSec)
    }

    fun recordStage(
        taskId: String,
        stageId: String,
        label: String,
        durationMs: Long,
        status: String = "ok",
        detail: String? = null,
    ) {
        stageRecorder?.record(taskId, stageId, label, durationMs, status, detail)
    }

    /** 标记任务走 Embedding 选材；「使用模型」行展示 Embedding → 主模型，phase 仍为选材中/生成中/请求中。 */
    fun markEmbeddingSummaryPipeline(taskId: String, mainModelLabel: String) {
        if (taskId.isBlank() || mainModelLabel.isBlank()) return
        val label = mainModelLabel.trim()
        embeddingSummaryMainLabelByTaskId[taskId] = label
        updateModelPipeline(
            taskId = taskId,
            runningModeLabel = null,
            pipelineDescription = SummaryInferenceStages.phaseForMain(label),
        )
    }

    internal fun decorateSummaryTaskPhase(taskId: String, rawPhase: String): String {
        val mainLabel = embeddingSummaryMainLabelByTaskId[taskId] ?: return rawPhase
        return SummaryInferenceStages.decoratePhase(rawPhase, mainLabel)
    }

    internal fun isSourceSelectionPhase(phase: String): Boolean =
        phase.trim() == SummaryInferenceStages.PHASE_SOURCE_SELECTION

    internal fun markSourceSelectionPhaseShown(taskId: String) {
        sourceSelectionPhaseShownAtMs.putIfAbsent(taskId, System.currentTimeMillis())
    }

    internal fun clearSourceSelectionPhaseTracking(taskId: String) {
        sourceSelectionPhaseShownAtMs.remove(taskId)
    }

    /**
     * 选材结束后、切换至下一阶段前调用：保证「选材中」在卡片上至少展示 [SummaryInferenceStages.MIN_SOURCE_SELECTION_PHASE_MS]。
     */
    suspend fun awaitMinSourceSelectionPhaseElapsed(
        taskId: String,
        minMs: Long = SummaryInferenceStages.MIN_SOURCE_SELECTION_PHASE_MS,
    ) {
        val shownAt = sourceSelectionPhaseShownAtMs[taskId] ?: return
        val elapsed = System.currentTimeMillis() - shownAt
        if (elapsed < minMs) {
            delay(minMs - elapsed)
        }
        clearSourceSelectionPhaseTracking(taskId)
    }

    /** 批量云端任务结束时：合并并取出分步耗时（如首页 AI 速览 bg_ai_insight_*）。 */
    fun drainMergedCloudStageEvents(taskId: String): List<InferenceStageEvent>? {
        val raw = stageRecorder?.drainForTask(taskId).orEmpty()
        if (raw.isEmpty()) return null
        return InferenceStageEventMerge.mergeCloudStageEvents(raw)
    }

    /** 读取尚未 taskCompleted 的云侧 metrics（单测与调试）。 */
    internal fun snapshotCloudMetricsForTask(taskId: String): CloudInferenceMetricsSnapshot? =
        cloudMetricsLedger.snapshot(taskId)

    /**
     * 手动写入推理历史（如批量 AI 速览）时，从云侧 metrics 解析 Token 与展示用吞吐。
     * [durationMs] 为任务墙钟总耗时，用于在有多轮 DeepSeek 请求时推算整体 t/s。
     */
    internal fun cloudTokenFieldsForHistoryRecord(taskId: String, durationMs: Long): Pair<Int?, Double?> =
        cloudMetricsLedger.tokenFieldsForHistoryRecord(taskId, durationMs)

    /** 批量任务历史已落库后丢弃运行时云侧 metrics，避免 map 长期堆积。 */
    internal fun discardCloudMetricsForTask(taskId: String) {
        cloudMetricsLedger.remove(taskId)
    }

    /** 手动写入推理历史前取出 MNN 上下文（与 [taskCompleted] 相同清理语义）。 */
    internal fun takeMnnContextJsonForHistory(taskId: String, backend: String): String? =
        resolveMnnContextJson(taskId, backend)

    /** 手动写入推理历史前取出阶段记录（避免与 [taskCompleted] 重复 drain）。 */
    internal fun drainRawStageEventsForHistory(taskId: String): List<InferenceStageEvent> =
        stageRecorder?.drainForTask(taskId).orEmpty()

    /** 为 AI 搜索任务设置结果 link 列表，供 taskCompleted 时写入历史记录。 */
    fun setSearchResultLinksForTask(taskId: String, links: List<String>) {
        searchResultLinksByTaskId[taskId] = links
    }

    /** 为播客任务设置类型与风格，供 taskCompleted/taskFailed 时写入历史记录。 */
    fun setPodcastInfoForTask(taskId: String, podcastType: String, podcastStyle: String) {
        podcastInfoByTaskId[taskId] = podcastType to podcastStyle
    }

    /**
     * 能力设为「不运行」时，从排队/运行组移除对应 **PerItem** 任务卡片。
     * 首页 batch 三卡须经 [ForegroundCapabilityLifecycle] → [ForegroundWorkResumeRegistry.stopForCapabilityDisabled]。
     */
    suspend fun evictPerItemTasksForDisabledCapability(capability: AiCapability): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.evictPerItemTasksForDisabledCapability") {
        val snap = stateManager.currentQueueState()
        val batchTaskTypes = setOf(
            TASK_TYPE_AI_INSIGHT,
            TASK_TYPE_INBOX_TRIAGE,
            TASK_TYPE_AI_USER_PROFILE,
        )
        val toEvict = (snap.runningTasks + snap.queuedTasks).filter { task ->
            ForegroundTaskCapabilityGate.capabilityForTaskType(task.taskType) == capability &&
                task.taskType !in batchTaskTypes
        }.map { it.taskId }
        if (toEvict.isEmpty()) return
        Log.i(TAG, "evictPerItemTasksForDisabledCapability: capability=${capability.key} taskIds=$toEvict")
        toEvict.forEach { taskCancelled(it) }
    }

    /**
     * 首页分流链**单次**入队：在排队组末尾连续写入 画像→分流→速览（速览可选，能力禁用时省略）。
     * 禁止分三次 [taskEnqueued]（画像 preEnqueue、分流、速览）导致顺序变成 分流→速览→画像。
     */
    fun enqueueHomeInboxDependencyChain(
        profileTask: InferenceTaskState?,
        triageTask: InferenceTaskState,
        insightTask: InferenceTaskState?,
    ): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.enqueueHomeInboxDependencyChain") {
        if (triageTask.taskType != TASK_TYPE_INBOX_TRIAGE) return false
        insightTask?.let { if (it.taskType != TASK_TYPE_AI_INSIGHT) return false }
        profileTask?.let { if (it.taskType != TASK_TYPE_AI_USER_PROFILE) return false }
        return enqueueDependencyChain(
            HomeForegroundPipeline.homeInboxDependencyChainRequest(profileTask, triageTask, insightTask),
        )
    }

    /** 将已在排队组中的任务移动到指定前序任务之后。 */
    fun taskMoveQueuedAfter(taskId: String, afterTaskId: String?) {
        traceTaskLog(taskId, Log.DEBUG, "taskMoveQueuedAfter: taskId=$taskId, after=$afterTaskId")
        updateQueueStateWithDiff { state ->
            val task = state.queuedTasks.firstOrNull { it.taskId == taskId } ?: return@updateQueueStateWithDiff state
            val without = state.queuedTasks.filter { it.taskId != taskId }
            val queued = insertQueuedTaskAfter(
                queuedTasks = without,
                runningTasks = state.runningTasks,
                newTask = task,
                afterTaskId = afterTaskId,
            )
            state.copy(queuedTasks = queued)
        }
    }

    /** 对当前排队组重新施加 [dependencyPredecessorTaskId] 拓扑（lane 阻塞 append 等导致漂移后调用）。 */
    fun enforceQueuedDependencyOrder() {
        updateQueueStateWithDiff { finalizeForegroundQueueState(it) }
    }

    /** 业务依赖已满足：清除等待原因并留在排队组，直至 worker [taskStarted]。
     *
     * **优先**依赖 [stateAfterRemoval] 内 [releaseDependentsOfRemovedPredecessor]（前序完成/失败/取消出队时自动解除直接后继）。
     * 仅在前序仍在队列、但业务已确认可提前展示「排队中」时手动调用（如 lane 拓扑校正）；不得替代前序出队后的自动释放。
     */
    fun taskDependencyCleared(taskId: String, phase: String = "准备中") {
        traceTaskLog(taskId, Log.DEBUG, "taskDependencyCleared: taskId=$taskId, phase=$phase")
        updateQueueStateWithDiff { state ->
            val base = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId } ?: return@updateQueueStateWithDiff state
            val cleared = base.copy(
                status = InferenceTaskState.TaskStatus.Queued,
                phase = "排队中",
                dependencyPhase = null,
                dependencyPredecessorTaskId = null,
            )
            val withoutTask = state.copy(
                runningTasks = state.runningTasks.filter { it.taskId != taskId },
                queuedTasks = state.queuedTasks.filter { it.taskId != taskId },
            )
            finalizeForegroundQueueState(
                withoutTask.copy(queuedTasks = withoutTask.queuedTasks + cleared),
            )
        }
    }

    /** 终态写历史前解析任务类型（运行/排队组内查找）。 */
    fun foregroundTaskTypeOrNull(taskId: String): String? =
        stateManager.currentQueueState().let { state ->
            (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId }?.taskType
        }

    /**
     * 速览 batch worker 空转退出（pending 丢失/未处理任何条目）：从运行组退回排队组，保持同一 taskId。
     */
    fun requeueForegroundBatchAfterEmptyWorkerAbort(taskId: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.requeueForegroundBatchAfterEmptyWorkerAbort") {
        stateManager.removeActiveTaskId(taskId)
        releaseForegroundLease(taskId)
        updateQueueStateWithDiff { state ->
            val running = state.runningTasks.firstOrNull { it.taskId == taskId }
            if (running == null) return@updateQueueStateWithDiff state
            val triageBlocking = isInboxTriageBlockingAiInsightInQueue(state)
            val triageAnchorId = (state.runningTasks + state.queuedTasks)
                .firstOrNull { it.taskType == TASK_TYPE_INBOX_TRIAGE }
                ?.taskId
            val demoted = running.copy(
                status = InferenceTaskState.TaskStatus.Queued,
                phase = when {
                    running.phase.startsWith("生成中") && triageBlocking &&
                        running.taskType == TASK_TYPE_AI_INSIGHT ->
                        AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
                    running.phase.startsWith("生成中") -> "排队中"
                    running.phase == InferenceTaskState.PHASE_CANCELLING -> "排队中"
                    else -> running.phase
                },
                dependencyPhase = if (triageBlocking && running.taskType == TASK_TYPE_AI_INSIGHT) {
                    AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
                } else {
                    running.dependencyPhase
                },
                dependencyPredecessorTaskId = if (triageBlocking && running.taskType == TASK_TYPE_AI_INSIGHT) {
                    triageAnchorId ?: running.dependencyPredecessorTaskId
                } else {
                    running.dependencyPredecessorTaskId
                },
            )
            val without = state.copy(
                runningTasks = state.runningTasks.filter { it.taskId != taskId },
                queuedTasks = state.queuedTasks.filter { it.taskId != taskId },
            )
            finalizeForegroundQueueState(without.copy(queuedTasks = without.queuedTasks + demoted))
        }
        // Bug B 根治：worker 空退/无成果 requeue 后立即通知后台调度恢复，避免 38 秒空窗等外部触发。
        backgroundWorkStateNotifier?.invoke("batch-requeue-after-empty-abort")
    }

    /**
     * Worker 即将 [ForegroundTaskExecutor.acquireTurn] 前：若前序已不在队列则清除残留 dependency，避免租约轮询空转。
     */
    fun prepareForegroundTaskForLease(taskId: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.prepareForegroundTaskForLease") {
        updateQueueStateWithDiff { state ->
            val base = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId }
                ?: return@updateQueueStateWithDiff state
            val predId = base.dependencyPredecessorTaskId
            val predStillQueued = predId != null &&
                (state.runningTasks + state.queuedTasks).any { it.taskId == predId }
            if (base.dependencyPhase == null && predStillQueued) return@updateQueueStateWithDiff state
            if (base.dependencyPhase == null && predId == null) return@updateQueueStateWithDiff state
            if (predStillQueued && base.dependencyPhase != null) return@updateQueueStateWithDiff state
            val cleared = base.copy(
                dependencyPhase = null,
                dependencyPredecessorTaskId = null,
                status = InferenceTaskState.TaskStatus.Queued,
                phase = if (base.phase.startsWith("等待")) "排队中" else base.phase,
            )
            val without = state.copy(
                runningTasks = state.runningTasks.filter { it.taskId != taskId },
                queuedTasks = state.queuedTasks.filter { it.taskId != taskId },
            )
            finalizeForegroundQueueState(without.copy(queuedTasks = without.queuedTasks + cleared))
        }
    }

    /** 用户取消：立即更新 phase，卡片仍留运行/排队组直至 [finishForegroundWork] 写历史并出队。 */
    fun markForegroundTaskCancelling(taskId: String, phase: String = InferenceTaskState.PHASE_CANCELLING) {
        cancellingTaskIds.add(taskId)
        traceTaskLog(taskId, Log.WARN, "markForegroundTaskCancelling: taskId=$taskId")
        applyTaskPhaseUpdate(taskId, phase, touchProgressClock = taskId in stateManager.activeTaskIds)
    }

    fun isForegroundTaskCancelling(taskId: String): Boolean = taskId in cancellingTaskIds

    override fun updatePhase(taskId: String, phase: String) {
        if (taskId !in stateManager.activeTaskIds) {
            Log.w(TAG, "updatePhase: taskId=$taskId not in stateManager.activeTaskIds")
            return
        }
        applyTaskPhaseUpdate(taskId, phase, touchProgressClock = true)
    }

    /**
     * 更新排队中或运行中任务的 phase（含 batch 占位卡进度）；不要求 [activeTaskIds]。
     * 运行中任务在已 [taskStarted] 后仍应优先走 [updatePhase]。
     */
    fun updateTrackedTaskPhase(taskId: String, phase: String) {
        val tracked = (stateManager.currentQueueState().runningTasks + stateManager.currentQueueState().queuedTasks)
            .any { it.taskId == taskId }
        if (!tracked) {
            Log.w(TAG, "updateTrackedTaskPhase: taskId=$taskId not in queue")
            return
        }
        applyTaskPhaseUpdate(taskId, phase, touchProgressClock = taskId in stateManager.activeTaskIds)
    }

    /**
     * AI 速览 batch 卡专用进度：executed/total 单调递增，防止 schedule 与 worker 争写 phase。
     * worker 运行中走 [updatePhase]；排队占位走 [updateTrackedTaskPhase]。
     */
    fun updateBatchProgressPhase(taskId: String, executed: Int, total: Int) {
        val queueSnap = stateManager.currentQueueState()
        val tracked = (queueSnap.runningTasks + queueSnap.queuedTasks).firstOrNull { it.taskId == taskId }
        if (tracked?.dependencyPhase != null) {
            return
        }
        val previous = batchMonotonicProgress[taskId]
        val merged = mergeMonotonicBatchProgress(
            previous = previous,
            executed = executed,
            total = total,
        )
        if (merged == previous) return
        batchMonotonicProgress[taskId] = merged
        val phase = aiInsightBatchProgressPhase(merged.first, merged.second)
        if (taskId in stateManager.activeTaskIds) {
            applyTaskPhaseUpdate(taskId, phase, touchProgressClock = true)
        } else {
            val tracked = (stateManager.currentQueueState().runningTasks + stateManager.currentQueueState().queuedTasks)
                .any { it.taskId == taskId }
            if (tracked) {
                applyTaskPhaseUpdate(taskId, phase, touchProgressClock = false)
            }
        }
    }

    fun clearBatchProgressMonotonic(taskId: String) {
        batchMonotonicProgress.remove(taskId)
    }

    private fun applyTaskPhaseUpdate(taskId: String, phase: String, touchProgressClock: Boolean) {
        val decoratedPhase = decorateSummaryTaskPhase(taskId, phase)
        if (
            taskId in cancellingTaskIds &&
            phase != InferenceTaskState.PHASE_CANCELLING &&
            decoratedPhase != InferenceTaskState.PHASE_CANCELLING
        ) {
            traceTaskLog(
                taskId,
                Log.DEBUG,
                "updatePhase ignored while cancelling: taskId=$taskId phase=$decoratedPhase",
            )
            return
        }
        val currentPhase = (stateManager.currentQueueState().runningTasks + stateManager.currentQueueState().queuedTasks)
            .firstOrNull { it.taskId == taskId }?.phase
        if (currentPhase == decoratedPhase) return
        if (isSourceSelectionPhase(decoratedPhase)) {
            markSourceSelectionPhaseShown(taskId)
        }
        traceTaskLog(taskId, Log.DEBUG, "updatePhase: taskId=$taskId, phase=$decoratedPhase")
        if (touchProgressClock) {
            lastProgressUpdateMs = System.currentTimeMillis()
        }
        updateQueueStateWithDiff { state ->
            state.copy(
                runningTasks = state.runningTasks.map {
                    if (it.taskId == taskId) it.copy(phase = decoratedPhase) else it
                },
                queuedTasks = state.queuedTasks.map {
                    if (it.taskId == taskId) it.copy(phase = decoratedPhase) else it
                },
            )
        }
        notifyLiveUpdateSync()
    }
    
    /** 队列/阶段变更：供 InferenceService 按车道重同步通知。 */
    private var phaseUpdateCallback: (() -> Unit)? = null
    
    /**
     * 设置阶段更新回调（由 InferenceService 调用）。
     */
    fun setPhaseUpdateCallback(callback: () -> Unit) {
        phaseUpdateCallback = callback
    }

    internal fun notifyLiveUpdateSync() {
        phaseUpdateCallback?.invoke()
    }

    /** D1：供 OnDeviceTaskQueue.onAppResumed() 检测任务是否卡死（距离上次进度更新是否超时）。 */
    fun getLastProgressUpdateMs(): Long = lastProgressUpdateMs

    /**
     * D1：长耗时推理期间仅刷新「最后进度时间戳」，不改变 UI phase。
     * 用于避免前后台切换时把仍在运行的长任务误判为卡死。
     */
    fun touchTaskProgress(taskId: String) {
        if (taskId !in stateManager.activeTaskIds) return
        lastProgressUpdateMs = System.currentTimeMillis()
    }

    override fun updateBackend(taskId: String, backend: String) {
        if (taskId !in stateManager.activeTaskIds) return
        Log.d(TAG, "updateBackend: taskId=$taskId, backend=$backend")
        updateQueueStateWithDiff { state ->
            val task = state.runningTasks.find { it.taskId == taskId }
            val isHybridPodcast = task?.backend == "云端+端侧"
            val updated = state.runningTasks.map {
                if (it.taskId != taskId) it
                else if (isHybridPodcast) {
                    it.copy(modelPipeline = "云端 · " + formatBackendForDisplay(backend))
                } else it.copy(backend = backend)
            }
            state.copy(runningTasks = updated)
        }
        notifyLiveUpdateSync()
    }

    override fun updateModelPipeline(taskId: String, runningModeLabel: String?, pipelineDescription: String?) {
        taskPipelineMap.merge(taskId, (runningModeLabel to pipelineDescription)) { old, inc ->
            (inc.first ?: old.first) to (inc.second ?: old.second)
        }
        if (taskId !in stateManager.activeTaskIds) return
        Log.d(TAG, "updateModelPipeline: taskId=$taskId, runningMode=$runningModeLabel, pipelineDesc=$pipelineDescription")
        updateQueueStateWithDiff { state ->
            val task = state.runningTasks.find { it.taskId == taskId }
            val isHybridPodcast = task?.backend == "云端+端侧"
            val updated = state.runningTasks.map {
                if (it.taskId != taskId) it
                else it.copy(
                    modelPipeline = when {
                        isHybridPodcast && runningModeLabel != null -> runningModeLabel
                        else -> runningModeLabel ?: it.modelPipeline
                    },
                    pipelineDescription = pipelineDescription ?: it.pipelineDescription
                )
            }
            state.copy(runningTasks = updated)
        }
        notifyLiveUpdateSync()
    }

    /**
     * 任务完成或带进度的失败。从运行组或排队组清掉并写历史；下一任务 phase 为「准备中」。
     * [searchResultLinks]：AI 搜索结果 link，云端完成时由调用方传入，端侧由 [setSearchResultLinksForTask] 提前写入。
     * [partialSuccess] 为真时历史展示「部分运行成功」（端侧分流/翻译）；云路径恒 false。
     */
    suspend fun taskCompleted(
        taskId: String,
        searchResultLinks: List<String>? = null,
        partialSuccess: Boolean = false,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.taskCompleted") {
        finishForegroundWork(
            taskId = taskId,
            outcome = if (partialSuccess) {
                ForegroundWorkOutcome.FailedWithProgress
            } else {
                ForegroundWorkOutcome.Completed
            },
            searchResultLinks = searchResultLinks,
            partialSuccessFlag = partialSuccess,
        )
    }

    internal val failureReasons = InferenceFailureReasonStore()

    /** 历史删除等场景：清理指定 taskId 的运行期执行情况缓存。 */
    fun purgeRuntimeCachesForTask(taskId: String) {
        if (taskId.isBlank()) return
        embeddingSummaryMainLabelByTaskId.remove(taskId)
        clearSourceSelectionPhaseTracking(taskId)
        durationTracker.removeForTask(taskId)
        taskPipelineMap.remove(taskId)
        searchResultLinksByTaskId.remove(taskId)
        podcastInfoByTaskId.remove(taskId)
        cloudMetricsLedger.remove(taskId)
        mnnContextJsonByTaskId.remove(taskId)
        stageRecorder?.discard(taskId)
        foregroundHistoryModeByTaskId.remove(taskId)
        workTerminalSnapshotByTaskId.remove(taskId)
        historyRecorder.purgeForTask(taskId)
    }

    /**
     * 移除不在保留集中的运行期 taskId 映射。
     * 仍在 [queueState] 运行组或排队组的任务一律保留：历史修剪发生在推理列表未打开时，
     * 不得把文章播客等尚未终态的开始时间清掉，否则 [finishForegroundWork] 会丢掉卡片且不写历史。
     */
    fun pruneRuntimeCachesExcept(retainedTaskIds: Set<String>) {
        val keep = (retainedTaskIds + liveQueueTaskIds()).filter { it.isNotBlank() }.toSet()
        fun pruneMap(map: ConcurrentHashMap<String, *>) {
            map.keys.toList().forEach { id -> if (id !in keep) map.remove(id) }
        }
        durationTracker.pruneExcept(keep)
        pruneMap(taskPipelineMap)
        pruneMap(searchResultLinksByTaskId)
        pruneMap(podcastInfoByTaskId)
        cloudMetricsLedger.pruneExcept(keep)
        pruneMap(mnnContextJsonByTaskId)
        pruneMap(sourceSelectionPhaseShownAtMs)
    }

    /** 协调器队列里的任务 id。[queueState] 是真相，不读订阅型投影。 */
    internal fun liveQueueTaskIds(): Set<String> =
        (stateManager.currentQueueState().runningTasks + stateManager.currentQueueState().queuedTasks)
            .map { it.taskId }
            .filter { it.isNotBlank() }
            .toSet()

    /**
     * 任务取消：从 runningTasks 与 queuedTasks 两处同时清理；不预提升下一条进运行组。
     * 卡片当场出队，返回前中断快照已删完。调用方常在自己的协程已被取消时收尾，删快照不得跟着被打断。
     */
    suspend fun taskCancelled(taskId: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.taskCancelled") {
        val epochs = dequeueCancelledTask(taskId)
        withContext(NonCancellable) { interruptedLedger.removeAndAwait(taskId, epochs) }
    }

    /** 非挂起调用方的取消入口：卡片当场出队，删快照在本作用域完成。挂到页面作用域会丢，挂到推理单线程要等生成返回。 */
    fun requestTaskCancelled(taskId: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.requestTaskCancelled") {
        interruptedLedger.removeAll(setOf(taskId), dequeueCancelledTask(taskId))
    }

    /**
     * 清空所有任务：取消所有任务时调用。
     */
    fun clearAll(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InferenceTaskCoordinator.clearAll") {
        Log.d(TAG, "clearAll")
        interruptedLedger.removeAll(liveQueueTaskIds())
        stateManager.clearActiveTaskIds()
        cancellingTaskIds.clear()
        leaseRegistry.clearAll()
        durationTracker.clear()
        taskPipelineMap.clear()
        stateManager.clearQueueState()
    }
}

