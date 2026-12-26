package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome
import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialFailurePolicy
import kotlinx.coroutines.CancellationException

import com.xmankevin.lightspot.data.llm.inboxtriage.buildInboxTriageArticleTitle
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistory
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundTerminalOutcome
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.llm.inference.submitBatchForegroundStats
/**
 * 前台工作任务生命周期契约：队列替换策略、终态、历史模式、batch 代际。
 * 所有前台任务类型经 [InferenceTaskCoordinator] 同一套 API，禁止按单一场景打补丁。
 *
 * ## 架构分层（全 AI 能力与排队系统关系）
 *
 * | 层 | 组件 | 职责 |
 * |----|------|------|
 * | **队列** | [InferenceTaskCoordinator] | 卡片入队/运行组、中断快照、杀进程待重试、`dependencyPredecessorTaskId`、双 lane 租约、`activeTaskIds`、出队自动 [releaseDependentsOfRemovedPredecessor] |
 * | **执行门禁** | [ForegroundTaskExecutor] | `awaitTurn` / `runWithLease` / `acquireTurn`；唯一路径 `taskStarted` → 生成中 |
 * | **决策** | [HomeForegroundPipeline] 等 | 纯函数：何时 bump 分流、何时阻塞 batch worker（无 IO） |
 * | **Batch 终态** | [ForegroundBatchWorkSession] / [commitInboxTriageBatchForegroundStats] | 租约 + finishForegroundWork + submitBatchForegroundStats 单路径；取消幂等；分流须在 DataStore IO 前 commit 历史 |
 * | **Scheduler** | [AiProfileScheduler]、[AiInsightBatchScheduler]、[com.xmankevin.lightspot.data.llm.cloud.CloudTaskQueue]、端侧队列 | pending 合并、worker 协程、持租约执行；速览 schedule 见 [AiInsightScheduleTrigger] |
 * | **续跑** | [ForegroundWorkResumeProvider] + [ForegroundWorkResumeRegistry] | runPending / 依赖解除 / 阻塞解除后统一 kick worker |
 * | **runPending 门面** | [ForegroundWorkRunPendingStore] | 按 [ForegroundWorkSlot] 读写各能力 DataStore，冷启动 UI 只认 slot |
 * | **PerItem 前台** | SummaryCoordinator、LlmTaskRouter、OnDeviceTaskQueue 等 | 单任务 `taskEnqueued` + `runWithLease`，无 batch Provider |
 * | **后台** | PreVecScheduler | 经 [DeferredBackgroundWorkResume] 在 batch 阻塞解除后恢复 |
 *
 * ## 依赖链不变量（[InferenceTaskState.dependencyPredecessorTaskId] / [InferenceTaskState.dependencyPhase]）
 *
 * 1. **直接后继（按 id 关联，非队列相邻）**：`dependencyPredecessorTaskId = P` 表示本任务声明在等 **P**；
 *    P 仍在前台队列中时保持「待 xxx」。解除范围 = 所有 pred 指向 P 的任务，**与排队组里是否紧挨着 P 无关**
 *    （中间可插入 AI 收藏、AI 翻译等独立任务）。不跨级（画像出队只放分流，不放速览）。
 * 2. **前序出队自动释放**：P 经 [InferenceTaskCoordinator.finishForegroundWork] /
 *    [InferenceTaskCoordinator.taskCancelled] 出队后，[releaseDependentsOfRemovedPredecessor]
 *    清除上述直接后继的 `dependencyPhase` 与 `dependencyPredecessorTaskId`，phase 置「排队中」，
 *    **不**自动 [InferenceTaskCoordinator.taskStarted]，**不**插队到队首。
 * 3. **解除依赖 ≠ 轮到它跑**：后继变为可排队后，仍按排队组顺序 + [ForegroundTaskExecutor.awaitTurn]
 *    双 lane 租约决定谁先「生成中」；前序出队时 [ForegroundWorkResumeRegistry.notifyDependentsReleased] kick 对应 Scheduler。
 * 4. **排队 ≠ 生成中**：进入 running /「生成中」须经租约 + worker [InferenceTaskCoordinator.taskStarted]。
 * 5. **前台租约双 lane**：云端与端侧各至多一个非 batch 前台任务持有租约，同 lane 互斥。
 * 6. **手动 [InferenceTaskCoordinator.taskDependencyCleared]**：仅当前序 **仍在队列**、但需提前改展示 /
 *    lane 顺序时使用；前序已出队时须依赖自动释放，禁止在业务 VM 重复调用。
 * 7. **声明式入队**：[ForegroundDependencyChainRequest] /
 *    [InferenceTaskCoordinator.enqueueHomeInboxDependencyChain] 一次写入链上任务及前序 id。
 * 8. **batch 续跑**：各 [ForegroundWorkSlot] 实现 [ForegroundWorkResumeProvider]；禁止在 VM 散落 registerResumeHandler。
 *
 * ## 能力开关 lifecycle（[ForegroundCapabilityLifecycle]）
 *
 * 1. **禁用**：`OnDeviceLlmDataStore.setModelChoiceForCapability(DISABLED)` → [ForegroundCapabilityLifecycle.onCapabilityDisabled]；
 *    batch 三卡经 [ForegroundWorkResumeProvider.stopForCapabilityDisabled]（cancelWithProgress + 部分历史），
 *    **禁止**协调器裸 [InferenceTaskCoordinator.taskCancelled] 清 batch snapshot。
 * 2. **PerItem**：同能力非 batch 任务经 [InferenceTaskCoordinator.evictPerItemTasksForDisabledCapability]。
 * 3. **重新启用**：[ForegroundCapabilityLifecycle.onCapabilityReEnabled] 清 capability stub、
 *    [ArticleInsightDataStore.markRescheduleBatchPending]、Provider [resumeAfterCapabilityReEnabled]。
 * 4. **userStop 与 capability 禁用分离**：用户列表取消设 userStop；能力禁用不设，以便 re-enable 自动续跑。
 */
enum class ForegroundHistoryMode {
    /** 单任务一条历史（每日简报、翻译等）。 */
    PerItem,

    /** 整批单卡历史（batch 前台任务）。 */
    BatchCard,
}

enum class ForegroundWorkOutcome {
    Completed,
    Failed,
    CancelledWithProgress,
    FailedWithProgress,
}

/** 可被依赖链替换的排队 slot；仅替换排队组中、且不在 [activeTaskIds] 的同类 slot。 */
enum class ForegroundWorkSlot {
    HomeInboxTriage,
    HomeAiInsight,
    HomeAiProfile,
}

fun foregroundWorkSlotForTaskType(taskType: String): ForegroundWorkSlot? = when (taskType) {
    InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE -> ForegroundWorkSlot.HomeInboxTriage
    InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT -> ForegroundWorkSlot.HomeAiInsight
    InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE -> ForegroundWorkSlot.HomeAiProfile
    else -> null
}

fun defaultForegroundHistoryMode(taskType: String): ForegroundHistoryMode = when (taskType) {
    InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
    InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
    InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
    -> ForegroundHistoryMode.BatchCard
    else -> ForegroundHistoryMode.PerItem
}

data class WorkTerminalSnapshot(
    val taskId: String,
    val taskType: String,
    val backend: String,
    val articleTitle: String?,
    val articleLink: String?,
    val modelPipeline: String?,
    val pipelineDescription: String?,
)

data class BatchWorkStats(
    val durationMs: Long,
    val processedItemCount: Int,
    val executedSuccessCount: Int = processedItemCount,
    val articleTitle: String? = null,
    val aiInsightArticleLinks: List<String>? = null,
    val usedCloud: Boolean? = null,
    /** 硬失败原因（如未配置 DeepSeek 密钥），写入 [InferenceTaskRecord.failureReason]。 */
    val failureReason: String? = null,
)

data class ForegroundDependencyChainRequest(
    val chain: List<InferenceTaskState>,
    val replaceSlots: Set<ForegroundWorkSlot>,
)

internal data class PendingBatchTerminal(
    val snapshot: WorkTerminalSnapshot,
    val startedAtMs: Long,
    val outcome: ForegroundWorkOutcome,
    val partialSuccess: Boolean,
    val searchResultLinks: List<String>? = null,
)

fun foregroundWorkOutcomeToBatchTerminal(outcome: ForegroundWorkOutcome): BatchForegroundTerminalOutcome =
    when (outcome) {
        ForegroundWorkOutcome.Completed -> BatchForegroundTerminalOutcome.Completed
        ForegroundWorkOutcome.Failed -> BatchForegroundTerminalOutcome.Failed
        ForegroundWorkOutcome.CancelledWithProgress -> BatchForegroundTerminalOutcome.CancelledWithProgress
        ForegroundWorkOutcome.FailedWithProgress -> BatchForegroundTerminalOutcome.FailedWithProgress
    }

fun resolveInboxTriageForegroundOutcome(
    success: Boolean,
    processedCount: Int,
    onDeviceRunOutcome: OnDeviceTriageRunOutcome?,
    error: Throwable?,
): ForegroundWorkOutcome {
    if (processedCount <= 0) return ForegroundWorkOutcome.Failed
    if (success) {
        return if (onDeviceRunOutcome is OnDeviceTriageRunOutcome.Partial) {
            ForegroundWorkOutcome.FailedWithProgress
        } else {
            ForegroundWorkOutcome.Completed
        }
    }
    return when (error) {
        is CancellationException -> ForegroundWorkOutcome.CancelledWithProgress
        else -> if (CloudCredentialFailurePolicy.isCredentialFailure(error)) {
            ForegroundWorkOutcome.Failed
        } else {
            ForegroundWorkOutcome.FailedWithProgress
        }
    }
}

fun shouldDeferCoordinatorCompletionForBatch(taskType: String): Boolean =
    defaultForegroundHistoryMode(taskType) == ForegroundHistoryMode.BatchCard

fun shouldSubmitBatchForegroundStats(
    processedItemCount: Int,
    isDuplicateRun: Boolean,
    error: Throwable? = null,
): Boolean {
    if (isDuplicateRun) return false
    if (CloudCredentialFailurePolicy.isCredentialFailure(error)) return true
    return BatchForegroundInferenceHistory.shouldWriteHistory(processedItemCount)
}

/**
 * AI 分流 batch 历史提交：在 [InferenceTaskCoordinator.finishForegroundWork] 出队后**立即**写库，
 * 不得拖到 DataStore 持久化（saveHomeDisplaySnapshot 等）之后，否则列表运行组已空、历史数秒后才出现。
 *
 * @return 是否已写入历史
 */
suspend fun commitInboxTriageBatchForegroundStats(
    coordinator: InferenceTaskCoordinator,
    taskId: String,
    triageSucceeded: Boolean,
    processedCount: Int,
    isDuplicateRun: Boolean,
    onDeviceRunOutcome: OnDeviceTriageRunOutcome?,
    error: Throwable?,
    feedCount: Int,
    readLaterCount: Int,
    triageOnDevice: Boolean,
    wallStartedAt: Long,
): Boolean {
    // 云端队列暂存的失败原因每次收尾都取走，不论走哪条路径；重复运行不动正主的暂存。
    val stashedFailureReason = if (isDuplicateRun) null else coordinator.failureReasons.take(taskId)
    if (error is CancellationException) {
        if (shouldSubmitBatchForegroundStats(processedCount, isDuplicateRun)) {
            val outcome = ForegroundWorkOutcome.CancelledWithProgress
            val articleTitle = buildInboxTriageArticleTitle(
                feedCount = feedCount,
                pendingReadLaterCount = readLaterCount,
                onDevice = triageOnDevice,
            )
            coordinator.submitBatchForegroundStats(
                taskId = taskId,
                stats = BatchWorkStats(
                    durationMs = (android.os.SystemClock.elapsedRealtime() - wallStartedAt).coerceAtLeast(1L),
                    processedItemCount = processedCount,
                    articleTitle = articleTitle,
                    usedCloud = !triageOnDevice,
                ),
                outcome = outcome,
            )
        } else {
            coordinator.ensureWorkTerminalSnapshot(taskId)
            coordinator.finishForegroundWork(
                taskId = taskId,
                outcome = ForegroundWorkOutcome.CancelledWithProgress,
            )
        }
        return true
    }
    if (!shouldSubmitBatchForegroundStats(processedCount, isDuplicateRun, error)) return false
    val outcome = resolveInboxTriageForegroundOutcome(
        success = triageSucceeded,
        processedCount = processedCount,
        onDeviceRunOutcome = onDeviceRunOutcome,
        error = error,
    )
    val articleTitle = buildInboxTriageArticleTitle(
        feedCount = feedCount,
        pendingReadLaterCount = readLaterCount,
        onDevice = triageOnDevice,
    )
    coordinator.submitBatchForegroundStats(
        taskId = taskId,
        stats = BatchWorkStats(
            durationMs = (android.os.SystemClock.elapsedRealtime() - wallStartedAt).coerceAtLeast(1L),
            processedItemCount = processedCount,
            articleTitle = articleTitle,
            usedCloud = !triageOnDevice,
            failureReason = CloudCredentialFailurePolicy.userFacingOrNull(error)
                ?: stashedFailureReason
                ?: error?.message?.takeIf { it.isNotBlank() }?.take(160),
        ),
        outcome = outcome,
    )
    return true
}

/** 依赖链入队：永不驱逐 [activeTaskIds] 中的前台任务。 */
fun shouldEvictForDependencyChainReplace(
    task: InferenceTaskState,
    chainIds: Set<String>,
    replaceSlots: Set<ForegroundWorkSlot>,
    activeTaskIds: Set<String>,
): Boolean {
    if (!task.isBackgroundBatch && task.taskId in activeTaskIds) return false
    if (task.taskId in chainIds) return true
    val slot = foregroundWorkSlotForTaskType(task.taskType) ?: return false
    if (slot !in replaceSlots) return false
    return true
}

/** batch worker 代际：代际不一致时不得继续 dequeue。 */
fun isBatchGenerationStale(workerGeneration: Long, currentGeneration: Long): Boolean =
    workerGeneration != currentGeneration
