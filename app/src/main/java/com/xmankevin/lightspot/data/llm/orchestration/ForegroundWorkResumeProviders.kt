package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
private val rt get() = ForegroundWorkResumeGraph.require()

/** 首页三卡 + 画像 batch [ForegroundWorkResumeProvider] 实现。 */
internal fun registerHomeForegroundResumeProviders(
    contextBridge: HomeForegroundSchedulingContextBridge,
    aiInsightBatchScheduler: AiInsightBatchScheduler,
) {
    ForegroundWorkResumeRegistry.register(
        AiProfileForegroundResumeProvider(),
    )
    ForegroundWorkResumeRegistry.register(
        HomeInboxTriageForegroundResumeProvider(),
    )
    ForegroundWorkResumeRegistry.register(
        HomeAiInsightForegroundResumeProvider(
            scheduler = aiInsightBatchScheduler,
        ),
    )
}

private class AiProfileForegroundResumeProvider : ForegroundWorkResumeProvider {
    override val slot: ForegroundWorkSlot = ForegroundWorkSlot.HomeAiProfile

    override suspend fun hasPendingWork(): Boolean {
        if (!rt.isAiProfileSchedulerInitialized()) return false
        return rt.aiProfileScheduler.hasPendingWork()
    }

    override suspend fun resumePendingAfterBlockingWork(reason: String) {
        if (!rt.isAiProfileSchedulerInitialized()) return
        rt.aiProfileScheduler.resumePendingIfAny()
    }

    override suspend fun resumeAfterCapabilityReEnabled() {
        rt.resumeAiProfilePendingIfAny()
    }

    override suspend fun stopForCapabilityDisabled() {
        if (!rt.isInferenceTaskCoordinatorInitialized()) return
        val coordinator = rt.inferenceTaskCoordinator
        val tasks = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
            .filter { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE }
        tasks.forEach { coordinator.ensureWorkTerminalSnapshot(it.taskId) }
        if (rt.isAiProfileSchedulerInitialized()) {
            rt.aiProfileScheduler.cancelRunningFromCleanup()
        }
        val activeIds = coordinator.snapshotActiveTaskIds()
        tasks.filter { it.taskId !in activeIds }.forEach { coordinator.taskCancelled(it.taskId) }
    }

    override suspend fun cancelForegroundWork(taskId: String) {
        rt.requestCancelAiProfileFromCleanup()
    }
}

private class HomeInboxTriageForegroundResumeProvider : ForegroundWorkResumeProvider {
    override val slot: ForegroundWorkSlot = ForegroundWorkSlot.HomeInboxTriage

    override suspend fun hasPendingWork(): Boolean =
        ForegroundWorkRunPendingStore.isPending(ForegroundWorkSlot.HomeInboxTriage)

    override suspend fun resumePendingAfterBlockingWork(reason: String) {
        if (isInboxTriageTerminalBatchResumeReason(reason)) return
        if (!hasPendingWork()) return
        if (inboxTriageCapabilityDisabled()) return
        InboxTriageResumeGate.requestResume(reason)
    }

    override suspend fun resumeAfterDependencyReleased(
        predecessorSlot: ForegroundWorkSlot?,
        reason: String,
    ) {
        if (isInboxTriageTerminalBatchResumeReason(reason)) return
        if (predecessorSlot == ForegroundWorkSlot.HomeAiProfile && hasPendingWork()) {
            if (inboxTriageCapabilityDisabled()) return
            InboxTriageResumeGate.requestResume(reason)
        }
    }

    override suspend fun stopForCapabilityDisabled() {
        stopInboxTriageBatchForCapabilityDisabled()
    }

    override suspend fun cancelPendingWork() {
        ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeInboxTriage)
        runCatching { rt.inboxTriageDataStore.setRunPending(false) }
    }

    override suspend fun cancelForegroundWork(taskId: String) {
        cancelInboxTriageForegroundWork(taskId)
    }
}

private class HomeAiInsightForegroundResumeProvider(
    private val scheduler: AiInsightBatchScheduler,
) : ForegroundWorkResumeProvider {
    override val slot: ForegroundWorkSlot = ForegroundWorkSlot.HomeAiInsight

    override suspend fun hasPendingWork(): Boolean {
        if (ForegroundWorkRunPendingStore.isPending(ForegroundWorkSlot.HomeAiInsight)) return true
        return scheduler.hasQueuedCardWithoutActiveWorker()
    }

    override suspend fun resumePendingAfterBlockingWork(reason: String) {
        scheduler.resumeSchedule(AiInsightScheduleTrigger.fromResumeReason(reason), reason)
    }

    override suspend fun resumeAfterDependencyReleased(
        predecessorSlot: ForegroundWorkSlot?,
        reason: String,
    ) {
        val trigger = when (predecessorSlot) {
            ForegroundWorkSlot.HomeInboxTriage -> AiInsightScheduleTrigger.DependencyReleased
            else -> AiInsightScheduleTrigger.fromResumeReason(reason)
        }
        scheduler.resumeSchedule(trigger, reason)
    }

    override suspend fun cancelPendingWork() {
        scheduler.cancelFromCleanup()
        ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
    }

    override suspend fun cancelForegroundWork(taskId: String) {
        scheduler.cancelFromCleanup(cancelTaskId = taskId)
    }

    override suspend fun stopForCapabilityDisabled() {
        scheduler.stopForCapabilityDisabled()
    }

    override suspend fun resumeAfterCapabilityReEnabled() {
        scheduler.resumeAfterCapabilityReEnabled()
    }
}

private suspend fun inboxTriageCapabilityDisabled(): Boolean {
    if (!rt.isLlmTaskRouterInitialized()) return false
    return rt.llmTaskRouter.isCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)
}
