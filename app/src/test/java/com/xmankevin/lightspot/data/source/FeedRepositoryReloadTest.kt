package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshot
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
@RunWith(RobolectricTestRunner::class)
class FeedRepositoryReloadTest {

    @After
    fun tearDown() {
        FeedRepository.rssFeedFetcherForTest = null
    }

    private fun repository(): FeedRepository {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val snapshotRepo = com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository(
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
    fun mergeFromRssRefresh_prefersFreshMetadata() {
        val current = FeedItem(
            title = "旧标题",
            link = "https://example.com/item-merge",
            description = "旧摘要",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "IT之家",
            descriptionHtml = "<p>旧 html</p>",
        )
        val fresh = current.copy(
            title = "新标题",
            description = "新摘要",
            descriptionHtml = "<p>新 html</p>",
            imageUrl = "https://cdn.example.com/new-cover.jpg",
        )
        val merged = FeedFetchMergePolicy.mergeFromRssRefresh(current, fresh)
        assertEquals("新标题", merged.title)
        assertEquals("新摘要", merged.description)
        assertEquals("<p>新 html</p>", merged.descriptionHtml)
        assertEquals("https://cdn.example.com/new-cover.jpg", merged.imageUrl)
        assertEquals(current.pubDate, merged.pubDate)
    }

    @Test
    fun mergeFromRssRefresh_updatesPubDateWhenContentRefreshed() {
        val current = FeedItem(
            title = "旧标题",
            link = "https://example.com/item-pubdate",
            description = "旧摘要",
            pubDate = "Sat, 05 Sep 2026 12:05:28 +0800",
            source = "钛媒体",
        )
        val fresh = current.copy(
            title = "新标题",
            pubDate = "Sat, 05 Sep 2026 16:42:00 +0800",
        )
        val merged = FeedFetchMergePolicy.mergeFromRssRefresh(current, fresh)
        assertEquals("Sat, 05 Sep 2026 16:42:00 +0800", merged.pubDate)
    }

    @Test
    fun mergeFromRssRefresh_keepsPubDateWhenOnlyClockChanges() {
        val current = FeedItem(
            title = "同一标题",
            link = "https://example.com/item-clock",
            description = "同一摘要",
            pubDate = "Sat, 05 Sep 2026 12:05:28 +0800",
            source = "钛媒体",
        )
        val fresh = current.copy(pubDate = "Sat, 05 Sep 2026 18:05:00 +0800")
        val merged = FeedFetchMergePolicy.mergeFromRssRefresh(current, fresh)
        assertEquals("Sat, 05 Sep 2026 12:05:28 +0800", merged.pubDate)
    }

    @Test
    fun mergeFromRssRefresh_keepsCurrentWhenFreshFieldBlank() {
        val current = FeedItem(
            title = "保留标题",
            link = "https://example.com/item-keep",
            description = "保留摘要",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "IT之家",
            imageUrl = "https://cdn.example.com/old.jpg",
        )
        val fresh = current.copy(title = "", description = "", imageUrl = null)
        val merged = FeedFetchMergePolicy.mergeFromRssRefresh(current, fresh)
        assertEquals("保留标题", merged.title)
        assertEquals("保留摘要", merged.description)
        assertEquals("https://cdn.example.com/old.jpg", merged.imageUrl)
    }

    @Test
    fun clearArticleAssociatedCaches_removesBlockAndTranslation() = runBlocking {
        val repo = repository()
        val link = "https://example.com/clear-${System.nanoTime()}"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("正文")),
                ),
            ),
        )
        repo.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(
                blockJson = blockJson,
                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                isFullTextVersion = true,
            ),
        )
        repo.saveTranslationCache(link, "译题", "译文", generatedAt = 1L)

        repo.clearArticleAssociatedCaches(link)

        assertNull(repo.getArticleBlockCache(link))
        assertNull(repo.getTranslationCache(link))
    }

    @Test
    fun deleteTranslationCache_stripsSnapshotTranslationKeepsBlocks() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val snapshotRepo = ArticleDetailSnapshotRepository(
            ctx,
            LightSpotJsonEngine.shared,
            EmptyArticleDetailSnapshotRebuildDeps,
            scope,
        )
        val repo = FeedRepository(
            FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            FavoritesDataStore(ctx, ListSqlStore(ctx)),
            RssSourceDataStore(ctx, ListSqlStore(ctx)),
            snapshotRepo,
        )
        val link = "https://example.com/delete-trans-${System.nanoTime()}"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("正文")),
                ),
            ),
        )
        repo.saveTranslationCache(link, "译题", "译文", generatedAt = 1L)
        snapshotRepo.writeSnapshot(
            ArticleDetailSnapshot(
                link = link,
                title = "T",
                source = "S",
                pubDate = null,
                blockJson = blockJson,
                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                isFullTextVersion = true,
                translatedTitle = "译题",
                translatedBody = "译文",
                translationGeneratedAt = 1L,
                hasTranslation = true,
                showOriginal = false,
                snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION,
                updatedAt = 1L,
            ),
        )

        repo.deleteTranslationCache(link)

        assertNull(repo.getTranslationCache(link))
        val snap = snapshotRepo.read(link)
        assertEquals("", snap?.translatedBody)
        assertEquals(false, snap?.hasTranslation)
        assertTrue(snap?.blockJson?.isNotBlank() == true)
    }

    @Test
    fun refreshFeedItemFromRss_usesMockFetcherWithoutNetwork() = runBlocking {
        val repo = repository()
        val link = "https://www.ithome.com/mock-${System.nanoTime()}"
        val current = FeedItem(
            title = "旧标题",
            link = link,
            description = "旧",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "IT之家",
        )
        repo.mergeFeedItemsToCache(listOf(current))

        FeedRepository.rssFeedFetcherForTest = { _ ->
            listOf(
                current.copy(
                    title = "RSS 刷新标题",
                    descriptionHtml = "<p>RSS HTML</p>",
                ),
            )
        }

        val refreshed = repo.refreshFeedItemFromRss(current)
        assertEquals("RSS 刷新标题", refreshed.title)
        assertEquals("<p>RSS HTML</p>", refreshed.descriptionHtml)

        val cached = repo.getCachedItemByLink(link)
        assertEquals("RSS 刷新标题", cached?.title)
        assertTrue(cached?.descriptionHtml?.contains("RSS HTML") == true)
    }

    @Test
    fun fetchAndMerge_keepsFirstIngestedPubDateWhenRssLaterChanges() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cache = FeedCacheDataStore(ctx, ListSqlStore(ctx))
        val link = "https://example.com/clock-only"
        val firstSeen = 1_788_586_917_109L
        val firstPub = "Sat, 05 Sep 2026 12:05:28 +0800"
        val first = FeedItem(
            title = "同一标题",
            link = link,
            description = "d",
            pubDate = firstPub,
            source = "钛媒体",
            firstSeenAt = firstSeen,
        )
        cache.saveItems(listOf(first))
        FeedRepository.rssFeedFetcherForTest = { src ->
            if (src.name == "钛媒体") {
                listOf(first.copy(pubDate = "Sat, 05 Sep 2026 18:05:00 +0800", firstSeenAt = 0L))
            } else {
                emptyList()
            }
        }
        val repo = repository()
        val merged = repo.fetchAndMergeFeedRound().items
        val got = merged.single { it.link == link }
        assertEquals(firstPub, got.pubDate)
        assertEquals(firstSeen, got.firstSeenAt)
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
