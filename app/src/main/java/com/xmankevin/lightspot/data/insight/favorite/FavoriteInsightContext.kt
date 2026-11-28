package com.xmankevin.lightspot.data.insight.favorite

import com.xmankevin.lightspot.data.insight.article.sanitizeInsightNarrativeForDisplay
import com.xmankevin.lightspot.data.insight.article.shouldDisplayArticleInsightRelevanceReason
import com.xmankevin.lightspot.data.insight.article.shouldSuppressChangeSummaryLine
import com.xmankevin.lightspot.data.insight.article.shouldSuppressInsightSentence
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
/**
 * 若已有可用的 AI 速览正文/结论（**端侧或云侧均可**），收藏「一句话」直接复用为一句话总结、并仅向模型请标签，以降低耗时与重复推理。
 * 与文章页展示一致时优先 [narrativeBody]（经 [sanitizeInsightNarrativeForDisplay]），**字数**以生成时为准、不做客户端截断。
 * 返回 null 表示需完整生成。排除短正文跳过、能力关闭、生成失败占位与「速览暂时不可用」等文案。
 */
fun ArticleInsight.reusableOneLineSummaryForFavorite(): String? {
    if (ArticleInsightLlmPolicy.isInsightDisplaySuppressedStaleness(meta.stalenessHint)) return null
    if (meta.stalenessHint == "生成失败") return null
    // 端侧速览同样可作为收藏「一句话总结」复用：端侧收藏总结改为复用已有速览、仅另生成标签，
    // 不再因 insightGenerationSide==ON_DEVICE 而 return null（避免端侧重复生成总结、徒增耗时与负载）。
    // 与文章页 [buildArticleInsightBodyLines] 一致：优先 narrativeBody，再 quickConclusion，避免卡片展示长速览却收藏短结论。
    val narrativePrimary = narrativeBody?.trim()
        ?.takeIf { it.isNotBlank() && !shouldSuppressInsightSentence(it) }
        ?.let(::sanitizeInsightNarrativeForDisplay)
        ?.takeIf { it.isNotBlank() }
    if (narrativePrimary != null) return narrativePrimary
    val q = quickConclusion.trim()
    if (q.isNotBlank() && !q.contains("速览暂时不可用")) {
        return q
    }
    val n = narrativeBody?.trim().orEmpty()
    if (n.isNotBlank()) {
        return sanitizeInsightNarrativeForDisplay(n).takeIf { it.isNotBlank() }
    }
    return null
}

/**
 * 收藏「一句话 + 标签」生成时，若已有单篇 AI 速览，作为端侧/云端抽取的参考（不替代标题与正文，仅对齐视角）。
 */
fun buildFavoriteInsightContextForPrompt(
    insight: ArticleInsight,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
): String {
    val parts = mutableListOf<String>()
    if (insight.quickConclusion.isNotBlank()) {
        parts.add("速览结论：${insight.quickConclusion}")
    }
    if (insight.relevanceReason.isNotBlank() &&
        shouldDisplayArticleInsightRelevanceReason(
            insight.relevanceReason,
            relevanceAnchorTagToTopic,
            relevanceAnchorCustomTopics,
        )
    ) {
        parts.add("相关性：${insight.relevanceReason}")
    }
    if (insight.keyPoints.isNotEmpty()) {
        val kp = insight.keyPoints.map { it.trim() }.filter { it.isNotBlank() }.take(4).joinToString("；")
        if (kp.isNotBlank()) parts.add("要点：$kp")
    }
    if (insight.changeSummary.isNotBlank() && !shouldSuppressChangeSummaryLine(insight.changeSummary)) {
        parts.add("变化：${insight.changeSummary}")
    }
    if (parts.isEmpty()) return ""
    return buildString {
        append("【本篇已有 AI 速览，生成收藏一句话摘要与标签时请对齐下列信息，避免仅重复标题；可与速览互补但勿矛盾】\n")
        append(parts.joinToString("\n"))
    }
}

/**
 * 收藏「一句话+标签」批量任务单行（含可选从速览复用一句话）。
 */
data class FavoriteOneLineBatchInput(
    val title: String,
    val content: String,
    val insightContext: String? = null,
    val prefilledSummary: String? = null,
)

/** 收藏标签生成 prompt：告知模型勿输出关注主题页已隐藏的标签（与主题分类推理上下文一致）。 */
fun buildFavoriteHiddenTagsExclusionHint(hiddenTags: Set<String>): String {
    if (hiddenTags.isEmpty()) return ""
    return "以下标签已在关注主题中隐藏，禁止生成（勿输出相同用词）：${hiddenTags.sorted().joinToString("、")}"
}

/** 解析后剔除隐藏标签，避免云/端模型忽略 prompt 约束时仍写入收藏摘要。 */
fun filterFavoriteTagsExcludingHidden(tags: List<String>, hiddenTags: Set<String>): List<String> {
    // 先清洗非法字符（空格/斜杠等），与 ContentOutputGuard / 入库 sanitize 同一规则，
    // 避免云端吐出 "Android XR" 后在校验阶段被整单拒绝。
    val sanitized = FavoriteTagCharset.sanitizeStoredTags(tags)
    if (hiddenTags.isEmpty()) return sanitized
    return sanitized.filter { it !in hiddenTags }
}
