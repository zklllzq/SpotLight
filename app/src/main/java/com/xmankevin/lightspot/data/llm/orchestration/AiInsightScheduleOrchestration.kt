package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * AI 速览 batch **调度编排**（与 [AiInsightBatchScheduler] worker 执行分离）：
 *
 * - **唯一 merge 权威**：本文件纯函数 + Scheduler 内串行 [AiInsightBatchScheduler.scheduleExecutionMutex]
 * - **决策权威**：[HomeForegroundPipeline.evaluateInsightSchedule] + [AiInsightScheduleTrigger]
 * - **续跑权威**：[ForegroundWorkResumeProvider] → [AiInsightBatchScheduler.resumeSchedule]（禁止 kick + resume 双入口）
 *
 * Worker 只消费 pending；禁止在 worker / 多协程内 clear pending。
 */
enum class AiInsightScheduleTrigger(val priority: Int) {
    /** Feed 刷新 / 常规 scheduleForFeedItems */
    FeedUpdate(priority = 0),

    /** 阻塞解除（云任务结束、DeferredBackgroundWorkResume 等） */
    BlockingWorkCleared(priority = 1),

    /**
     * [ArticleContentAutoCache] 新落盘全文正文后驱动速览重排。
     * 不绕过分流队列门控（与 FeedUpdate 同语义），仅传入「刚缓存到全文」的子集，
     * 避免对全量 feed 重新过 [ArticleInsightRepository.listPendingInsightGenerationItems] 字数阈值。
     */
    ArticleBodyCached(priority = 1),

    /** 协调器 [releaseDependentsOfRemovedPredecessor] 解除后继依赖 */
    DependencyReleased(priority = 2),

    /** Worker 非终态退出、pending 丢失恢复 */
    WorkerRecovery(priority = 3),

    /**
     * 分流 batch 落桶 + skip 同步 + taskCompleted 后的**正式 handoff**。
     * 唯一允许在「协调器已无分流卡」时仍强制 merge + 启 worker 的触发器。
     */
    TriageHandoff(priority = 4),
    ;

    fun mergeWith(other: AiInsightScheduleTrigger): AiInsightScheduleTrigger =
        if (other.priority > priority) other else this

    /** 是否绕过「分流仍在前台队列」阻塞（仅 handoff 为 true）。 */
    val bypassesTriageQueueGate: Boolean
        get() = this == TriageHandoff

    companion object {
        fun fromResumeReason(reason: String): AiInsightScheduleTrigger = when {
            reason.startsWith("dependency-released-from-") -> DependencyReleased
            reason.contains("article-body-cached", ignoreCase = true) -> ArticleBodyCached
            reason.contains("inbox-triage", ignoreCase = true) ||
                reason.contains("triage-handoff", ignoreCase = true) -> TriageHandoff
            reason.contains("worker", ignoreCase = true) ||
                reason.contains("pending-lost", ignoreCase = true) -> WorkerRecovery
            else -> BlockingWorkCleared
        }
    }
}

/**
 * 分流 batch 终态 / 队列槽位释放不得再 bump 新一轮分流。
 * 已入队的分流卡由云端/端侧队列自己续跑；[HomeViewModel] 再 bump 会在取消后立刻开新一轮。
 */
fun isInboxTriageTerminalBatchResumeReason(reason: String): Boolean =
    reason == "batch-foreground-stats" ||
        reason == "finish-foreground-work-batch" ||
        reason == "cloud-queue-task-end" ||
        reason == "on-device-queue-task-end" ||
        reason == "ai-summary-task-end"

data class InsightPendingMergeResult(
    val merged: List<FeedItem>,
    /** eligible 为空但保留了原有 pending（避免并发 merge 误清队列） */
    val preservedExisting: Boolean,
    val queueEmpty: Boolean,
)

/**
 * 合并 pending 队列（纯函数，可单测）。
 *
 * **Skip 语义**：分流「可跳过」桶 link 一律不得进入速览队列（[existingPending] 与 [newPending] 均过滤）。
 *
 * **24h 窗口重过滤**（R9）：[withinTimeWindow] 非 null 时，对 `eligible`（含 existingActionable + newActionable）
 * 在排序前过 24h 时间窗口，剔除 carried-over pending 中已超 24h 的项（分流中断恢复场景）。
 * 默认 null → 不影响现有调用与单测（向后兼容）。拼接顺序（existingActionable + newActionable）保留，仅过滤不重排。
 *
 * @param preserveWhenEligibleEmpty 为 true 且原有 pending 非空时，eligible 为空则**不**破坏性清空。
 */
fun mergeInsightPendingQueue(
    existingPending: List<FeedItem>,
    newPending: List<FeedItem>,
    skipLinks: Set<String>,
    processedLinks: Set<String>,
    preserveWhenEligibleEmpty: Boolean,
    withinTimeWindow: ((FeedItem) -> Boolean)? = null,
): InsightPendingMergeResult {
    val existingActionable = existingPending.filter {
        it.link !in skipLinks && it.link !in processedLinks
    }
    val newActionable = newPending.filter {
        it.link !in skipLinks && it.link !in processedLinks
    }
    val eligibleRaw = (existingActionable + newActionable).distinctBy { it.link }
    val eligible = if (withinTimeWindow != null) {
        eligibleRaw.filter(withinTimeWindow)
    } else {
        eligibleRaw
    }
    if (eligible.isEmpty()) {
        if (existingPending.isNotEmpty() && preserveWhenEligibleEmpty && newActionable.isEmpty()) {
            val existingWithinWindow = if (withinTimeWindow != null) {
                existingActionable.filter(withinTimeWindow)
            } else {
                existingActionable
            }
            if (existingWithinWindow.isNotEmpty()) {
                val preserved = ArticleInsightRepository.sortFeedItemsByNewestFirst(existingWithinWindow)
                return InsightPendingMergeResult(
                    merged = preserved,
                    preservedExisting = true,
                    queueEmpty = false,
                )
            }
        }
        return InsightPendingMergeResult(
            merged = emptyList(),
            preservedExisting = false,
            queueEmpty = true,
        )
    }
    val sorted = ArticleInsightRepository.sortFeedItemsByNewestFirst(eligible)
    return InsightPendingMergeResult(
        merged = sorted,
        preservedExisting = false,
        queueEmpty = sorted.isEmpty(),
    )
}
