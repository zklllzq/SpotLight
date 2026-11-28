package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.shouldPreservePreVectorizationFailureState

/*
 * 预向量化车道状态迁移策略：标准 / 增强车道进入 Running、增强车道延后 Paused、失败后用户重试。
 * 纯函数，只读写 [BackgroundPreVectorizationTaskState]；失败 / 披露态由
 * [shouldPreservePreVectorizationFailureState] 统一保护，不得在此覆写。
 */

/** 用户在任务列表对失败后台任务点击「重试」：保留 executedCount/totalCount，仅续跑未完成部分。 */
internal fun transitionFailedPreVectorTaskToUserRetry(
    current: BackgroundPreVectorizationTaskState,
): BackgroundPreVectorizationTaskState? {
    if (current.status != BackgroundPreVectorizationStatus.Failed) return null
    return current.copy(
        status = BackgroundPreVectorizationStatus.Running,
        failureReason = null,
    )
}

/**
 * 标准预向量化：即将处理 [unvectorizedCount] 条待向量化条目时，写入 [BackgroundPreVectorizationTaskState]。
 * [prevStatus] 为更新前快照的状态；[current] 为 StateFlow 更新闭包中的当前条（通常与快照同源，保留 taskName/backend 等）。
 */
internal fun transitionStandardPreVectorTaskToRunning(
    current: BackgroundPreVectorizationTaskState,
    prevStatus: BackgroundPreVectorizationStatus,
    unvectorizedCount: Int,
): BackgroundPreVectorizationTaskState {
    if (shouldPreservePreVectorizationFailureState(current)) return current
    return when {
        prevStatus == BackgroundPreVectorizationStatus.NotStarted ||
            prevStatus == BackgroundPreVectorizationStatus.Completed ||
            prevStatus == BackgroundPreVectorizationStatus.Unavailable ||
            prevStatus == BackgroundPreVectorizationStatus.Failed ->
            current.copy(
                totalCount = unvectorizedCount,
                executedCount = 0,
                totalSumMs = 0L,
                status = BackgroundPreVectorizationStatus.Running,
                failureReason = null,
            )
        else ->
            current.copy(
                totalCount = if (current.executedCount == 0) {
                    unvectorizedCount
                } else {
                    current.totalCount.coerceAtLeast(unvectorizedCount)
                },
                status = BackgroundPreVectorizationStatus.Running,
                failureReason = null,
            )
    }
}

/**
 * 增强预向量化：即将处理 [needEnhanceCount] 条待增强条目时，写入 [BackgroundPreVectorizationTaskState]。
 */
internal fun transitionEnhancementPreVectorTaskToRunning(
    current: BackgroundPreVectorizationTaskState,
    prevStatus: BackgroundPreVectorizationStatus,
    needEnhanceCount: Int,
): BackgroundPreVectorizationTaskState {
    if (shouldPreservePreVectorizationFailureState(current)) return current
    return when {
        prevStatus == BackgroundPreVectorizationStatus.NotStarted ||
            prevStatus == BackgroundPreVectorizationStatus.Completed ||
            prevStatus == BackgroundPreVectorizationStatus.Unavailable ||
            prevStatus == BackgroundPreVectorizationStatus.Failed ->
            current.copy(
                totalCount = needEnhanceCount,
                executedCount = 0,
                totalSumMs = 0L,
                status = BackgroundPreVectorizationStatus.Running,
                failureReason = null,
            )
        else ->
            current.copy(
                totalCount = if (current.executedCount == 0) {
                    needEnhanceCount
                } else {
                    current.totalCount.coerceAtLeast(needEnhanceCount)
                },
                status = BackgroundPreVectorizationStatus.Running,
                failureReason = null,
            )
    }
}

/**
 * 标准预向量化尚未跑完时登记增强待处理量，但 UI 保持「已暂停」（主循环串行，增强在标准之后）。
 */
internal fun transitionEnhancementPreVectorTaskToDeferredPaused(
    current: BackgroundPreVectorizationTaskState,
    prevStatus: BackgroundPreVectorizationStatus,
    needEnhanceCount: Int,
): BackgroundPreVectorizationTaskState {
    if (shouldPreservePreVectorizationFailureState(current)) return current
    return when {
        prevStatus == BackgroundPreVectorizationStatus.NotStarted ||
            prevStatus == BackgroundPreVectorizationStatus.Completed ||
            prevStatus == BackgroundPreVectorizationStatus.Unavailable ||
            prevStatus == BackgroundPreVectorizationStatus.Failed ->
            current.copy(
                totalCount = needEnhanceCount,
                executedCount = 0,
                totalSumMs = 0L,
                status = BackgroundPreVectorizationStatus.Paused,
                failureReason = null,
            )
        else ->
            current.copy(
                totalCount = needEnhanceCount.coerceAtLeast(current.totalCount),
                status = BackgroundPreVectorizationStatus.Paused,
                failureReason = null,
            )
    }
}

internal fun shouldPreserveDeferredEnhancementPreVectorTask(
    task: BackgroundPreVectorizationTaskState,
): Boolean =
    task.status == BackgroundPreVectorizationStatus.Paused &&
        task.totalCount > task.executedCount &&
        !shouldPreservePreVectorizationFailureState(task)
