package com.xmankevin.lightspot.data.llm.aiprofile

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.remote.DeepSeekModel

/**
 * 画像任务在推理任务列表里的「前台卡片」入口：分流链占位状态构建、前台入队、占位出队。
 * 只读 [AiProfileRuntime] 与协调器队列快照，不持有调度状态；调度 / 防抖 / 失败计数留在 [AiProfileScheduler]。
 */

/**
 * 构建分流链中的 AI 画像任务状态（**不入队**）。已有同类型任务在 running / queued 时复用其 taskId 与流水线标签，
 * 否则生成新 `ai_profile_<now>`。调用方以返回值的 `taskId` 作为活动前台任务 id。
 */
internal suspend fun buildAiProfileTriageForegroundTaskState(
    runtime: AiProfileRuntime,
    trigger: AiProfileRefreshTrigger,
): InferenceTaskState {
    val labels = runtime.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
        AiCapability.AI_USER_PROFILE,
    )
    val pipelineDescription = if (InferenceBackendLabels.isCloudLikeBackend(labels.first)) {
        DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger)
    } else {
        labels.third
    }
    val coordinator = runtime.inferenceTaskCoordinator
    val existing = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
        .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE }
    if (existing != null) {
        return existing.copy(
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            dependencyPhase = null,
            modelPipeline = existing.modelPipeline ?: labels.second,
            pipelineDescription = existing.pipelineDescription ?: pipelineDescription,
        )
    }
    val taskId = "ai_profile_${System.currentTimeMillis()}"
    return InferenceTaskState(
        taskId = taskId,
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
        status = InferenceTaskState.TaskStatus.Queued,
        phase = "排队中",
        backend = labels.first,
        queuePosition = 1,
        modelPipeline = labels.second,
        pipelineDescription = pipelineDescription,
    )
}

/** 只入队前台任务卡（不 awaitTurn）；重复入队被协调器拒绝时返回 false。 */
internal suspend fun enqueueAiProfileForegroundTaskOnly(
    runtime: AiProfileRuntime,
    taskId: String,
    trigger: AiProfileRefreshTrigger,
    forInboxTriagePreEnqueue: Boolean = false,
): Boolean {
    val labels = runtime.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(AiCapability.AI_USER_PROFILE)
    val coordinator = runtime.inferenceTaskCoordinator
    val snap = coordinator.queueState.value
    val isCloudLike = InferenceBackendLabels.isCloudLikeBackend(labels.first)
    val cloudLaneCount = (snap.runningTasks + snap.queuedTasks).count {
        InferenceBackendLabels.isCloudLikeBackend(it.backend) == isCloudLike && !it.isBackgroundBatch
    }
    // 分流前预入队：queuePosition 不得为 0，否则会进 running 占位后被后续 taskStarted 踢到排队组末尾。
    val queuePosition = if (forInboxTriagePreEnqueue) cloudLaneCount.coerceAtLeast(1) else cloudLaneCount
    val pipelineDescription = if (isCloudLike) {
        DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger)
    } else {
        labels.third
    }
    val hasHomeInboxChainPeer = snap.queuedTasks.any {
        it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE ||
            it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT
    }
    val enqueued = coordinator.taskEnqueued(
        taskId = taskId,
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
        backend = labels.first,
        queuePosition = queuePosition,
        insertAtFront = InferenceEnqueuePolicy.insertAtFront(
            homeInboxChainPeer = hasHomeInboxChainPeer,
            inboxTriagePreEnqueue = forInboxTriagePreEnqueue,
        ),
    )
    if (!enqueued) return false
    coordinator.updateModelPipeline(taskId, labels.second, pipelineDescription)
    return true
}

/** 分流链预入队占位未真正执行时出队，由协调器 [InferenceTaskCoordinator] 自动释放后继依赖。 */
internal suspend fun dismissAiProfileChainPlaceholderIfStillQueued(runtime: AiProfileRuntime, foregroundTaskId: String?) {
    val taskId = foregroundTaskId?.takeIf { it.isNotBlank() } ?: return
    val coordinator = runtime.inferenceTaskCoordinator
    val stillTracked = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
        .any { it.taskId == taskId }
    if (stillTracked) {
        coordinator.taskCancelled(taskId)
    }
}
