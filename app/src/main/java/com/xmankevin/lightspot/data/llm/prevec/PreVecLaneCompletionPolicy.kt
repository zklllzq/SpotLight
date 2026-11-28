package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus

/** 连续 null 批且无进度时标 Failed 的默认文案（Release 亦写 Log.w，不再静默 reset）。 */
internal const val PREVEC_NULL_BATCH_EXIT_REASON =
    "连续多轮未能写入向量（Embedding 忙或暂无可处理条目），已停止；请确认向量化后端设置或稍后重试"

/** pendingCount 归零时是否可视为车道完成（防止 totalCount>0 但 0 进度被误判为「全部完成」）。 */
internal fun shouldTreatStandardLanePendingZeroAsComplete(
    totalCount: Int,
    executedCount: Int,
    batchProcessedThisRun: Int,
): Boolean {
    if (totalCount <= 0) return true
    if (executedCount >= totalCount) return true
    if (batchProcessedThisRun > 0) return true
    return false
}

/** 连续 null 批退出时：无本 run 进度且 executed 仍为 0 → 标 Failed，勿 reset 成 NotStarted（任务卡片消失）。 */
internal fun shouldMarkFailedOnNullBatchExit(
    batchProcessedThisRun: Int,
    executedCount: Int,
    deferPaused: Boolean = false,
): Boolean = !deferPaused && batchProcessedThisRun == 0 && executedCount == 0

/**
 * 批次返回后若展示进度已达到总量，应立即结束车道。
 *
 * 不能等下一轮重新计算 pendingCount，因为下一轮开始前可能先遇到前台任务、
 * gate 或 native busy 让路，从而让 UI 长时间停在 Running 的 N/N。
 */
internal fun shouldCompletePreVectorizationLaneAfterBatch(
    status: BackgroundPreVectorizationStatus,
    totalCount: Int,
    executedCount: Int,
    batchProcessedThisRun: Int,
): Boolean {
    if (status != BackgroundPreVectorizationStatus.Running) return false
    if (totalCount <= 0) return false
    if (batchProcessedThisRun <= 0) return false
    return executedCount >= totalCount
}
