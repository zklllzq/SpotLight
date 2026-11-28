package com.xmankevin.lightspot.data.llm.prevec
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.data.search.buildDocumentTextForSemanticSearch

private const val MAX_VECTOR_TEXT_LEN = 2000

/** 构造 NI 方向向量化文本时的主题/标签上下文。 */
data class NotInterestedTagContext(
    val matchedTopics: List<String> = emptyList(),
    val matchedTags: List<String> = emptyList(),
    val favoriteSummaryTags: List<String> = emptyList(),
    val hasPodcast: Boolean = false,
    val favoriteSummaryEntry: FavoriteAutoSummaryEntry? = null,
)

/**
 * 按用户选定的不感兴趣方向构造 NI 专属向量化文本（分段拼接，总长 cap 2000）。
 */
object NotInterestedVectorTextBuilder {

    fun buildVectorText(
        feedItem: FeedItem,
        types: Set<NotInterestedReasonType>,
        note: String,
        tagContext: NotInterestedTagContext,
    ): String {
        if (types.isEmpty()) {
            return buildDocumentTextForSemanticSearch(feedItem, tagContext.favoriteSummaryEntry)
                .take(MAX_VECTOR_TEXT_LEN)
        }
        val segments = types.sortedBy { it.ordinal }.mapNotNull { type ->
            segmentFor(type, feedItem, tagContext)
        }
        var text = segments.joinToString("\n").trim()
        val trimmedNote = note.trim()
        if (trimmedNote.isNotBlank()) {
            text = if (text.isBlank()) {
                "[用户备注] $trimmedNote"
            } else {
                "$text\n[用户备注] $trimmedNote"
            }
        }
        return text.trim().take(MAX_VECTOR_TEXT_LEN).ifBlank {
            buildDocumentTextForSemanticSearch(feedItem, tagContext.favoriteSummaryEntry)
                .take(MAX_VECTOR_TEXT_LEN)
        }
    }

    private fun segmentFor(
        type: NotInterestedReasonType,
        feedItem: FeedItem,
        tagContext: NotInterestedTagContext,
    ): String? = when (type) {
        NotInterestedReasonType.TOPIC -> {
            val parts = buildList {
                addAll(tagContext.matchedTopics)
                addAll(tagContext.matchedTags)
                addAll(tagContext.favoriteSummaryTags)
            }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (parts.isEmpty()) null
            else "[主题] ${parts.joinToString(" ")}"
        }
        NotInterestedReasonType.CONTENT -> {
            val body = buildDocumentTextForSemanticSearch(feedItem, tagContext.favoriteSummaryEntry).trim()
            if (body.isBlank()) null else "[内容] $body"
        }
        NotInterestedReasonType.SUBJECT -> {
            // v14810 优化1：RSS 订阅名（feedItem.source）不得作为「主体」进入向量；只取正文作者线索
            val subjectParts = buildList {
                extractAuthorHint(feedItem)?.let { add(it) }
            }.distinct()
            if (subjectParts.isEmpty()) null
            else "[主体] ${subjectParts.joinToString(" ")}"
        }
        NotInterestedReasonType.FORMAT -> {
            val formatHint = inferFormatHint(feedItem, tagContext.hasPodcast)
            if (formatHint.isBlank()) null else "[形式] $formatHint"
        }
    }

    private fun extractAuthorHint(feedItem: FeedItem): String? {
        val html = feedItem.descriptionHtml ?: return null
        val doc = org.jsoup.Jsoup.parse(html)
        val author = doc.select("meta[name=author]").firstOrNull()?.attr("content")?.trim()
            ?: doc.select("[rel=author], .author, .byline").firstOrNull()?.text()?.trim()
        return author?.takeIf { it.isNotBlank() }
    }

    private fun inferFormatHint(feedItem: FeedItem, hasPodcast: Boolean): String {
        if (hasPodcast) return "播客"
        val html = feedItem.descriptionHtml?.lowercase().orEmpty()
        val desc = feedItem.description.lowercase()
        return when {
            html.contains("<video") || desc.contains("视频") -> "视频"
            desc.contains("快讯") || feedItem.title.contains("快讯") -> "快讯"
            feedItem.imageUrls.size > 3 || html.contains("<img") -> "图文"
            // v14810 优化1：兜底不得用 RSS 订阅名（feedItem.source）
            else -> "资讯"
        }
    }
}
