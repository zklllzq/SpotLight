package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 资讯缓存只保留仍在订阅里的源。收藏一律留下。
 * 地址或源名任一对上就算仍在订阅，编辑源地址（换协议 / 加斜杠）不会把整源缓存冲掉。
 */
internal object RssSubscriptionScopePolicy {

    fun unfavoritedOutsideSubscriptions(
        cached: List<FeedItem>,
        favorites: Set<String>,
        sources: List<FeedSource>,
    ): Set<String> {
        if (sources.isEmpty()) return emptySet()
        val urlKeys = HashSet<String>(sources.size * 2)
        val names = HashSet<String>(sources.size * 2)
        for (source in sources) {
            source.url.trim().takeIf { it.isNotEmpty() }?.let { urlKeys.add(normalizeArticleLinkForMatch(it)) }
            source.name.trim().takeIf { it.isNotEmpty() }?.let(names::add)
        }
        val out = HashSet<String>()
        for (item in cached) {
            val link = item.link
            if (link.isBlank() || link in favorites) continue
            if (!belongsTo(item, urlKeys, names)) out.add(link)
        }
        return out
    }

    private fun belongsTo(item: FeedItem, urlKeys: Set<String>, names: Set<String>): Boolean {
        val itemUrl = item.sourceUrl?.trim().orEmpty()
        val itemName = item.source.trim()
        if (itemUrl.isEmpty() && itemName.isEmpty()) return true
        if (itemUrl.isNotEmpty() && normalizeArticleLinkForMatch(itemUrl) in urlKeys) return true
        return itemName.isNotEmpty() && itemName in names
    }
}
