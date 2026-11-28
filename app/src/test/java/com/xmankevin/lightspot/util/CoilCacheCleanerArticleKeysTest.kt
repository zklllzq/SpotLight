package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys

import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner
@RunWith(RobolectricTestRunner::class)
class CoilCacheCleanerArticleKeysTest {

    private fun feedRepository(): FeedRepository {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val snapshotRepo = ArticleDetailSnapshotRepository(
            ctx,
            LightSpotJsonEngine.shared,
            EmptyArticleDetailSnapshotRebuildDeps,
            scope,
        )
        return FeedRepository(
            FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            FavoritesDataStore(ctx, ListSqlStore(ctx)),
            RssSourceDataStore(ctx, ListSqlStore(ctx)),
            snapshotRepo,
        )
    }

    @Test
    fun collectCoilCacheKeysForArticle_includesCoverMediaAndBodyImage() {
        val link = "https://example.com/article-${System.nanoTime()}"
        val item = FeedItem(
            title = "标题",
            link = link,
            description = "desc",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
            imageUrl = "https://cdn.example.com/cover.jpg",
            imageUrls = listOf("https://cdn.example.com/inline.png"),
        )
        val blocks = listOf(
            ArticleBlock.ImageBlock(url = "https://cdn.example.com/body.jpg"),
        )
        val keys = CoilCacheCleaner.collectCoilCacheKeysForArticle(item, blocks, feedRepository())

        assertTrue(keys.contains(FeedCoverImageCacheKeys.forHttpCoverUrl("https://cdn.example.com/cover.jpg")))
        assertTrue(keys.contains("media_${link}_https://cdn.example.com/inline.png"))
        assertTrue(keys.contains(ArticleImageCacheKeys.full("https://cdn.example.com/body.jpg")))
        assertTrue(keys.contains(ArticleImageCacheKeys.preview("https://cdn.example.com/body.jpg", 1080)))
    }
}

private object EmptyArticleDetailSnapshotRebuildDeps : ArticleDetailSnapshotRebuildDeps {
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
