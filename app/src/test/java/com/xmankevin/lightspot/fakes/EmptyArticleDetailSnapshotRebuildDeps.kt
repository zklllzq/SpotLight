package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
/** 空快照重建依赖：后续阶段单测默认不碰磁盘。 */
class EmptyArticleDetailSnapshotRebuildDeps : ArticleDetailSnapshotRebuildDeps {
    override fun isUiPerformanceProtected(): Boolean = false

    override suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? = null

    override suspend fun getCachedFeedItems(): List<FeedItem> = emptyList()

    override suspend fun getFeedItemForLink(link: String): FeedItem? = null

    override suspend fun getTranslationCache(link: String): TranslationCacheEntry? = null

    override suspend fun getShowOriginal(link: String): Boolean? = null

    override suspend fun getFavoriteLinks(): Set<String> = emptySet()

    override suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry? = null

    override suspend fun getPodcastByArticleLink(link: String): PodcastEntry? = null

    override suspend fun isNativeArticleEnabled(): Boolean = false
}
