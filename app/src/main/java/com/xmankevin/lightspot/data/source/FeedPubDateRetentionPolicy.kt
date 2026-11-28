package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy

/**
 * 同一 link：标题 / 摘要 / HTML 正文有刷新时，[FeedItem.pubDate] 跟这次 RSS；
 * 只有钟点变、内容没变时，不覆盖已入库时间。
 *
 * 资讯列表里的旧条目不带 HTML，HTML 是否变了按已存指纹比（[existingHtmlFingerprint]，没存过为 null）。
 */
object FeedPubDateRetentionPolicy {

    fun htmlRefreshed(incoming: FeedItem, existingHtmlFingerprint: Long?): Boolean {
        val html = FeedDescriptionHtmlPolicy.of(incoming) ?: return false
        return existingHtmlFingerprint == null || FeedDescriptionHtmlPolicy.fingerprint(html) != existingHtmlFingerprint
    }

    fun contentRefreshed(existing: FeedItem, incoming: FeedItem, existingHtmlFingerprint: Long?): Boolean {
        if (incoming.title.isNotBlank() && incoming.title != existing.title) return true
        if (incoming.description.isNotBlank() && incoming.description != existing.description) return true
        return htmlRefreshed(incoming, existingHtmlFingerprint)
    }

    fun retainedPubDate(existing: FeedItem, incoming: FeedItem, existingHtmlFingerprint: Long?): String {
        if (existing.pubDate.isBlank()) return incoming.pubDate
        if (contentRefreshed(existing, incoming, existingHtmlFingerprint)) {
            return incoming.pubDate.ifBlank { existing.pubDate }
        }
        return existing.pubDate
    }
}
