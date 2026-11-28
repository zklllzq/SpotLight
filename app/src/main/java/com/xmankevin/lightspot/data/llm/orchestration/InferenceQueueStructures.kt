package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskState

/**
 * 队列 / 预向量化车道的纯数据骨架与切片（无 Compose）。
 * data 层（Coordinator / PreVecScheduler / QueueBindingsRuntime）只依赖这里；
 * Composable 订阅在 `ui/business/inference/InferenceTaskListQueueBindings.kt`。
 */

/** 前台队列列表骨架：仅在任务入队/出队或顺序变化时更新，phase/progress 变更不触发整表重组。 */
data class InferenceForegroundQueueStructure(
    val runningTaskIds: List<String> = emptyList(),
    val queuedTaskIds: List<String> = emptyList(),
) {
    val activeTaskIds: Set<String> get() = (runningTaskIds + queuedTaskIds).toSet()
    val hasForegroundTasks: Boolean get() = runningTaskIds.isNotEmpty() || queuedTaskIds.isNotEmpty()
}

/** 后台预向量化列表骨架：仅在车道显隐变化时更新。 */
data class BackgroundPreVecListStructure(
    val visibleLanes: List<BackgroundPreVecLane> = emptyList(),
) {
    val hasVisibleLanes: Boolean get() = visibleLanes.isNotEmpty()
}

/**
 * 单车道进度切片：仅 [executedCount]/[totalSumMs]/[status] 等进度相关字段；
 * 与 [BackgroundPreVecLaneIdentityKey] 分轨订阅，避免屏外（列表骨架、详情仪表盘）随批次进度重组。
 */
data class BackgroundPreVecLaneProgressKey(
    val executedCount: Int,
    val totalCount: Int,
    val totalSumMs: Long,
    val status: BackgroundPreVectorizationStatus,
    val totalTokens: Int?,
    val avgTokensPerSec: Double?,
)

/** 单车道展示身份切片：任务名、后端、模型链路；进度批次更新时不变化。 */
data class BackgroundPreVecLaneIdentityKey(
    val taskName: String,
    val backend: String,
    val modelPipeline: String?,
    val pipelineDescription: String?,
)

fun BackgroundPreVectorizationTaskState.toProgressKey(): BackgroundPreVecLaneProgressKey =
    BackgroundPreVecLaneProgressKey(
        executedCount = executedCount,
        totalCount = totalCount,
        totalSumMs = totalSumMs,
        status = status,
        totalTokens = totalTokens,
        avgTokensPerSec = avgTokensPerSec,
    )

fun BackgroundPreVectorizationTaskState.toIdentityKey(): BackgroundPreVecLaneIdentityKey =
    BackgroundPreVecLaneIdentityKey(
        taskName = taskName,
        backend = backend,
        modelPipeline = modelPipeline,
        pipelineDescription = pipelineDescription,
    )

fun backgroundPreVecTaskFromKeys(
    identity: BackgroundPreVecLaneIdentityKey,
    progress: BackgroundPreVecLaneProgressKey,
): BackgroundPreVectorizationTaskState = BackgroundPreVectorizationTaskState(
    taskName = identity.taskName,
    backend = identity.backend,
    modelPipeline = identity.modelPipeline,
    pipelineDescription = identity.pipelineDescription,
    executedCount = progress.executedCount,
    totalCount = progress.totalCount,
    totalSumMs = progress.totalSumMs,
    totalTokens = progress.totalTokens,
    avgTokensPerSec = progress.avgTokensPerSec,
    status = progress.status,
)

enum class BackgroundPreVecLane(val key: String) {
    Standard("standard"),
    Enhancement("enhancement"),
    NotInterested("not_interested"),
    ;

    companion object {
        fun fromKey(key: String): BackgroundPreVecLane? =
            entries.firstOrNull { it.key == key }
    }
}

fun InferenceTaskQueueState.toForegroundStructure(): InferenceForegroundQueueStructure {
    val running = runningTasks.filter { !it.isBackgroundBatch }.map { it.taskId }.distinct()
    val runningSet = running.toSet()
    // 防御：queued 过滤掉已在 running 的 taskId，避免同一 taskId 同时出现在 running/queued 导致 LazyColumn key 重复。
    val queued = queuedTasks.filter { !it.isBackgroundBatch }
        .map { it.taskId }
        .filter { it !in runningSet }
        .distinct()
    return InferenceForegroundQueueStructure(runningTaskIds = running, queuedTaskIds = queued)
}

fun InferenceTaskQueueState.findForegroundTask(taskId: String): InferenceTaskState? =
    runningTasks.firstOrNull { it.taskId == taskId }
        ?: queuedTasks.firstOrNull { it.taskId == taskId }

fun InferenceTaskState.toPreviewRecord(): InferenceTaskRecord =
    InferenceTaskRecord(
        taskId = taskId,
        taskType = taskType,
        backend = backend,
        articleTitle = articleTitle,
        articleLink = articleLink,
        completedAt = System.currentTimeMillis(),
        durationMs = 0L,
        success = null,
        totalTokens = null,
        tokensPerSec = null,
        modelPipeline = modelPipeline,
        pipelineDescription = pipelineDescription,
    )

private fun BackgroundPreVectorizationTaskState.shouldShowInList(): Boolean =
    when (status) {
        BackgroundPreVectorizationStatus.Running,
        BackgroundPreVectorizationStatus.Paused,
        BackgroundPreVectorizationStatus.Failed -> true
        BackgroundPreVectorizationStatus.NotStarted,
        BackgroundPreVectorizationStatus.Completed,
        BackgroundPreVectorizationStatus.Unavailable -> false
    }

fun BackgroundPreVectorizationState.toListStructure(): BackgroundPreVecListStructure {
    val lanes = buildList {
        if (standard.shouldShowInList()) add(BackgroundPreVecLane.Standard)
        if (enhancement.shouldShowInList()) add(BackgroundPreVecLane.Enhancement)
        if (notInterestedVectors.shouldShowInList()) add(BackgroundPreVecLane.NotInterested)
    }
    return BackgroundPreVecListStructure(visibleLanes = lanes)
}

fun BackgroundPreVectorizationState.laneState(lane: BackgroundPreVecLane): BackgroundPreVectorizationTaskState =
    when (lane) {
        BackgroundPreVecLane.Standard -> standard
        BackgroundPreVecLane.Enhancement -> enhancement
        BackgroundPreVecLane.NotInterested -> notInterestedVectors
    }
