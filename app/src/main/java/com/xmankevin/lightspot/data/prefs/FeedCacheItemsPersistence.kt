package com.xmankevin.lightspot.data.prefs

import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import com.xmankevin.lightspot.util.time.parsePubDateForLabel

/**
 * 资讯写入前整理：去掉不感兴趣占位，再按发布时间从新到旧排。
 * 收藏长期保留、未收藏按 7 天清理，都不在这里按条数或体积裁掉。
 */
internal object FeedCacheItemsPersistence {
    private const val TAG = "FeedCacheItemsPersistence"

    /**
     * 文章正文备份截断上限。资讯列表写入不再用这个长度裁 HTML。
     * 备份长度到上限说明被截过，后半篇没了，只能重抓。
     */
    internal const val MAX_FEED_DESCRIPTION_HTML_CHARS: Int = 131_072

    /** 供 [FeedCacheDataStore] 写入前打 log，Release 可观测。 */
    fun estimatedTotalCharWeight(items: List<FeedItem>): Int = items.sumOf { it.estimatedCharWeight() }

    private fun parsePubDateMs(s: String): Long = parsePubDateForLabel(s)

    private fun FeedItem.estimatedCharWeight(): Int =
        link.length + title.length + description.length + (descriptionHtml?.length ?: 0) +
            source.length + pubDate.length + imageUrls.sumOf { it.length }

    /**
     * 去掉不感兴趣占位后按日期排序。不再截断单条字段，也不再按条数或字符量丢掉资讯。
     */
    fun prepareForSave(items: List<FeedItem>): List<FeedItem> {
        val withoutNiStubs = items.filter { !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
        if (withoutNiStubs.size < items.size) {
            Log.w(TAG, "prepareForSave: stripped ${items.size - withoutNiStubs.size} NI stub items")
        }
        return withoutNiStubs.sortedByDescending { parsePubDateMs(it.pubDate) }
    }
}
