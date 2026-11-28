package com.xmankevin.lightspot.data.source

import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshot
/**
 * 当 [FeedCacheDataStore] 主列表丢失时，从详情快照 / 正文块等侧缓存重建收藏 [FeedItem]。
 */
internal object FavoriteFeedItemRecovery {
    private const val TAG = "FavoriteFeedRecovery"
    private const val FALLBACK_PUB_DATE = "Thu, 01 Jan 1970 00:00:00 +0000"

    fun buildFeedItem(
        link: String,
        snapshot: ArticleDetailSnapshot?,
        block: ArticleBlockCacheEntry?,
    ): FeedItem? {
        if (snapshot == null && block == null) return null
        val title = snapshot?.title?.takeIf { it.isNotBlank() }
            ?: link
        val source = snapshot?.source?.takeIf { it.isNotBlank() } ?: "收藏"
        val pubDate = snapshot?.pubDate?.takeIf { it.isNotBlank() } ?: FALLBACK_PUB_DATE
        val descriptionHtml = block?.rawContentBackup?.takeIf { it.isNotBlank() }
        val description = snapshot?.favoriteOneLine?.takeIf { it.isNotBlank() }
            ?: descriptionHtml?.take(500)?.trim()?.takeIf { it.isNotBlank() }
            ?: title
        Log.i(TAG, "rebuilt link=$link titleLen=${title.length} htmlLen=${descriptionHtml?.length ?: 0}")
        return FeedItem(
            title = title,
            link = link,
            description = description,
            pubDate = pubDate,
            source = source,
            descriptionHtml = descriptionHtml,
        )
    }
}
