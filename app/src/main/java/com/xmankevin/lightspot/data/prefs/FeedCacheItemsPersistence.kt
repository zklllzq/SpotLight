package com.xmankevin.lightspot.data.prefs

import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/**
 * 将资讯列表裁剪为适合写入 Preferences 单键 JSON 的形态，避免 JSON 序列化时分配过大导致 OOM。
 */
internal object FeedCacheItemsPersistence {
    private const val TAG = "FeedCacheItemsPersistence"

    /** Preferences 单键 JSON 条数上限（超出则丢弃最旧非保留项）。 */
    const val MAX_FEED_ITEMS_IN_PREFERENCES: Int = 2200

    private const val MAX_FEED_DESCRIPTION_CHARS: Int = 4000

    /**
     * 写入 Preferences 单键 JSON 前对 `descriptionHtml` 的长度上限。
     * 钛媒体等站点文章页为前端渲染，[com.xmankevin.lightspot.data.article.WebScraper] 无法取到正文，
     * 全文依赖 RSS 的 `content:encoded` / description；过小（如 8K）会在长文中句内截断。
     * 128K 字符量级在「2200 条 × 少数长文」下仍可接受；若仍 OOM 可再改为按条数抽样截断。
     */
    internal const val MAX_FEED_DESCRIPTION_HTML_CHARS: Int = 131_072
    private const val MAX_FEED_IMAGE_URLS: Int = 16

    /**
     * 全列表序列化前的字符量预算（各字段长度之和）。
     * 2200 条 × 128K HTML 在堆上仍可能触发 JSON 巨型分配；超预算则丢弃最旧非保留项。
     */
    internal const val MAX_ESTIMATED_PAYLOAD_CHARS: Int = 24_000_000

    /** 供 [FeedCacheDataStore] 写入前打 log，Release 可观测。 */
    fun estimatedTotalCharWeight(items: List<FeedItem>): Int = items.sumOf { it.estimatedCharWeight() }

    private fun parsePubDateMs(s: String): Long = parsePubDateForLabel(s)

    private fun FeedItem.estimatedCharWeight(): Int =
        link.length + title.length + description.length + (descriptionHtml?.length ?: 0) +
            source.length + pubDate.length + imageUrls.sumOf { it.length }

    private fun FeedItem.clampedForPreferences(): FeedItem {
        val desc = if (description.length <= MAX_FEED_DESCRIPTION_CHARS) {
            description
        } else {
            description.take(MAX_FEED_DESCRIPTION_CHARS)
        }
        val html = descriptionHtml?.let { h ->
            if (h.length <= MAX_FEED_DESCRIPTION_HTML_CHARS) h
            else h.take(MAX_FEED_DESCRIPTION_HTML_CHARS)
        }
        val urls = if (imageUrls.size <= MAX_FEED_IMAGE_URLS) imageUrls else imageUrls.take(MAX_FEED_IMAGE_URLS)
        return copy(description = desc, descriptionHtml = html, imageUrls = urls)
    }

    /**
     * 截断大字段后按日期排序；若超过 [MAX_FEED_ITEMS_IN_PREFERENCES]，保留全部 [retentionLinks] 命中项
     * （若过多则只保留其中最新的若干），再按时间从新到旧补足剩余槽位。
     */
    fun prepareForPreferences(
        items: List<FeedItem>,
        retentionLinks: Set<String>,
    ): List<FeedItem> {
        val withoutNiStubs = items.filter { !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
        if (withoutNiStubs.size < items.size) {
            Log.w(TAG, "prepareForPreferences: stripped ${items.size - withoutNiStubs.size} NI stub items")
        }
        val clamped = withoutNiStubs.map { it.clampedForPreferences() }
        val sorted = clamped.sortedByDescending { parsePubDateMs(it.pubDate) }
        if (sorted.size <= MAX_FEED_ITEMS_IN_PREFERENCES) {
            return trimToPayloadBudget(sorted, retentionLinks)
        }

        val pinned = sorted.filter { it.link in retentionLinks }
        val unpinned = sorted.filter { it.link !in retentionLinks }

        if (pinned.size >= MAX_FEED_ITEMS_IN_PREFERENCES) {
            val keptPins = pinned.sortedByDescending { parsePubDateMs(it.pubDate) }
                .take(MAX_FEED_ITEMS_IN_PREFERENCES)
            if (pinned.size > MAX_FEED_ITEMS_IN_PREFERENCES) {
                Log.w(
                    TAG,
                    "prepareForPreferences: retentionLinks hit ${pinned.size} items, keeping newest $MAX_FEED_ITEMS_IN_PREFERENCES",
                )
            }
            return trimToPayloadBudget(keptPins, retentionLinks)
        }

        val restSlots = MAX_FEED_ITEMS_IN_PREFERENCES - pinned.size
        val merged = pinned + unpinned.take(restSlots)
        return trimToPayloadBudget(merged.sortedByDescending { parsePubDateMs(it.pubDate) }, retentionLinks)
    }

    private fun trimToPayloadBudget(items: List<FeedItem>, retentionLinks: Set<String>): List<FeedItem> {
        if (items.isEmpty() || estimatedTotalCharWeight(items) <= MAX_ESTIMATED_PAYLOAD_CHARS) {
            return items
        }
        val sorted = items.sortedByDescending { parsePubDateMs(it.pubDate) }
        val pinned = sorted.filter { it.link in retentionLinks }
        var unpinned = sorted.filter { it.link !in retentionLinks }.toMutableList()
        var merged = pinned + unpinned
        while (estimatedTotalCharWeight(merged) > MAX_ESTIMATED_PAYLOAD_CHARS && unpinned.isNotEmpty()) {
            unpinned.removeAt(unpinned.lastIndex)
            merged = pinned + unpinned
        }
        if (estimatedTotalCharWeight(merged) > MAX_ESTIMATED_PAYLOAD_CHARS) {
            Log.w(
                TAG,
                "trimToPayloadBudget: still over budget after dropping unpinned " +
                    "(count=${merged.size} estChars=${estimatedTotalCharWeight(merged)} pinned=${pinned.size})",
            )
        } else if (merged.size < items.size) {
            Log.w(
                TAG,
                "trimToPayloadBudget: dropped ${items.size - merged.size} oldest unpinned items " +
                    "(estChars ${estimatedTotalCharWeight(items)} -> ${estimatedTotalCharWeight(merged)})",
            )
        }
        return merged.sortedByDescending { parsePubDateMs(it.pubDate) }
    }
}
