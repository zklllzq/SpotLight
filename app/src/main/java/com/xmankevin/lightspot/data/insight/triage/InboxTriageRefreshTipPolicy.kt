package com.xmankevin.lightspot.data.insight.triage

/**
 * 分流列表提示。
 * 排队句只在前面确实还有任务时出现；一旦出现，前序任务逐个完成的交接空档必须保持，
 * 直到分流自己开始跑（改成刷新句）、分流卡离开队列（取消或移除），或本轮结束。
 */
object InboxTriageRefreshTipPolicy {
    const val WAITING_BEHIND_OTHER_TASK = "将在其他任务完成后刷新分流"
    const val RUNNING = "正在刷新分流"
    const val SUCCEEDED = "分流刷新成功"
    const val FAILED = "分流失败"
    const val CANCELLED = "分流已取消"

    fun listTip(triageRunning: Boolean, anotherTaskAhead: Boolean): String? = when {
        triageRunning -> RUNNING
        anotherTaskAhead -> WAITING_BEHIND_OTHER_TASK
        else -> null
    }

    /**
     * 排队提示是否继续锁存。
     * [snapshotAhead] 是这一帧队列里同执行线是否还有前序；交接时空档它会短暂为 false。
     * 已经在显示排队句、且分流卡还在队列里时，空档不得把提示打掉。
     * 分流已经在跑、或分流卡已经不在队列（取消 / 结束 / 移除）时必须放开。
     */
    fun stabilizeWaitingBehindOtherTasks(
        wasWaiting: Boolean,
        triageExecuting: Boolean,
        snapshotAhead: Boolean,
        triageCardPresent: Boolean,
    ): Boolean = when {
        triageExecuting -> false
        snapshotAhead -> true
        else -> wasWaiting && triageCardPresent
    }
}
