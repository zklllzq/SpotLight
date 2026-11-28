package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapFitCache
import com.xmankevin.lightspot.data.insight.triage.compactInboxTriageHeapLabel
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCompactLcpLength
import com.xmankevin.lightspot.data.insight.triage.inboxTriageIsBrandOnlyCompact
import com.xmankevin.lightspot.data.insight.triage.leftoverItemMatchesHeapTitle
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 专题目录的匹配索引：id / 堆名 / 压缩名 / 非品牌最长公共前缀四级对 token，以及按篇目标题对主体。
 * 一轮装配里只建一次 compact / 标题索引，禁止每个 token 都 rebuild HashMap。
 */
internal class InboxTriageCatalogLookup(
    val catalog: List<InboxTriageTopicEntry>,
) {
    private val byIdLower = HashMap<String, InboxTriageTopicEntry>(catalog.size * 2)
    private val byTitleLower = HashMap<String, InboxTriageTopicEntry>(catalog.size * 2)
    private val titleCompact = Array(catalog.size) { compactInboxTriageHeapLabel(catalog[it].title) }
    private val idCompact = Array(catalog.size) { compactInboxTriageHeapLabel(catalog[it].heapId) }

    init {
        for (entry in catalog) {
            byIdLower[entry.heapId.lowercase()] = entry
            val titleKey = entry.title.trim().lowercase()
            if (titleKey.isNotEmpty()) byTitleLower.putIfAbsent(titleKey, entry)
        }
    }

    fun plus(entry: InboxTriageTopicEntry): InboxTriageCatalogLookup {
        if (catalog.any { it.heapId == entry.heapId }) return this
        return InboxTriageCatalogLookup(catalog + entry)
    }

    fun matchToken(token: String): String? {
        val raw = token.trim()
        if (raw.isEmpty() || catalog.isEmpty()) return null
        byIdLower[raw.lowercase()]?.let { return it.heapId }
        byTitleLower[raw.lowercase()]?.let { return it.heapId }
        val compact = compactInboxTriageHeapLabel(raw)
        if (compact.isEmpty()) return null
        var bestId: String? = null
        var bestTitleLen = -1
        for (i in catalog.indices) {
            val titleC = titleCompact[i]
            val idC = idCompact[i]
            if (compact != titleC && compact != idC) continue
            if (titleC.length > bestTitleLen) {
                bestTitleLen = titleC.length
                bestId = catalog[i].heapId
            }
        }
        if (bestId != null) return bestId
        bestTitleLen = -1
        var bestLcp = -1
        for (i in catalog.indices) {
            val titleC = titleCompact[i]
            if (titleC.isEmpty()) continue
            val prefixHit =
                (compact.length >= 4 && titleC.startsWith(compact) && !inboxTriageIsBrandOnlyCompact(compact)) ||
                    (titleC.length >= 4 && compact.startsWith(titleC) && !inboxTriageIsBrandOnlyCompact(titleC))
            val lcp = inboxTriageCompactLcpLength(compact, titleC)
            val lcpHit = lcp >= 4 && !inboxTriageIsBrandOnlyCompact(compact.take(lcp))
            if (!prefixHit && !lcpHit) continue
            val usedLcp = if (prefixHit) minOf(compact.length, titleC.length) else lcp
            if (usedLcp > bestLcp || (usedLcp == bestLcp && titleC.length > bestTitleLen)) {
                bestLcp = usedLcp
                bestTitleLen = titleC.length
                bestId = catalog[i].heapId
            }
        }
        if (bestId != null) return bestId
        if (raw.toIntOrNull() != null) return null
        val slug = inboxTriageTopicIdFromTitle(raw)
        if (slug.isNotEmpty()) byIdLower[slug.lowercase()]?.let { return it.heapId }
        return null
    }

    fun matchItemSubject(item: FeedItem, cache: InboxTriageHeapFitCache): InboxTriageTopicEntry? {
        if (catalog.isEmpty() || item.title.isBlank()) return null
        var best: InboxTriageTopicEntry? = null
        var bestScore = -1
        for (entry in catalog) {
            if (!leftoverItemMatchesHeapTitle(item, entry.title, cache)) continue
            val remainder = cache.remainder(entry.title)
            val score = if (item.title.contains(entry.title, ignoreCase = true)) {
                1_000 + entry.title.length
            } else {
                remainder.length
            }
            if (score > bestScore) {
                bestScore = score
                best = entry
            }
        }
        return best
    }
}
