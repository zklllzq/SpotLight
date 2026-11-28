package com.xmankevin.lightspot.data.llm.podcast

import com.xmankevin.lightspot.data.llm.summary.MultiSummaryClosingPolicy
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.remote.websearch.DeepSeekWebSearchEngine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 云端播客文案的联网补充。端侧写稿不调用。开关关闭、没有检索词或 15 秒没有结果时返回空串。
 */
object PodcastWebSearchPolicy {
    const val TimeoutMs: Long = 15_000L

    fun query(
        type: PodcastType,
        topicQuery: String?,
        topicTags: List<String>?,
        articleTitle: String?,
        corpusTexts: List<String>,
    ): String {
        val keywords = when (type) {
            PodcastType.ARTICLE -> listOfNotNull(articleTitle?.trim()?.takeIf { it.isNotEmpty() })
            PodcastType.DAILY -> emptyList()
            PodcastType.TOPIC -> buildList {
                topicTags.orEmpty().forEach { tag ->
                    if (tag.isNotBlank()) add(tag.trim())
                }
                topicQuery.orEmpty()
                    .split(' ', '，', ',', '、', '；', ';', '\n')
                    .forEach { part ->
                        if (part.isNotBlank()) add(part.trim())
                    }
            }
        }
        return MultiSummaryClosingPolicy.buildClosingSearchQuery(
            keywords = keywords,
            existingSummary = "",
            corpusTexts = corpusTexts,
            fallback = "",
        )
    }

    suspend fun cloudSupplement(
        webSearchEnabled: Boolean,
        deepSeekDataStore: DeepSeekDataStore,
        type: PodcastType,
        topicQuery: String?,
        topicTags: List<String>?,
        articleTitle: String?,
        corpusTexts: List<String>,
    ): String {
        if (!webSearchEnabled) return ""
        val searchQuery = query(type, topicQuery, topicTags, articleTitle, corpusTexts)
        if (searchQuery.isBlank()) return ""
        val results = withTimeoutOrNull(TimeoutMs) {
            DeepSeekWebSearchEngine.search(searchQuery, deepSeekDataStore).getOrNull()
        }.orEmpty()
        if (results.isEmpty()) return ""
        return results.take(8).joinToString("\n") { "• ${it.title}: ${it.snippet}" }
    }

    fun attach(sourceText: String, supplement: String): String {
        if (supplement.isBlank()) return sourceText
        return "$sourceText\n\n联网检索补充（只作背景，不要逐条念出链接）：\n$supplement"
    }
}
