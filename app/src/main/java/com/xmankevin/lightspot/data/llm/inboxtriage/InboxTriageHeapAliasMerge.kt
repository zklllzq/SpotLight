package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapFitCache
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCompactLcpLength
import com.xmankevin.lightspot.data.insight.triage.leftoverItemMatchesHeapTitle
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/**
 * 专题堆的别名并组：小堆按「堆名/堆 id 别名命中」或「多数成员贴合大堆标题」并入大堆（品牌打架不并）。
 * 并查集一次扫完；只比对标题/堆 id，禁止扫文章 n-gram。
 */

/** 两堆名是否可按别名并组：只比对标题/堆 id，禁止扫文章 n-gram。 */
internal fun inboxTriageAliasTitleHit(
    smallTitle: String,
    candTitle: String,
    candHeapId: String,
    cache: InboxTriageHeapFitCache,
): Boolean {
    val raw = smallTitle.trim()
    if (raw.isEmpty()) return false
    if (raw.equals(candHeapId, ignoreCase = true) || raw.equals(candTitle.trim(), ignoreCase = true)) return true
    val compact = cache.compact(smallTitle)
    if (compact.isEmpty()) return false
    val titleC = cache.compact(candTitle)
    val idC = cache.compact(candHeapId)
    if (compact == titleC || compact == idC) return true
    if (titleC.isNotEmpty()) {
        val prefixHit =
            (compact.length >= 4 && titleC.startsWith(compact) && cache.remainder(compact).isNotEmpty()) ||
                (titleC.length >= 4 && compact.startsWith(titleC) && cache.remainder(titleC).isNotEmpty())
        val lcp = inboxTriageCompactLcpLength(compact, titleC)
        val lcpHit = lcp >= 4 && cache.remainder(compact.take(lcp)).isNotEmpty()
        if (prefixHit || lcpHit) return true
    }
    val slug = inboxTriageTopicIdFromTitle(raw)
    return slug.isNotEmpty() && slug.equals(candHeapId, ignoreCase = true)
}

internal fun mergeInboxTriageAliasHeaps(
    records: List<InboxTriageHeapRecord>,
    items: List<FeedItem>,
    seedCatalog: List<InboxTriageTopicEntry> = emptyList(),
    shouldAbort: () -> Boolean = { false },
    cache: InboxTriageHeapFitCache = InboxTriageHeapFitCache(),
): List<InboxTriageHeapRecord> {
    if (records.size <= 1) return records
    val itemByLink = items.associateBy { it.link }
    val seedTitles = seedCatalog.map { cache.compact(it.title) }.toHashSet()
    val n = records.size
    val parent = IntArray(n) { it }
    fun find(i: Int): Int {
        var x = i
        while (parent[x] != x) {
            parent[x] = parent[parent[x]]
            x = parent[x]
        }
        return x
    }
    val memberLists = Array(n) { records[it].members.toMutableList() }
    val order = records.indices.sortedBy { records[it].members.size }
    for (smallIdx in order) {
        abortIfInboxTriageCancelled(shouldAbort)
        val small = find(smallIdx)
        if (small != smallIdx) continue
        val smallRec = records[small]
        val smallItems = memberLists[small].mapNotNull { itemByLink[it.link] }
        val smallBrand = cache.brand(smallRec.title)
        var best = -1
        var bestScore = 0
        val seenCand = HashSet<Int>(n)
        for (candIdx in 0 until n) {
            val cand = find(candIdx)
            if (cand == small || !seenCand.add(cand)) continue
            val candRec = records[cand]
            val candBrand = cache.brand(candRec.title)
            if (smallBrand != null && candBrand != null && smallBrand != candBrand) continue
            val tokenHit = inboxTriageAliasTitleHit(smallRec.title, candRec.title, candRec.heapId, cache)
            val majority = if (tokenHit || smallItems.isEmpty()) {
                false
            } else {
                val fit = smallItems.count { leftoverItemMatchesHeapTitle(it, candRec.title, cache) }
                fit * 2 >= smallItems.size
            }
            if (!tokenHit && !majority) continue
            val seedBonus = if (cache.compact(candRec.title) in seedTitles) 50 else 0
            val score = memberLists[cand].size * 10 + candRec.title.length + seedBonus + if (tokenHit) 5 else 0
            if (score > bestScore) {
                bestScore = score
                best = cand
            }
        }
        if (best >= 0) {
            memberLists[best] = (memberLists[best] + memberLists[small]).distinctBy { it.link }.toMutableList()
            parent[small] = best
        }
    }
    val seen = HashSet<Int>(n)
    val out = ArrayList<InboxTriageHeapRecord>(n)
    for (i in 0 until n) {
        val root = find(i)
        if (!seen.add(root)) continue
        out.add(records[root].copy(members = memberLists[root].toList()))
    }
    return out
}
