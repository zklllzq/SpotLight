package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.BatchWorkStats
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
/**
 * 批量前台推理任务（单卡承载多子项）在终止时的历史策略。
 * 业务层在调用 [InferenceTaskCoordinator.taskCancelled]/[taskFailed] 前写入一条整批历史。
 */
enum class BatchForegroundTerminalOutcome {
    /** 整批正常结束。 */
    Completed,

    /** 用户停止，但已有部分子项完成。 */
    CancelledWithProgress,

    /** 异常终止，但已有部分子项完成。 */
    FailedWithProgress,

    /** 硬失败（含未配置密钥、0 条子项）：列表展示「执行失败」/专用密钥文案。 */
    Failed,
}

object BatchForegroundInferenceHistory {

    /** 至少完成 1 个子项时才落历史（整批一条卡，与已完成条数无关）。 */
    fun shouldWriteHistory(processedItemCount: Int): Boolean = processedItemCount > 0

    /**
     * Batch 终态是否写历史：AI 速览 Completed 须至少 1 条真实推理成功，
     * 防止 triage 后 skip 对齐前的假完成（processed>0 但 success=0）。
     * [BatchForegroundTerminalOutcome.Failed]（含未配置密钥）即使 0 条也落历史。
     */
    fun shouldWriteBatchHistory(
        stats: BatchWorkStats,
        outcome: BatchForegroundTerminalOutcome,
        taskType: String?,
    ): Boolean {
        if (outcome == BatchForegroundTerminalOutcome.Failed) return true
        if (stats.processedItemCount <= 0) return false
        if (taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT &&
            outcome == BatchForegroundTerminalOutcome.Completed
        ) {
            return stats.executedSuccessCount > 0
        }
        return true
    }

    /** @return Pair(success, partialSuccess) 供 [InferenceTaskRecord] 展示标签。 */
    fun recordSuccessFlags(outcome: BatchForegroundTerminalOutcome): Pair<Boolean, Boolean> = when (outcome) {
        BatchForegroundTerminalOutcome.Completed -> true to false
        BatchForegroundTerminalOutcome.CancelledWithProgress -> true to true
        BatchForegroundTerminalOutcome.FailedWithProgress -> true to true
        BatchForegroundTerminalOutcome.Failed -> false to false
    }
}
