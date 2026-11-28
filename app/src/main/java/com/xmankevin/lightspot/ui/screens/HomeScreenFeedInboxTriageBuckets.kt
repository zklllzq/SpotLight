package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback

/**
 * 首页 AI 分流候选：**近 24 小时内**、**未读**、且尚未标记为「已分流」的条目，按时间从新到旧排序。
 * 发布时间使用 [parsePubDateForLabelWithFallback]（与预向量化一致）：解析失败时按 [nowMs] 计，避免 36氪 等非常规 pubDate 被整批排除。
 * [maxForLlm] 最多取前若干条参与分流（按时间从新到旧）；默认 [Int.MAX_VALUE] 表示**不截断**，即近 24h 内全部未读且未分流候选均参与。
 */
internal fun buildInboxTriageCandidates(
    items: List<FeedItem>,
    readLinks: Set<String>,
    triageDoneLinks: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
    window24hMs: Long = 24L * 60L * 60L * 1000L,
    maxForLlm: Int = Int.MAX_VALUE,
): List<FeedItem> {
    if (items.isEmpty()) return emptyList()
    val pubMap = buildMap(capacity = items.size) {
        items.forEach { put(it.link, parsePubDateForLabelWithFallback(it.pubDate, nowMs)) }
    }
    val sorted = items.sortedByDescending { pubMap[it.link] ?: 0L }
    val filtered = sorted.filter { item ->
        val link = item.link
        if (link in readLinks) return@filter false
        if (link in triageDoneLinks) return@filter false
        val t = pubMap[link] ?: return@filter false
        nowMs - t in 0..window24hMs
    }
    return if (maxForLlm >= filtered.size) filtered else filtered.take(maxForLlm)
}

/** 与 [buildInboxTriageCandidates] 相同：近 24h 内、未读（[readLinks] 外）；发布时间用 [parsePubDateForLabelWithFallback] 与分流候选一致。 */
internal fun passesInboxTriage24hUnreadWindow(
    item: FeedItem,
    readLinks: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
    window24hMs: Long = 24L * 60L * 60L * 1000L,
): Boolean {
    if (item.link in readLinks) return false
    val t = parsePubDateForLabelWithFallback(item.pubDate, nowMs)
    return nowMs - t in 0..window24hMs
}

/**
 * 与 [buildInboxTriageCandidates] 相同时间窗，用于从三组列表里筛掉已读或已超过 24h 的残留，避免角标与「近 24h 未读」脱节。
 */
internal fun filterInboxTriageBucketItemsStillUnread24h(
    items: List<FeedItem>,
    readLinks: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
    window24hMs: Long = 24L * 60L * 60L * 1000L,
): List<FeedItem> {
    if (items.isEmpty()) return emptyList()
    return items.filter { passesInboxTriage24hUnreadWindow(it, readLinks, nowMs, window24hMs) }
}

/**
 * AI 分流「稍后阅读」分组展示列表：与 [ReadLaterDataStore] 中「稍后阅读」标记合并，但**口径必须与 [buildInboxTriageCandidates] 一致**。
 *
 * - 仅包含**当前信息流 [feedItems] 中可解析发布时间**且满足 [passesInboxTriage24hUnreadWindow] 的条目；不在信息流中、或发布时间不在近 24h、或已读的，均不显示（含手动加入稍后阅读但文章已超 24h 窗的）。
 * - 有 AI 分流结果时：AI「稍后阅读」分组先经 [filterInboxTriageBucketItemsStillUnread24h]，再并入「读稍后」存储中有同 link 且仍满足 24h 未读、且尚未被 AI 分流结果覆盖的手动条目。
 * - 无 AI 结果回退时：仅展示存储中仍满足上述 24h 未读且能在 [feedItems] 解析到正文的条目。
 * - 已归档条目不展示。
 */
internal fun mergeAiLaterBucketWithReadLaterStore(
    hasTriageResult: Boolean,
    aiLaterRaw: List<FeedItem>,
    readLaterEntries: Map<String, ReadLaterEntry>,
    feedItems: List<FeedItem>,
    mergedReadLinks: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
): List<FeedItem> {
    val kLater = InboxTriageBucketsResult.BUCKET_LATER
    fun isLaterBucketEntry(e: ReadLaterEntry): Boolean {
        val b = e.bucket.trim()
        return b == kLater || b == "稍后读"
    }
    val feedByLink = feedItems.associateBy { it.link }

    /** 手动稍后阅读：必须能在信息流中定位到 [FeedItem]，否则无法核对发布时间，不纳入 AI 分流「稍后阅读」分组 */
    fun manualLaterFeedInWindow(entry: ReadLaterEntry): FeedItem? {
        if (entry.archived) return null
        if (!isLaterBucketEntry(entry)) return null
        val feed = feedByLink[entry.link] ?: return null
        if (!passesInboxTriage24hUnreadWindow(feed, mergedReadLinks, nowMs)) return null
        return feed
    }

    val fromStoreInWindow = readLaterEntries.values.mapNotNull { manualLaterFeedInWindow(it) }
    if (!hasTriageResult) {
        return sortReadLaterMergedFeedItemsForDisplay(
            fromStoreInWindow.distinctBy { it.link },
            readLaterEntries,
            nowMs,
        )
    }
    val aiFiltered = filterInboxTriageBucketItemsStillUnread24h(aiLaterRaw, mergedReadLinks, nowMs)
    val aiLinks = aiFiltered.map { it.link }.toSet()
    val manualOnly = fromStoreInWindow.filter { it.link !in aiLinks }
    val merged = (aiFiltered + manualOnly)
        .distinctBy { it.link }
        .filter { readLaterEntries[it.link]?.archived != true }
    return sortReadLaterMergedFeedItemsForDisplay(merged, readLaterEntries, nowMs)
}

/** 稍后阅读合并列表：按资讯发布时间新→旧。 */
private fun sortReadLaterMergedFeedItemsForDisplay(
    items: List<FeedItem>,
    readLaterEntries: Map<String, ReadLaterEntry>,
    anchorNowMs: Long,
): List<FeedItem> {
    if (items.size <= 1) return items
    return items.sortedWith(
        compareByDescending<FeedItem> { readLaterMergedFeedItemSortKey(it, readLaterEntries, anchorNowMs) }
            .thenBy { it.link },
    )
}

/**
 * 将本轮分流结果合并进上一版卡片展示：本轮处理过的 link 先从旧三组结果中剔除，再写入本轮分流结果。
 * 避免再次点「生成」时若本轮只跑了一批新资讯，却用本轮 acc 整体替换导致「之前已分流的条目从卡片上消失」。
 */
internal fun mergeInboxTriageDisplayBuckets(
    previous: Map<String, List<FeedItem>>?,
    runNow: List<FeedItem>,
    runLater: List<FeedItem>,
    runSkip: List<FeedItem>,
    processedLinks: Set<String>,
    feedItems: List<FeedItem>,
): Map<String, List<FeedItem>> {
    val feedByLink = feedItems.associateBy { it.link }
    val feedOrderByLink = feedItems.mapIndexed { index, item -> item.link to index }.toMap()
    fun resolve(item: FeedItem): FeedItem? = feedByLink[item.link]
    fun reorder(items: List<FeedItem>): List<FeedItem> =
        items
            .mapNotNull(::resolve)
            .distinctBy { it.link }
            .sortedWith(
                compareBy<FeedItem> { feedOrderByLink[it.link] ?: Int.MAX_VALUE }
                    .thenBy { it.link }
            )
    val kNow = InboxTriageBucketsResult.BUCKET_NOW
    val kLater = InboxTriageBucketsResult.BUCKET_LATER
    val kSkip = InboxTriageBucketsResult.BUCKET_SKIP
    val remNow = previous?.get(kNow).orEmpty().filter { it.link !in processedLinks }
    val remLater = previous?.get(kLater).orEmpty().filter { it.link !in processedLinks }
    val remSkip = previous?.get(kSkip).orEmpty().filter { it.link !in processedLinks }
    return mapOf(
        kNow to reorder(remNow + runNow),
        kLater to reorder(remLater + runLater),
        kSkip to reorder(remSkip + runSkip),
    )
}

/** 冷启动从快照恢复时，用当前信息流中的条目替换同 link，缺失时保留快照内 [FeedItem]。 */
internal fun resolveInboxTriageBucketsFromFeed(
    buckets: Map<String, List<FeedItem>>,
    feedItems: List<FeedItem>,
): Map<String, List<FeedItem>> {
    val feedByLink = feedItems.associateBy { it.link }
    return buckets.mapValues { (_, items) ->
        items.mapNotNull { item -> feedByLink[item.link] }
    }
}
