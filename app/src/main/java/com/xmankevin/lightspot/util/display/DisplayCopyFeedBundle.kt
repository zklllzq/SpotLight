package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import org.jsoup.Jsoup

/** Feed 列表展示文案预计算（标题 + 搜索摘要），经 [DisplayCopyGateway] 格式化。 */
object DisplayCopyFeedBundle {

    /** 近 24h 条目始终预格式化，避免首屏 composition 走 [displayCopyForUi]。 */
    const val TITLE_BUDGET_RECENT_MS = 24L * 60L * 60L * 1000L

    /**
     * 资讯表不超过此条数时标题全量预热。304 条短标题不是堆压力；
     * 窗口化会把冷启已全量格式化的标题丢掉，猛甩时主线程再算。
     */
    const val TITLE_FULL_LIST_MAX = 400

    /** 超大表才窗口化：视口两侧各预热这么多条。 */
    const val TITLE_VIEWPORT_LOOKAHEAD = 48

    data class FormattedMaps(
        val formattedTitles: Map<String, String>,
        val formattedDescSnippets: Map<String, String>,
    )

    fun buildFormattedMaps(
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry>,
        perItemShowOriginal: Map<String, Boolean>,
        searchQuery: String,
    ): FormattedMaps = FormattedMaps(
        formattedTitles = buildFormattedTitles(items, translations, perItemShowOriginal),
        formattedDescSnippets = buildFormattedDescSnippets(items, searchQuery),
    )

    /**
     * 标题预计算预算：条数 ≤ [fullListMax] 时全表；否则近 [recentWindowMs] ∪ 视口 ± [lookahead]。
     * 调用方须 [mergeLiveFormattedTitles]，禁止用窗口结果整表替换已算标题。
     */
    fun itemsForFormattedTitleBudget(
        items: List<FeedItem>,
        nowMs: Long,
        viewportStart: Int,
        viewportEnd: Int,
        recentWindowMs: Long = TITLE_BUDGET_RECENT_MS,
        lookahead: Int = TITLE_VIEWPORT_LOOKAHEAD,
        fullListMax: Int = TITLE_FULL_LIST_MAX,
    ): List<FeedItem> {
        if (items.isEmpty()) return emptyList()
        if (items.size <= fullListMax) return items
        val cutoff = nowMs - recentWindowMs
        val last = items.lastIndex
        val start = (viewportStart - lookahead).coerceIn(0, last)
        val end = (viewportEnd + lookahead).coerceIn(start, last)
        val seen = HashSet<String>(items.size.coerceAtMost(64))
        val out = ArrayList<FeedItem>(32)
        for (item in items) {
            if (parsePubDateForLabelWithFallback(item.pubDate, nowMs) < cutoff) continue
            if (seen.add(item.link)) out.add(item)
        }
        for (i in start..end) {
            val item = items[i]
            if (seen.add(item.link)) out.add(item)
        }
        return out
    }

    /**
     * 把本轮预算结果并入仍在表内的已算标题。禁止用窗口 Map 整表替换，否则滑出视口的标题会被丢掉。
     */
    fun mergeLiveFormattedTitles(
        computed: Map<String, String>,
        previous: Map<String, String>,
        liveLinks: Collection<String>,
    ): Map<String, String> {
        if (previous.isEmpty()) return computed
        val live = liveLinks.toHashSet()
        val out = HashMap<String, String>(previous.size + computed.size)
        for ((link, title) in previous) {
            if (link in live) out[link] = title
        }
        out.putAll(computed)
        return out
    }

    fun buildFormattedTitles(
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry>,
        perItemShowOriginal: Map<String, Boolean>,
        previousTitles: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        if (items.isEmpty()) return emptyMap()
        val out = HashMap<String, String>(items.size)
        for (item in items) {
            val translated = translations[item.link]?.translatedTitle
            val raw = rawListTitle(item, translated, perItemShowOriginal[item.link])
            val prev = previousTitles[item.link]
            val formatted = DisplayCopyGateway.formatForDisplay(raw, DisplayTextKind.Title)
            out[item.link] = if (prev != null && formatted == prev) prev else formatted
        }
        return out
    }

    fun buildFormattedDescSnippets(
        items: List<FeedItem>,
        keyword: String,
        previousSnippets: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        if (items.isEmpty() || keyword.isBlank()) return emptyMap()
        val k = keyword.trim()
        if (k.isEmpty()) return emptyMap()
        val out = HashMap<String, String>()
        for (item in items) {
            val prev = previousSnippets[item.link]
            if (prev != null && prev.contains(k, ignoreCase = true)) {
                out[item.link] = prev
                continue
            }
            val descPlain = item.description.takeIf { it.isNotBlank() }
                ?: item.descriptionHtml?.let { Jsoup.parse(it).text() }
                ?: ""
            if (descPlain.isBlank()) continue
            val formattedDesc = DisplayCopyGateway.formatForDisplay(descPlain, DisplayTextKind.Description)
            if (!formattedDesc.contains(k, ignoreCase = true)) continue
            val snippet = extractSnippetContainingKeyword(formattedDesc, k) ?: continue
            out[item.link] = snippet
        }
        return out
    }

    fun rawListTitle(
        item: FeedItem,
        translatedTitle: String?,
        perItemShowOriginal: Boolean?,
    ): String {
        val showOriginal = perItemShowOriginal != false
        return if (showOriginal || translatedTitle.isNullOrBlank()) item.title else translatedTitle
    }

    fun extractSnippetContainingKeyword(text: String, keyword: String): String? {
        if (text.isBlank() || keyword.isBlank()) return null
        val lower = text.lowercase()
        val k = keyword.lowercase()
        val idx = lower.indexOf(k)
        if (idx < 0) return null
        val sentenceEnd = charArrayOf('。', '！', '!', '？', '?', '\n', '.')
        val start = (idx downTo 0).firstOrNull { i ->
            i == 0 || sentenceEnd.any { text[i - 1] == it }
        } ?: 0
        val end = (idx + k.length until text.length).firstOrNull { i ->
            i >= text.length || sentenceEnd.any { text[i] == it }
        } ?: text.length
        return text.substring(start, end).trim().take(60)
    }
}
