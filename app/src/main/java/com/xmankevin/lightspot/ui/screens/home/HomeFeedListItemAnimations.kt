package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.insight.anomaly.evidenceChainNodes
import com.xmankevin.lightspot.data.insight.anomaly.showsAnomalyEvidenceChain
import com.xmankevin.lightspot.data.insight.anomaly.toEvidenceChainMembers
import com.xmankevin.lightspot.ui.unified.EvidenceChainPreviewCount
import com.xmankevin.lightspot.ui.unified.evidenceChainCardMotionKey
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.homeAiHeapHeaderLazyIndex
import com.xmankevin.lightspot.data.insight.triage.previewArticles
import com.xmankevin.lightspot.data.insight.triage.shouldShowMoreCard
import com.xmankevin.lightspot.data.llm.aisearch.isAiSearchSectionLabel
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.business.feed.FeedCoverPrefetchEntry
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.business.feed.httpCoverUrlOrNull

/**
 * 回顶滚动动画期间资讯卡走 Lite 占位。
 * 与回顶结束后的 animateItem 抑制解耦，避免封面解析被 motion suppress 拖住。
 */
val LocalFeedBackToTopLitePresentation = compositionLocalOf { false }

internal const val TopFeedCoverPrefetchLimit = 8

/** 用户滑动或回顶 Lite 期间推迟非缓存封面解码；motion suppress 不得并入。 */
internal fun shouldDeferFeedCoverResolve(
    litePresentation: Boolean,
    listScrollInProgress: Boolean,
): Boolean = litePresentation || listScrollInProgress

internal fun feedItemPrimaryCoverUrl(item: FeedItem): String? =
    item.imageUrl?.takeIf { it.isNotBlank() }
        ?: item.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }

/** 回顶落点视口封面 URL，供滚动期间预热 L1（分组资讯列表）。 */
internal fun topFeedCoverUrlsForPrefetch(
    sections: List<Pair<String, List<FeedItem>>>,
    limit: Int = TopFeedCoverPrefetchLimit,
): List<String> {
    if (limit <= 0) return emptyList()
    val out = ArrayList<String>(limit)
    val seen = HashSet<String>()
    for ((_, items) in sections) {
        for (item in items) {
            val url = feedItemPrimaryCoverUrl(item) ?: continue
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            if (!seen.add(url)) continue
            out.add(url)
            if (out.size >= limit) return out
        }
    }
    return out
}

/** 议题目录跳转：从目标组起预热封面，滚动期走 Lite。 */
internal fun topFeedCoverUrlsForHeaps(
    heaps: List<HomeTopicVisibleHeap>,
    startHeapId: String? = null,
    limit: Int = TopFeedCoverPrefetchLimit,
): List<String> {
    if (limit <= 0 || heaps.isEmpty()) return emptyList()
    val start = startHeapId
        ?.let { id -> heaps.indexOfFirst { it.heapId == id }.takeIf { it >= 0 } }
        ?: 0
    val out = ArrayList<String>(limit)
    val seen = HashSet<String>()
    for (i in start until heaps.size) {
        for (article in heaps[i].articles) {
            val url = feedItemPrimaryCoverUrl(article.item) ?: continue
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            if (!seen.add(url)) continue
            out.add(url)
            if (out.size >= limit) return out
        }
    }
    return out
}

internal fun homeFeedShouldFreezeMotionToIdle(
    appearAnimationsReady: Boolean,
    searchMode: Boolean,
): Boolean = !appearAnimationsReady && !searchMode

/**
 * 普通列表 [ordinaryNonEmpty] 必须是资讯全集非空，禁止绑筛选后的分组。
 * 筛到零条仍要画摘要 + 空态，不能当成「首帧未就绪」整列卸掉。
 */
internal fun homeFeedListFirstPaintReady(
    searchMode: Boolean,
    aiListActive: Boolean,
    restoreFinished: Boolean,
    heapsNonEmpty: Boolean,
    ordinaryNonEmpty: Boolean,
    ordinaryIdleEmpty: Boolean,
): Boolean = when {
    searchMode -> true
    aiListActive -> restoreFinished || heapsNonEmpty || ordinaryNonEmpty
    else -> ordinaryNonEmpty || ordinaryIdleEmpty
}

internal fun homeFeedCardLazyKey(
    link: String,
    searchMode: Boolean,
    sectionLabel: String = "",
    duplicateOccurrence: Boolean = false,
): String {
    if (searchMode && isAiSearchSectionLabel(sectionLabel)) {
        return "feed_${sectionLabel}_$link"
    }
    if (duplicateOccurrence) return "feed_dup_$link"
    return "feed_$link"
}

/**
 * 首页列表项键换回入口键：「查看更多」两类项键就是入口键，资讯卡 `feed_<链接>` 换回链接。
 * 重复出现的那一张和 AI 搜索分段里的卡不登记，入口归第一次出现的那一张。
 */
internal fun homeEntryAnchorKeyForLazyKey(lazyKey: Any): String? {
    val key = lazyKey as? String ?: return null
    return when {
        key.startsWith("heap_more_") || key == com.xmankevin.lightspot.ui.screens.AI_SEARCH_MORE_ANCHOR -> key
        key.startsWith("feed_dup_") -> null
        key.startsWith("feed_http") -> key.removePrefix("feed_")
        else -> null
    }
}

/**
 * 首页资讯卡片按列表顺序的 Lazy key + 封面，key 与 [homeFeedLazyKeysForMotion] 的卡片项逐一对应。
 * 搜索态 AI 结果块（同一 item 内最多 3 张）随所在 item 一起组合，不单列。
 */
internal fun homeFeedCoverPrefetchEntries(
    searchMode: Boolean,
    aiListActive: Boolean,
    ordinarySections: List<Pair<String, List<FeedItem>>>,
    heaps: List<HomeTopicVisibleHeap>,
): List<FeedCoverPrefetchEntry> = buildList {
    if (searchMode) {
        ordinarySections.forEach { (label, items) ->
            if (isAiSearchSectionLabel(label)) return@forEach
            addAll(feedCoverPrefetchEntries(items) { homeFeedCardLazyKey(it.link, searchMode = true, sectionLabel = label) })
        }
        return@buildList
    }
    if (aiListActive) {
        val seenLinks = HashSet<String>()
        heaps.forEach { heap ->
            if (heap.isAnomaly) return@forEach
            heap.previewArticles().forEach { article ->
                val key = homeFeedCardLazyKey(
                    link = article.item.link,
                    searchMode = false,
                    duplicateOccurrence = !seenLinks.add(article.item.link),
                )
                add(FeedCoverPrefetchEntry(key, httpCoverUrlOrNull(feedItemPrimaryCoverUrl(article.item))))
            }
        }
    } else {
        ordinarySections.forEach { (_, items) ->
            addAll(feedCoverPrefetchEntries(items) { homeFeedCardLazyKey(it.link, searchMode = false) })
        }
    }
}

/** 异常组标题上的篇数：证据链上目前还在的卡片（含外部链接）。筛选后的组已经只剩筛中的卡。 */
internal fun HomeTopicVisibleHeap.evidenceChainDisplayCount(nowMillis: Long): Int =
    if (showsAnomalyEvidenceChain()) evidenceChainCardMotionKeys(nowMillis).size else articles.size

/** 与证据链卡片同一顺序。可见的那些才是列表项。 */
internal fun HomeTopicVisibleHeap.evidenceChainCardMotionKeys(nowMillis: Long): List<String> {
    if (!showsAnomalyEvidenceChain()) return emptyList()
    return evidenceChainNodes(
        evidence = anomalyEvidence,
        timeline = anomalyTimeline,
        nowMillis = nowMillis,
        groupTitle = title,
        members = articles.toEvidenceChainMembers(),
    ).map { evidenceChainCardMotionKey(heapId, it.key) }
}

/** 展开时全部上屏，收起时只留前三张（不含折叠按钮）。给列表外时间轴登记用。 */
internal fun HomeTopicVisibleHeap.visibleEvidenceCardKeys(
    nowMillis: Long,
    expanded: Boolean,
): List<String> {
    val cards = evidenceChainCardMotionKeys(nowMillis)
    if (cards.isEmpty()) return emptyList()
    return if (expanded) cards else cards.take(EvidenceChainPreviewCount)
}

/** 首页 / 专题列表外 [EvidenceChainLineHost] 的登记：每条异常链至少两张卡才画线。 */
internal fun homeEvidenceLineChains(
    heaps: List<HomeTopicVisibleHeap>,
    nowMillis: Long,
    expandedHeapIds: Set<String>,
): List<com.xmankevin.lightspot.ui.unified.EvidenceChainLineRegistration> =
    heaps.mapNotNull { heap ->
        if (!heap.showsAnomalyEvidenceChain()) return@mapNotNull null
        val keys = heap.visibleEvidenceCardKeys(
            nowMillis = nowMillis,
            expanded = heap.heapId in expandedHeapIds,
        )
        if (keys.size < 2) return@mapNotNull null
        com.xmankevin.lightspot.ui.unified.EvidenceChainLineRegistration(
            heapId = heap.heapId,
            keys = keys,
        )
    }

/** 证据链这一帧的时间锚点与时间轴登记；时间锚点只随组变化，展开收起不改它。 */
@Immutable
internal data class HomeEvidenceFrame(
    val nowMillis: Long,
    val lineChains: List<com.xmankevin.lightspot.ui.unified.EvidenceChainLineRegistration>,
)

@Composable
internal fun rememberHomeEvidenceFrame(
    heaps: List<HomeTopicVisibleHeap>,
    expandedHeapIds: Set<String>,
): HomeEvidenceFrame {
    val nowMillis = remember(heaps) { System.currentTimeMillis() }
    return remember(heaps, nowMillis, expandedHeapIds) {
        HomeEvidenceFrame(nowMillis, homeEvidenceLineChains(heaps, nowMillis, expandedHeapIds))
    }
}

/** 组标题在列表里的下标：证据链按当前展开状态占位。 */
internal fun homeAiHeapHeaderLazyIndexWithEvidence(
    heaps: List<HomeTopicVisibleHeap>,
    heapId: String,
    nowMillis: Long,
    expandedHeapIds: Set<String>,
): Int = homeAiHeapHeaderLazyIndex(heaps = heaps, heapId = heapId) { heap ->
    heap.visibleEvidenceLazyKeys(nowMillis = nowMillis, expanded = heap.heapId in expandedHeapIds).size
}

/** 展开时全部上屏，收起时只留前三张。超过三张再加折叠按钮这一项。 */
internal fun HomeTopicVisibleHeap.visibleEvidenceLazyKeys(
    nowMillis: Long,
    expanded: Boolean,
): List<String> {
    val shown = visibleEvidenceCardKeys(nowMillis, expanded)
    if (shown.isEmpty()) return emptyList()
    val total = evidenceChainCardMotionKeys(nowMillis).size
    return if (total > EvidenceChainPreviewCount) shown + "anomaly_fold_$heapId" else shown
}

internal fun homeFeedLazyKeysForMotion(
    searchMode: Boolean,
    aiListActive: Boolean,
    showHeapEmpty: Boolean,
    ordinarySections: List<Pair<String, List<FeedItem>>>,
    heaps: List<HomeTopicVisibleHeap>,
    showSearchAiSlot: Boolean = false,
    showSearchEmpty: Boolean = false,
    evidenceNowMillis: Long = 0L,
    expandedEvidenceHeapIds: Set<String> = emptySet(),
): List<String> = buildList {
    if (searchMode) {
        if (showSearchAiSlot) add("search_ai_slot")
        if (showSearchEmpty) add("search_empty")
        ordinarySections.forEach { (label, items) ->
            if (isAiSearchSectionLabel(label)) return@forEach
            add("header_$label")
            items.forEach { add(homeFeedCardLazyKey(it.link, searchMode = true, sectionLabel = label)) }
        }
        return@buildList
    }
    add("summary_section")
    if (aiListActive) {
        if (showHeapEmpty) add("heap_empty")
        val seenLinks = HashSet<String>()
        heaps.forEachIndexed { heapIndex, heap ->
            if (heapIndex > 0) add("spacer_heap_${heap.heapId}")
            add("header_heap_${heap.heapId}")
            if (heap.showsAnomalyEvidenceChain()) {
                addAll(
                    heap.visibleEvidenceLazyKeys(
                        nowMillis = evidenceNowMillis,
                        expanded = heap.heapId in expandedEvidenceHeapIds,
                    ),
                )
            }
            if (!heap.isAnomaly) {
                heap.previewArticles().forEach { article ->
                    add(
                        homeFeedCardLazyKey(
                            link = article.item.link,
                            searchMode = false,
                            duplicateOccurrence = !seenLinks.add(article.item.link),
                        ),
                    )
                }
                if (heap.shouldShowMoreCard()) add("heap_more_${heap.heapId}")
            }
        }
    } else if (ordinarySections.none { it.second.isNotEmpty() }) {
        add("filter_empty")
    } else {
        ordinarySections.forEach { (label, items) ->
            add("header_$label")
            items.forEach { add(homeFeedCardLazyKey(it.link, searchMode = false)) }
        }
    }
}
