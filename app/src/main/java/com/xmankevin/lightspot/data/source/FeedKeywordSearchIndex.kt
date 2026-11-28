package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import java.util.concurrent.ConcurrentHashMap

/**
 * 首页 / AI 搜索共用的关键词匹配：按 link 缓存归一化正文（含译文），支持整词、分词全命中、
 * 字符顺序子序列三种命中方式。与 [FeedRepository.searchCached] 同一套匹配规则。
 *
 * 资讯列表条目不带 RSS 正文 HTML；正文部分用写入时存下的去标签文字（[loadSearchText]），
 * 同步取 [getNormalizedText] 之前须经 [warm] 读进缓存。
 */
internal class FeedKeywordSearchIndex(
    private val loadSearchText: suspend (Collection<String>) -> Map<String, String>,
) {
    private val normalizedTextCache = ConcurrentHashMap<String, String>()
    private val translatedNormalizedTextCache = ConcurrentHashMap<String, String>()

    private val htmlTagRegex = Regex("<[^>]+>")
    private val normalizeRegex = Regex("[\\s\\p{P}_]+")

    private fun normalizedText(item: FeedItem, htmlPlain: String): String =
        normalizeSearchText("${item.title} ${item.description} $htmlPlain")

    /** 缓存里还没有、自己也没带 HTML 的条目，批量读存下的正文搜索文字。 */
    suspend fun warm(items: List<FeedItem>) {
        val missing = items.filter { it.descriptionHtml == null && !normalizedTextCache.containsKey(it.link) }
        if (missing.isEmpty()) return
        val texts = loadSearchText(missing.map { it.link })
        for (item in missing) {
            normalizedTextCache.putIfAbsent(item.link, normalizedText(item, texts[item.link].orEmpty()))
        }
    }

    fun getNormalizedText(item: FeedItem): String {
        return normalizedTextCache.getOrPut(item.link) {
            normalizedText(item, item.descriptionHtml?.let(FeedDescriptionHtmlPolicy::searchText).orEmpty())
        }
    }

    fun getNormalizedTextWithTranslation(item: FeedItem, translationCache: Map<String, TranslationCacheEntry>?): String {
        return translatedNormalizedTextCache.getOrPut(item.link) {
            val base = getNormalizedText(item)
            val entry = translationCache?.get(item.link)
            if (entry != null && (entry.translatedTitle.isNotBlank() || entry.translatedBody.isNotBlank())) {
                val translatedPlain = entry.translatedBody.replace(htmlTagRegex, " ")
                normalizeSearchText("$base ${entry.translatedTitle} $translatedPlain")
            } else {
                base
            }
        }
    }

    fun clearNormalizedTextCache() { normalizedTextCache.clear() }

    fun clearTranslatedNormalizedTextCache() { translatedNormalizedTextCache.clear() }

    fun invalidateTranslatedNormalizedTextCacheForLink(link: String) { translatedNormalizedTextCache.remove(link) }

    suspend fun searchInItems(items: List<FeedItem>, keyword: String, translationCache: Map<String, TranslationCacheEntry>? = null): List<FeedItem> {
        val k = keyword.trim()
        if (k.isBlank()) return emptyList()
        warm(items)
        val normalizedKeyword = normalizeSearchText(k)
        val tokens = splitSearchTokens(k)
        val result = mutableListOf<FeedItem>()
        for ((index, item) in items.withIndex()) {
            if (index % 50 == 0) kotlinx.coroutines.yield()
            if (itemMatchesKeyword(item, k, normalizedKeyword, tokens, translationCache)) {
                result.add(item)
            }
        }
        return result.sortedByDescending { parsePubDateForLabel(it.pubDate) }
    }

    private fun itemMatchesKeyword(item: FeedItem, k: String, normalizedKeyword: String, tokens: List<String>, translationCache: Map<String, TranslationCacheEntry>? = null): Boolean {
        val normalizedJoined = if (translationCache != null) getNormalizedTextWithTranslation(item, translationCache) else getNormalizedText(item)
        val directHit = normalizedKeyword.isNotBlank() && normalizedJoined.contains(normalizedKeyword)
        val tokenHit = tokens.isNotEmpty() && tokens.all { t -> normalizedJoined.contains(t) }
        val charsInOrderHit = k.length in 1..30 && normalizedJoined.containsCharsInOrder(normalizedKeyword)
        return directHit || tokenHit || charsInOrderHit
    }

    /** 检查 target 的字符是否按顺序出现在 this 中（不必连续） */
    private fun String.containsCharsInOrder(target: String): Boolean {
        if (target.isEmpty()) return true
        var i = 0
        for (c in this) {
            if (i < target.length && c == target[i]) i++
            if (i == target.length) return true
        }
        return false
    }

    private fun splitSearchTokens(input: String): List<String> {
        return input
            .trim()
            .split(Regex("[\\s\\p{Punct}，。！？、；：·“”‘’（）【】《》]+"))
            .map { normalizeSearchText(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun normalizeSearchText(text: String): String {
        return text.lowercase().replace(normalizeRegex, "")
    }
}
