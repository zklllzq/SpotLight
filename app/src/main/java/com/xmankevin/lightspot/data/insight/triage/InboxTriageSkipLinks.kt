package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 当前 feed 内、AI 分流「可跳过」桶中的 link（与首页展示快照口径一致：仅保留仍在 feed 中的条目）。
 */
fun resolveInboxTriageSkipLinksForFeed(
    feedItems: List<FeedItem>,
    buckets: Map<String, List<FeedItem>>,
): Set<String> {
    if (feedItems.isEmpty() || buckets.isEmpty()) return emptySet()
    val feedByLink = feedItems.associateBy { it.link }
    return buckets[InboxTriageBucketsResult.BUCKET_SKIP]
        .orEmpty()
        .asSequence()
        .mapNotNull { item -> feedByLink[item.link]?.link }
        .toSet()
}

/** 将 [skipLinks] 限制在 [feedItems] 的 link 集合内。 */
fun filterTriageSkipLinksForFeed(
    feedItems: List<FeedItem>,
    skipLinks: Set<String>,
): Set<String> {
    if (skipLinks.isEmpty() || feedItems.isEmpty()) return emptySet()
    val currentLinks = feedItems.map { it.link }.toSet()
    return skipLinks.filterTo(mutableSetOf()) { it in currentLinks }
}
