package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_ARTICLE
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_DAILY
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_FAVORITE
import com.xmankevin.lightspot.data.llm.REDUCE_MAX_NEW_TOKENS_WEEKLY
import com.xmankevin.lightspot.data.llm.SummaryGuardKind

/**
 * Map-Reduce 多篇摘要各阶段的 maxNewTokens 预算：按摘要种类给 min / cap / 输入比例，
 * 由输入 token 估算动态收敛，避免固定 1024 顶满 native 上限时模型持续输出重复标点。
 */

/** 与 Router 引擎估算独立的摘要侧粗估：CJK 按 1.5 字/token、其它按 4 字/token。 */
internal fun estimateMultiSummaryTokenCount(text: String): Int {
    val cjk = text.count { it.code in 0x4E00..0x9FFF || it.code in 0x3000..0x303F }
    val other = text.length - cjk
    return ((cjk / 1.5) + (other / 4.0)).toInt().coerceAtLeast(1)
}

internal data class SummaryTokenPolicy(
    val mapMin: Int,
    val mapCap: Int,
    val mapRatio: Double,
    val reduceMin: Int,
    val reduceCap: Int,
    val reduceRatio: Double,
)

internal fun summaryTokenPolicy(kind: SummaryGuardKind): SummaryTokenPolicy = when (kind) {
    SummaryGuardKind.DAILY -> SummaryTokenPolicy(96, 256, 0.28, 220, REDUCE_MAX_NEW_TOKENS_DAILY, 0.44)
    SummaryGuardKind.WEEKLY -> SummaryTokenPolicy(112, 288, 0.30, 260, REDUCE_MAX_NEW_TOKENS_WEEKLY, 0.48)
    SummaryGuardKind.FAVORITE -> SummaryTokenPolicy(88, 224, 0.26, 176, REDUCE_MAX_NEW_TOKENS_FAVORITE, 0.40)
    SummaryGuardKind.ARTICLE -> SummaryTokenPolicy(72, 176, 0.22, 120, REDUCE_MAX_NEW_TOKENS_ARTICLE, 0.34)
}

internal fun dynamicMapMaxNewTokens(chunk: String, kind: SummaryGuardKind): Int {
    val policy = summaryTokenPolicy(kind)
    val est = estimateMultiSummaryTokenCount(chunk).coerceAtLeast(1)
    return (est * policy.mapRatio).toInt().coerceIn(policy.mapMin, policy.mapCap)
}

internal fun dynamicReduceMaxNewTokens(merged: String, kind: SummaryGuardKind): Int {
    val policy = summaryTokenPolicy(kind)
    val est = estimateMultiSummaryTokenCount(merged).coerceAtLeast(1)
    return (est * policy.reduceRatio).toInt().coerceIn(policy.reduceMin, policy.reduceCap)
}
