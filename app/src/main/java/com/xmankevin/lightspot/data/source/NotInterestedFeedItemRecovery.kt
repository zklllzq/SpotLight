package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import java.net.URI

/**
 * 不感兴趣预向量化：在 feed 主列表与侧缓存均不可用时，构造可 encode 的最小 [FeedItem]。
 * 此类 **link-only 存根不得进入主 feed 缓存**（仅 [NotInterestedFeedItemSnapshotStore]）。
 */
internal object NotInterestedFeedItemRecovery {
    const val PLACEHOLDER_PUB_DATE = "Thu, 01 Jan 1970 00:00:00 +0000"
    const val PLACEHOLDER_SOURCE = "不感兴趣"

    /** NI 回填脏数据：无实质正文、不得出现在主 feed 列表 / 选择资讯等消费侧。 */
    fun isPlaceholderFeedItem(item: FeedItem): Boolean {
        if (item.source == PLACEHOLDER_SOURCE || item.pubDate == PLACEHOLDER_PUB_DATE) return true
        return isContentlessLinkOnlyStub(item)
    }

    private fun isContentlessLinkOnlyStub(item: FeedItem): Boolean {
        if (item.source != PLACEHOLDER_SOURCE && item.pubDate != PLACEHOLDER_PUB_DATE) return false
        if (!item.descriptionHtml.isNullOrBlank()) return false
        if (!item.imageUrl.isNullOrBlank() || item.imageUrls.isNotEmpty()) return false
        val title = item.title.trim()
        val desc = item.description.trim()
        if (title.isEmpty() || desc != title) return false
        if (title.contains(' ') || title.length > 120) return false
        return title == linkTitleFromUrl(item.link)
    }

    fun buildLinkOnlyFeedItem(link: String): FeedItem {
        val title = linkTitleFromUrl(link)
        return FeedItem(
            title = title,
            link = link,
            description = title,
            pubDate = PLACEHOLDER_PUB_DATE,
            source = PLACEHOLDER_SOURCE,
        )
    }

    private fun linkTitleFromUrl(link: String): String {
        if (link.isBlank()) return link
        return runCatching {
            val uri = URI(link)
            val path = uri.path?.trim('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            path ?: link
        }.getOrDefault(link)
    }
}
