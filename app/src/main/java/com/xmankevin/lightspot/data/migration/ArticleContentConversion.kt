package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence

/**
 * 正文块纯转换。批处理生命周期由 [com.xmankevin.lightspot.core.migration.MigrationStep] 独占。
 */
object ArticleContentConversion {
    fun toCacheEntry(item: FeedItem): ArticleBlockCacheEntry? {
        val html = item.descriptionHtml ?: return null
        if (html.isBlank()) return null
        val result = ArticleContentNormalizer.normalizeFromHtml(html, item.link)
        if (result.blocks.isEmpty()) return null
        val statusStr = when (result.status) {
            com.xmankevin.lightspot.data.parser.NormalizeStatus.SUCCESS -> "SUCCESS"
            com.xmankevin.lightspot.data.parser.NormalizeStatus.PARTIAL -> "PARTIAL"
            com.xmankevin.lightspot.data.parser.NormalizeStatus.FAILED -> "FAILED"
        }
        return ArticleBlockCacheEntry(
            blockJson = ArticleBlockJson.toJson(result.blocks),
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            normalizeStatus = statusStr,
            normalizeErrorCode = result.errorCode,
            migratedAt = System.currentTimeMillis(),
            rawContentBackup = html.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
        )
    }
}
