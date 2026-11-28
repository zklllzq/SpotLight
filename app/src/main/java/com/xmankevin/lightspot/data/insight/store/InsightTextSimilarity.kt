package com.xmankevin.lightspot.data.insight.store

import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS
/** 用于速览结论去重、与标题区分等。 */
fun normalizeInsightTextForDedup(text: String): String =
    text.lowercase().replace(Regex("[\\s，,。！？!?:：；;、“”\"'‘’（）()【】\\-]"), "")

private fun charGramSet(text: String): Set<String> {
    val normalized = normalizeInsightTextForDedup(text)
    if (normalized.length < 2) return setOf(normalized)
    return buildSet {
        for (i in 0 until normalized.length - 1) {
            add(normalized.substring(i, i + 2))
        }
    }
}

/** 两段中文是否近重复（与列表去重逻辑一致）。 */
fun isNearDuplicateInsightText(a: String, b: String): Boolean {
    val na = normalizeInsightTextForDedup(a)
    val nb = normalizeInsightTextForDedup(b)
    if (na.isBlank() || nb.isBlank()) return false
    if (na == nb) return true
    if ((na.contains(nb) || nb.contains(na)) && minOf(na.length, nb.length) >= 8) return true
    val ga = charGramSet(na)
    val gb = charGramSet(nb)
    val union = ga.union(gb).size
    if (union == 0) return false
    val jaccard = ga.intersect(gb).size.toFloat() / union.toFloat()
    return jaccard >= 0.72f
}

/**
 * 若速览结论与标题近重复，则依次尝试用要点、正文首句替代，保证速览有信息增量。
 */
fun refineQuickConclusionIfTooSimilarToTitle(
    quick: String,
    title: String,
    keyPoints: List<String>,
    bodySnippet: String
): String {
    val q = quick.trim()
    val t = title.trim()
    if (t.isBlank() || !isNearDuplicateInsightText(q, t)) return q
    for (kp in keyPoints.map { it.trim() }.filter { it.isNotBlank() }) {
        if (!isNearDuplicateInsightText(kp, t)) return kp.take(ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS).trim()
    }
    val sentences = bodySnippet.split(Regex("[。！？.!?\n]")).map { it.trim() }.filter { it.length >= 10 }
    for (s in sentences) {
        if (!isNearDuplicateInsightText(s, t)) return s.take(ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS).trim()
    }
    return "正文展开标题未涵盖的论据与背景，建议结合要点阅读。"
}
