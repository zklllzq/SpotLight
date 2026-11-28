package com.xmankevin.lightspot.data.llm.orchestration

enum class InsightCardLivenessAction { None, KickWorker, Dismiss }

/**
 * 速览卡活性不变量（纯函数）：协调器里有速览卡、且没有仍在队列里的前序（分流 / 画像）挡着时，
 * 必须要么有 worker 在跑，要么移除卡。「排队中」却无人执行的卡不允许存在：
 * 用户已停止或能力已关时 worker 不会再起，这时的卡同样移除。
 *
 * 由 [AiInsightBatchScheduler] 在调度、续跑、worker 退出的每个出口，以及孤儿卡守护里调用。
 */
object AiInsightCardLivenessPolicy {
    /** worker 连续未进入工作就退出时最多再拉起的次数；超过即移除卡，避免反复空转。 */
    const val MAX_IDLE_WORKER_KICKS = 2

    fun resolve(
        userStopped: Boolean,
        capabilityDisabled: Boolean,
        workerActive: Boolean,
        hasInsightCard: Boolean,
        waitingOnLivePredecessor: Boolean,
        handoffInFlightForOtherTrigger: Boolean,
        hasPending: Boolean,
        idleWorkerKicks: Int,
        canDecideNoWork: Boolean,
    ): InsightCardLivenessAction = when {
        workerActive || !hasInsightCard -> InsightCardLivenessAction.None
        userStopped || capabilityDisabled -> InsightCardLivenessAction.Dismiss
        waitingOnLivePredecessor || handoffInFlightForOtherTrigger -> InsightCardLivenessAction.None
        hasPending && idleWorkerKicks < MAX_IDLE_WORKER_KICKS -> InsightCardLivenessAction.KickWorker
        hasPending || canDecideNoWork -> InsightCardLivenessAction.Dismiss
        else -> InsightCardLivenessAction.None
    }
}
