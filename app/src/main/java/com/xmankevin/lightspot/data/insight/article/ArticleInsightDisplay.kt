package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.isNearDuplicateInsightText
import com.xmankevin.lightspot.data.insight.favorite.reusableOneLineSummaryForFavorite
data class MergedArticleInsightDisplay(
    val title: String,
    /** 导读正文：仅 narrative/结论与要点，不含阅读时长与相关性段落；每项一条分点。 */
    val bodyLines: List<String>,
    /** 阅读时长、适读方式等，用于标签行展示。 */
    val metaTags: List<String>,
    /** 相关性 + 相对增量，每项一句分点；无则 null。 */
    val relevanceLines: List<String>?,
)

private fun stripInsightTerminalPunctuation(text: String): String =
    text.trim().trimEnd('。', '！', '？', '；', ';', '…', '⋯')

private fun ensureInsightTerminalPunctuation(text: String): String {
    val t = text.trim()
    if (t.isBlank()) return ""
    return when {
        t.endsWith("。") || t.endsWith("！") || t.endsWith("？") || t.endsWith("…") || t.endsWith("⋯") -> t
        else -> "$t。"
    }
}

/** 将主段落按中文分号拆成多条分点；单段则一条。 */
private fun splitPrimaryIntoBodyClauses(primary: String): List<String> {
    val t = primary.trim()
    if (t.isBlank()) return emptyList()
    val parts = t.split('；', ';').map { it.trim() }.filter { it.isNotBlank() }
    return if (parts.size >= 2) {
        parts.map { stripInsightTerminalPunctuation(it) }
    } else {
        listOf(stripInsightTerminalPunctuation(t))
    }
}

fun buildArticleInsightMetaTags(articleInsight: ArticleInsight): List<String> {
    val tags = mutableListOf<String>()
    val m = articleInsight.estimatedReadMinutes
    if (m > 0) tags += "约${m}分钟"
    val suitable = articleInsight.suitableFor.trim()
    if (suitable.isNotBlank()) tags += suitable
    return tags.distinct().take(8)
}

fun buildArticleInsightRelevanceLines(
    articleInsight: ArticleInsight,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    currentTitle: String = "",
    currentDescription: String = "",
): List<String>? {
    val relevance = articleInsight.relevanceReason.trim().takeIf {
        shouldDisplayArticleInsightRelevanceReason(it, relevanceAnchorTagToTopic, relevanceAnchorCustomTopics)
    }.orEmpty()
    val change = articleInsight.changeSummary.trim().takeIf { !shouldSuppressChangeSummaryLine(it) }.orEmpty()
    val changeFiltered = change.takeIf {
        !shouldSuppressChangeSummaryCrossBrand(currentTitle, currentDescription, it)
    }.orEmpty()
    val parts = mutableListOf<String>()
    if (relevance.isNotBlank()) parts += ensureInsightTerminalPunctuation(relevance)
    if (changeFiltered.isNotBlank() && !isNearDuplicateInsightText(relevance, changeFiltered)) {
        parts += ensureInsightTerminalPunctuation(changeFiltered)
    }
    if (parts.isEmpty()) return null
    return parts
}

/**
 * 文章页 AI 收藏卡正文：复用速览时仅与 [buildArticleInsightBodyLines] 同源（narrative/要点分点）；
 * 不复用 relevanceReason（与关注/阅读史关系）、changeSummary（相关变化）及 prompt 侧近期阅读上下文。
 * 否则回退为存储的一句话单行。
 */
fun resolveFavoriteInsightCardLines(
    autoSummaryEntry: FavoriteAutoSummaryEntry?,
    articleInsight: ArticleInsight?,
): Pair<List<String>?, List<String>?> {
    val summary = autoSummaryEntry?.oneLineSummary?.takeIf { it.isNotBlank() } ?: return null to null
    if (articleInsight != null && autoSummaryEntry.isSummaryReusedFromArticleInsight(articleInsight)) {
        return buildArticleInsightBodyLines(articleInsight) to null
    }
    return listOf(summary) to null
}

/** 文章页主段落：仅 narrative/结论与要点；阅读成本与相关性在标签行与 [buildArticleInsightRelevanceLines]。 */
fun buildArticleInsightBodyLines(articleInsight: ArticleInsight): List<String> {
    val narrativePrimary = articleInsight.narrativeBody?.trim()
        ?.takeIf { it.isNotBlank() && !shouldSuppressInsightSentence(it) }
        ?.let(::sanitizeInsightNarrativeForDisplay)
        .orEmpty()
    val primary = narrativePrimary.ifBlank { articleInsight.quickConclusion.trim() }
    val clauses = mutableListOf<String>()
    if (primary.isNotBlank()) {
        clauses += splitPrimaryIntoBodyClauses(primary)
    }
    for (kp in articleInsight.keyPoints.map { it.trim() }.filter { it.isNotBlank() }.take(2)) {
        if (isInsightArtifactLine(kp)) continue
        if (clauses.none { isNearDuplicateInsightText(it, kp) }) {
            clauses += stripInsightTerminalPunctuation(kp)
        }
    }
    if (clauses.isEmpty()) return listOf("正在生成速览，请稍候⋯")
    return clauses.map { ensureInsightTerminalPunctuation(it) }
}

fun buildMergedArticleInsightDisplay(
    articleInsight: ArticleInsight,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    currentTitle: String = "",
    currentDescription: String = "",
): MergedArticleInsightDisplay {
    return MergedArticleInsightDisplay(
        title = "AI 速览",
        bodyLines = buildArticleInsightBodyLines(articleInsight),
        metaTags = buildArticleInsightMetaTags(articleInsight),
        relevanceLines = buildArticleInsightRelevanceLines(
            articleInsight,
            relevanceAnchorTagToTopic,
            relevanceAnchorCustomTopics,
            currentTitle,
            currentDescription,
        ),
    )
}

/** 收藏摘要是否与当前 AI 速览同源（仅生成标签、总结复用速览）。 */
fun FavoriteAutoSummaryEntry.isSummaryReusedFromArticleInsight(insight: ArticleInsight?): Boolean {
    if (insight == null) return false
    val reusable = insight.reusableOneLineSummaryForFavorite() ?: return false
    return oneLineSummary.trim() == reusable.trim()
}
