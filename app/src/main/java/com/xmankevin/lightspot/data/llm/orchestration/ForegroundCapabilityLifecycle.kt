package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelChoice

import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
private val runtime: ForegroundCapabilityRuntime?
    get() = ForegroundCapabilityGraph.runtime

/**
 * AI 能力「不运行」↔ 重新启用 的前台任务统一生命周期。
 *
 * - **禁用**：batch 三卡经 [ForegroundWorkResumeRegistry.stopForCapabilityDisabled] 写部分历史并终态；
 *   禁止协调器裸 [InferenceTaskCoordinator.taskCancelled] 清 batch snapshot。
 * - **PerItem**：经 [InferenceTaskCoordinator.evictPerItemTasksForDisabledCapability] 入队前/队列驱逐。
 * - **重新启用**：清 capability stub、恢复 runPending、kick 对应 Provider。
 *
 * 入口：[com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore.setModelChoiceForCapability]。
 */
object ForegroundCapabilityLifecycle {
    private const val TAG = "ForegroundCapabilityLifecycle"

    suspend fun onModelChoiceApplied(
        capability: AiCapability,
        previousChoice: String,
        newChoice: String,
    ) {
        val wasDisabled = previousChoice == ModelChoice.DISABLED
        val nowDisabled = newChoice == ModelChoice.DISABLED
        when {
            nowDisabled && !wasDisabled -> onCapabilityDisabled(capability)
            wasDisabled && !nowDisabled -> onCapabilityReEnabled(capability)
        }
    }

    suspend fun onCapabilityDisabled(capability: AiCapability) {
        Log.i(TAG, "onCapabilityDisabled: capability=${capability.key}")
        if (foregroundWorkSlotForCapability(capability) != null) {
            ForegroundWorkResumeRegistry.stopForCapabilityDisabled(capability)
        }
        val rt = runtime
        if (rt != null && rt.isInferenceTaskCoordinatorInitialized()) {
            rt.inferenceTaskCoordinator.evictPerItemTasksForDisabledCapability(capability)
        }
        if (capability == AiCapability.HOME_INBOX_TRIAGE) {
            runCatching { rt?.inboxTriageDataStore?.setHomeListMode(HomeFeedListMode.ORDINARY) }
                .onFailure { Log.w(TAG, "onCapabilityDisabled: revert list mode failed", it) }
        }
    }

    suspend fun onCapabilityReEnabled(capability: AiCapability) {
        Log.i(TAG, "onCapabilityReEnabled: capability=${capability.key}")
        if (capability == AiCapability.ARTICLE_QUICK_READ) {
            runCatching {
                val rt = runtime ?: return@runCatching
                val purged = rt.articleInsightRepository.purgeCapabilityDisabledStubs()
                Log.i(TAG, "onCapabilityReEnabled: purged insight stubs=$purged")
            }.onFailure { error ->
                Log.w(TAG, "onCapabilityReEnabled: purge stubs failed", error)
            }
        }
        ForegroundWorkResumeRegistry.resumeAfterCapabilityReEnabled(capability)
    }
}

/** 首页 batch 三卡能力 ↔ [ForegroundWorkSlot]；其余能力无 slot，仅 PerItem 驱逐。 */
fun foregroundWorkSlotForCapability(capability: AiCapability): ForegroundWorkSlot? = when (capability) {
    AiCapability.ARTICLE_QUICK_READ -> ForegroundWorkSlot.HomeAiInsight
    AiCapability.HOME_INBOX_TRIAGE -> ForegroundWorkSlot.HomeInboxTriage
    AiCapability.AI_USER_PROFILE -> ForegroundWorkSlot.HomeAiProfile
    else -> null
}

/**
 * 能力禁用时分流 batch：保留 terminal snapshot，取消原生推理，由 HomeViewModel finally 提交部分历史。
 * 禁止裸 [InferenceTaskCoordinator.taskCancelled] 清运行中分流卡。
 */
internal suspend fun stopInboxTriageBatchForCapabilityDisabled() {
    val rt = runtime ?: return
    if (!rt.isInferenceTaskCoordinatorInitialized()) return
    val coordinator = rt.inferenceTaskCoordinator
    val targets = coordinator.queueState.value.let { q ->
        (q.runningTasks + q.queuedTasks).filter {
            it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE
        }
    }
    if (targets.isEmpty()) {
        ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeInboxTriage)
        return
    }
    val activeIds = coordinator.snapshotActiveTaskIds()
    for (task in targets) {
        coordinator.ensureWorkTerminalSnapshot(task.taskId)
        val isRunning = task.taskId in activeIds ||
            task.status == InferenceTaskState.TaskStatus.Running
        if (isRunning) {
            coordinator.markForegroundTaskCancelling(task.taskId)
            if (rt.isLlmTaskRouterInitialized() && task.backend.contains("云端")) {
                rt.llmTaskRouter.cancelCloudTask(task.taskId)
            }
            if (rt.isOnDeviceTaskQueueInitialized()) {
                rt.onDeviceTaskQueue.cancelTask(task.taskId)
            }
        } else {
            coordinator.taskCancelled(task.taskId)
        }
    }
    ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeInboxTriage)
    runCatching { rt.inboxTriageDataStore.setRunPending(false) }
        .onFailure { Log.w("ForegroundCapabilityLifecycle", "stopInboxTriage: setRunPending failed", it) }
}

/**
 * 用户点停止：先清 runPending，再取消云端 Job / 端侧队列。
 * 队列 finally 的 cloud-queue-task-end 若抢在清 pending 之前，会把分流立刻再拉起来。
 * 禁止裸 [InferenceTaskCoordinator.taskCancelled]；终态由 HomeViewModel finally 提交。
 */
internal suspend fun cancelInboxTriageForegroundWork(taskId: String) {
    Log.w("LightSpot/TriageParseDiag", "cancelInboxTriage: taskId=$taskId")
    InboxTriageResumeGate.markUserStop()
    ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeInboxTriage)
    val rt = runtime
    runCatching { rt?.inboxTriageDataStore?.setRunPending(false) }
        .onFailure { Log.w("ForegroundCapabilityLifecycle", "cancelInboxTriage: setRunPending failed", it) }
    if (rt == null || !rt.isInferenceTaskCoordinatorInitialized()) return
    val coordinator = rt.inferenceTaskCoordinator
    coordinator.ensureWorkTerminalSnapshot(taskId)
    coordinator.markForegroundTaskCancelling(taskId)
    if (rt.isLlmTaskRouterInitialized()) {
        rt.llmTaskRouter.cancelCloudTask(taskId)
    }
    if (rt.isOnDeviceTaskQueueInitialized()) {
        rt.onDeviceTaskQueue.cancelTask(taskId)
    }
}
