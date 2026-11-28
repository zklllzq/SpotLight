package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy

/**
 * 资讯刷新合并：必须对「提交瞬间」的最新缓存做，不能对开拉前的旧快照做。
 * 否则并发第二轮会用旧底盖掉第一轮已经写入的新列表。
 */
data class FeedFetchMergeResult(
    val items: List<FeedItem>,
    val updatedSourceNames: Set<String>,
)

object FeedFetchMergePolicy {

    fun mergeItemFields(existing: FeedItem, incoming: FeedItem, existingHtmlFingerprint: Long?): FeedItem = incoming.copy(
        description = incoming.description.takeIf { it.isNotBlank() } ?: existing.description,
        descriptionHtml = incoming.descriptionHtml?.takeIf { it.isNotBlank() } ?: existing.descriptionHtml,
        imageUrl = incoming.imageUrl?.takeIf { it.isNotBlank() } ?: existing.imageUrl,
        imageUrls = if (incoming.imageUrls.isNotEmpty()) incoming.imageUrls else existing.imageUrls,
        pubDate = FeedPubDateRetentionPolicy.retainedPubDate(existing, incoming, existingHtmlFingerprint),
        firstSeenAt = existing.firstSeenAt.takeIf { it > 0L } ?: incoming.firstSeenAt,
    )

    /** 单篇按 RSS 重拉（[FeedRepository.refreshFeedItemFromRss]）的字段合并；[current] 须已带上 RSS 正文 HTML。 */
    fun mergeFromRssRefresh(current: FeedItem, fresh: FeedItem): FeedItem = current.copy(
        title = fresh.title.ifBlank { current.title },
        description = fresh.description.ifBlank { current.description },
        descriptionHtml = fresh.descriptionHtml?.takeIf { it.isNotBlank() } ?: current.descriptionHtml,
        imageUrl = fresh.imageUrl?.takeIf { it.isNotBlank() } ?: current.imageUrl,
        imageUrls = fresh.imageUrls.ifEmpty { current.imageUrls },
        pubDate = FeedPubDateRetentionPolicy.retainedPubDate(current, fresh, FeedDescriptionHtmlPolicy.fingerprintOf(current)),
        source = fresh.source.ifBlank { current.source },
        sourceUrl = fresh.sourceUrl ?: current.sourceUrl,
    )

    /**
     * @param storedHtmlFingerprints 缓存条目已存 RSS 正文 HTML 的指纹（缓存条目不带 HTML，靠它判断正文变没变）。
     */
    fun mergeFetchedIntoLatestCache(
        latestCache: List<FeedItem>,
        sources: List<FeedSource>,
        fetchedBySource: List<List<FeedItem>>,
        favoriteLinks: Set<String>,
        parsePubDate: (String) -> Long,
        storedHtmlFingerprints: Map<String, Long>,
        admitCutoffMs: Long = Long.MIN_VALUE,
    ): FeedFetchMergeResult {
        require(sources.size == fetchedBySource.size) {
            "sources(${sources.size}) and fetchedBySource(${fetchedBySource.size}) size mismatch"
        }
        val existingHtmlFingerprint: (FeedItem) -> Long? = { existing ->
            FeedDescriptionHtmlPolicy.fingerprintOf(existing) ?: storedHtmlFingerprints[existing.link]
        }
        val cachedLinks = latestCache.mapTo(HashSet(latestCache.size)) { it.link }
        val cachedBySource = latestCache.groupBy { it.source }
        val updatedSourceNames = mutableSetOf<String>()
        val fresh = ArrayList<FeedItem>(latestCache.size)
        sources.zip(fetchedBySource).forEach { (src, fetchedRaw) ->
            val cachedForSource = cachedBySource[src.name].orEmpty()
            val fetched = fetchedRaw.filterNot { item ->
                item.link !in cachedLinks &&
                    FeedCachePrunePolicy.shouldRejectNewArrival(item, favoriteLinks, admitCutoffMs, parsePubDate)
            }
            if (feedSourceHasVisibleUpdates(cachedForSource, fetched, existingHtmlFingerprint)) {
                updatedSourceNames.add(src.name)
                val byLink = cachedForSource.associateBy { it.link }.toMutableMap()
                fetched.forEach { new ->
                    val existing = byLink[new.link]
                    byLink[new.link] = if (existing == null) new else mergeItemFields(existing, new, existingHtmlFingerprint(existing))
                }
                fresh.addAll(byLink.values)
            } else {
                fresh.addAll(cachedForSource)
            }
        }
        val merged = LinkedHashMap<String, FeedItem>(latestCache.size + fresh.size)
        latestCache.forEach { merged[it.link] = it }
        fresh.forEach { new ->
            val existing = merged[new.link]
            merged[new.link] = if (existing == null) new else mergeItemFields(existing, new, existingHtmlFingerprint(existing))
        }
        latestCache.filter { it.link in favoriteLinks && it.link !in merged }.forEach { item ->
            merged[item.link] = item
        }
        val items = merged.values.sortedByDescending { parsePubDate(it.pubDate) }
        return FeedFetchMergeResult(items = items, updatedSourceNames = updatedSourceNames)
    }
}
