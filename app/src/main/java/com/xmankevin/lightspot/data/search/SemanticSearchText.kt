package com.xmankevin.lightspot.data.search

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/** 标题+摘要过短（字符数）时并入 [FeedItem.descriptionHtml] 去标签后的正文，提升预向量化语义。 */
private const val SEMANTIC_DOC_HTML_MERGE_MAX_BASE_CHARS = 200

/**
 * 资讯列表条目不带 [FeedItem.descriptionHtml]（只有摘要为空的条目带着）。
 * 标题+摘要非空但较短时文档文本要并入正文，这类条目编码前须先按 link 补回 HTML。
 */
fun FeedItem.semanticTextNeedsDescriptionHtml(): Boolean {
    if (descriptionHtml != null) return false
    val base = "$title $description".trim()
    return base.isNotBlank() && base.length < SEMANTIC_DOC_HTML_MERGE_MAX_BASE_CHARS
}

/**
 * 语义搜索用文档文本构建：供向量化、Reranker 精排与后台预向量化共用。
 * 始终包含标题与正文描述参与检索；若存在收藏摘要则在其基础上追加一句话总结与标签，仅作增强，不替代标题与内容。
 * title+description 为空时用 descriptionHtml strip 或 title/link 作为最小文本，避免空文本导致条目被跳过向量化。
 * 当 title+description 非空但较短时并入 descriptionHtml 纯文本（RSS 摘要常短于正文）。
 */
fun buildDocumentTextForSemanticSearch(item: FeedItem, entry: FavoriteAutoSummaryEntry?): String {
    val htmlPlain = item.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() }?.trim().orEmpty()
    var base = "${item.title} ${item.description}".trim()
    if (base.isBlank()) {
        base = htmlPlain
        if (base.isBlank()) base = listOfNotNull(item.title, item.link).filter { it.isNotBlank() }.joinToString(" ")
        // 正文很少或全空时至少用 link 兜底，避免被 ensureVectorsForItems 判为 isBlank 而跳过预向量化
        if (base.isBlank()) base = item.link.ifBlank { " " }
    } else if (htmlPlain.isNotBlank() && base.length < SEMANTIC_DOC_HTML_MERGE_MAX_BASE_CHARS) {
        base = "$base $htmlPlain".trim()
    }
    if (entry == null) return base.take(2000)
    val extra = listOfNotNull(
        entry.oneLineSummary.takeIf { it.isNotBlank() },
        entry.tags.take(10).joinToString(" ").takeIf { it.isNotBlank() }
    ).joinToString(" ")
    return if (extra.isBlank()) base.take(2000) else "$base $extra".trim().take(2000)
}

/**
 * 仅增强信息文本：一句话总结 + 标签 + 译文（不含标题与正文）。
 * 用于「增强预向量化」时单独编码后与已有向量做加权融合，避免覆盖已有基于标题和内容的向量（译文/总结可能因二次转化丢失信息）。
 */
fun buildDocumentTextEnhancementOnly(
    entry: FavoriteAutoSummaryEntry?,
    translation: TranslationCacheEntry?
): String {
    val summaryPart = listOfNotNull(
        entry?.oneLineSummary?.takeIf { it.isNotBlank() },
        entry?.tags?.take(10)?.joinToString(" ")?.takeIf { it.isNotBlank() }
    ).joinToString(" ")
    val transPart = if (translation == null) "" else listOfNotNull(
        translation.translatedTitle.takeIf { it.isNotBlank() },
        translation.translatedBody.take(800).takeIf { it.isNotBlank() }
    ).joinToString(" ")
    return listOf(summaryPart, transPart).filter { it.isNotBlank() }.joinToString(" ").trim().take(2000)
}
