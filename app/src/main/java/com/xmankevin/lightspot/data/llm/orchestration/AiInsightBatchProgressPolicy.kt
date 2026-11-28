package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.model.FeedItem

/*
 * 首页批量 AI 速览的进度 / 依赖等待纯策略：phase 文案、进度单调合并、等分流时的租约让路、历史落库门限。
 * 无状态，供 [AiInsightBatchScheduler] 与协调器共用。
 */

/** AI 速览 batch 卡片在等分流时的 phase / dependencyPhase 文案。 */
const val AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE = "待 AI 分流任务生成后决定"

fun resolveAiInsightDependencyPhase(mustWaitForTriage: Boolean): String? =
    if (mustWaitForTriage) AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE else null

fun aiInsightBatchProgressPhase(executed: Int, total: Int): String {
    val t = total.coerceAtLeast(1)
    val e = executed.coerceIn(0, t)
    return "生成中 $e/$t"
}

/**
 * Worker 启动前剔除已进分流 skip 桶的 pending（triage 完成前 merge 的条目可能已失效）。
 * @return 被剔除条数
 */
internal fun dropInsightPendingExcludedBySkip(
    pending: MutableList<FeedItem>,
    skipLinks: Set<String>,
): Int {
    if (skipLinks.isEmpty()) return 0
    val before = pending.size
    pending.removeAll { it.link in skipLinks }
    return before - pending.size
}

/** 解析 batch 速览 phase 中的 executed/total；非进度文案返回 null。 */
fun parseAiInsightBatchProgressPhase(phase: String): Pair<Int, Int>? {
    val match = Regex("""生成中\s+(\d+)/(\d+)""").find(phase.trim()) ?: return null
    return match.groupValues[1].toInt() to match.groupValues[2].toInt()
}

/**
 * batch 进度单调合并：executed/total 均只增不减，防止 schedule 与 worker 争写导致 1/28→0/28。
 */
fun mergeMonotonicBatchProgress(
    previous: Pair<Int, Int>?,
    executed: Int,
    total: Int,
): Pair<Int, Int> {
    val t = total.coerceAtLeast(1)
    val e = executed.coerceIn(0, t)
    if (previous == null) return e to t
    // total 在 worker 启动后冻结：禁止 28→29 回跳（retry/merge 不得放大分母）
    val frozenTotal = previous.second
    return maxOf(previous.first, e.coerceIn(0, frozenTotal)) to frozenTotal
}

fun resolveAiInsightStartPhase(
    mustWaitForTriage: Boolean,
    executed: Int,
    total: Int,
): String = resolveAiInsightDependencyPhase(mustWaitForTriage)
    ?: aiInsightBatchProgressPhase(executed, total)

/**
 * worker 已持 cloud lane 租约、却在等分流时，必须先放租约，否则分流/其它云端任务会永远 awaitTurn。
 */
internal fun shouldYieldInsightCloudLeaseWhileAwaitingTriage(
    triageBlockingInQueue: Boolean,
    holdsCloudLease: Boolean,
): Boolean = triageBlockingInQueue && holdsCloudLease

fun shouldWriteAiInsightBatchHistory(
    batchStarted: Boolean,
    successLinkCount: Int,
    processedLinkCount: Int = successLinkCount,
    includeProcessedAttempts: Boolean = false,
): Boolean {
    if (!batchStarted) return false
    val count = if (includeProcessedAttempts) {
        processedLinkCount.coerceAtLeast(successLinkCount)
    } else {
        successLinkCount
    }
    return BatchForegroundInferenceHistory.shouldWriteHistory(count)
}
