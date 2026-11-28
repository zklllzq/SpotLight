package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys

import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner
/**
 * 验证 7 天 feed 裁剪判定（D 方案：正向逐文章删除）。
 * 通过 [CoilCacheCleaner.cleanOldImageCache] 回调捕获被删 URL，验证该删/该留的判定边界。
 */
@RunWith(RobolectricTestRunner::class)
class CoilCacheCleanerHttpUrlsKeepTest {

    private lateinit var feedRepository: FeedRepository
    private lateinit var feedCacheDataStore: FeedCacheDataStore
    private lateinit var context: android.content.Context

    private val coverUrl = "https://cdn.example.com/cover.jpg"
    private val gifUrl = "https://cdn.example.com/body.gif"
    private val oldPubDate = "Mon, 01 Jan 2020 00:00:00 GMT"

    // 必须相对当前时间生成：写死日期会在越过 maxAgeDays 后由「近期」变成「过期」，
    // 测试于是在某天毫无代码改动地自己变红（实测 2026-07-06 这个值在 8 月初到期）。
    private val recentPubDate: String = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("GMT") }
        .format(java.util.Date(System.currentTimeMillis() - java.util.concurrent.TimeUnit.DAYS.toMillis(1)))

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        feedCacheDataStore = FeedCacheDataStore(context, ListSqlStore(context))
        feedRepository = createFeedRepository(context, feedCacheDataStore)
    }

    @Test
    fun oldNonFavoriteItem_urlsDeleted() = runTest {
        val item = FeedItem(
            title = "旧文",
            link = "https://example.com/old-${System.nanoTime()}",
            description = "d",
            pubDate = oldPubDate,
            source = "源",
            imageUrl = coverUrl,
            imageUrls = listOf(gifUrl),
        )
        feedCacheDataStore.saveItems(listOf(item))

        val deleted = mutableSetOf<String>()
        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = emptySet(),
            maxAgeDays = 7,
            deleteRepositoryUrls = { urls -> deleted.addAll(urls) },
        )

        assertTrue(coverUrl in deleted)
        assertTrue(gifUrl in deleted)
    }

    @Test
    fun invalidPubDate_nonFavorite_urlsNotDeleted() = runTest {
        val item = FeedItem(
            title = "日期解析失败仍在列表",
            link = "https://example.com/invalid-date-${System.nanoTime()}",
            description = "d",
            pubDate = "not-a-date",
            source = "Ars Technica",
            imageUrl = coverUrl,
            imageUrls = listOf(gifUrl),
        )
        feedCacheDataStore.saveItems(listOf(item))

        val deleted = mutableSetOf<String>()
        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = emptySet(),
            maxAgeDays = 3,
            deleteRepositoryUrls = { urls -> deleted.addAll(urls) },
        )

        assertTrue(
            "与 FeedCachePrunePolicy 一致：pubDate 解析失败的条目仍在 feed，不得清封面/正文图",
            deleted.isEmpty(),
        )
    }

    @Test
    fun recentItem_urlsNotDeleted() = runTest {
        val item = FeedItem(
            title = "新文",
            link = "https://example.com/new-${System.nanoTime()}",
            description = "d",
            pubDate = recentPubDate,
            source = "源",
            imageUrl = coverUrl,
            imageUrls = emptyList(),
        )
        feedCacheDataStore.saveItems(listOf(item))

        val deleted = mutableSetOf<String>()
        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = emptySet(),
            maxAgeDays = 7,
            deleteRepositoryUrls = { urls -> deleted.addAll(urls) },
        )

        assertTrue("近期文章不应被删除", deleted.isEmpty())
    }

    @Test
    fun favoriteOldItem_urlsNotDeleted() = runTest {
        val link = "https://example.com/fav-old-${System.nanoTime()}"
        val item = FeedItem(
            title = "收藏旧文",
            link = link,
            description = "d",
            pubDate = oldPubDate,
            source = "源",
            imageUrl = coverUrl,
            imageUrls = emptyList(),
        )
        val bodyGif = "https://cdn.example.com/fav-body-${System.nanoTime()}.gif"
        val blocks = listOf(ArticleBlock.ImageBlock(url = bodyGif))
        feedCacheDataStore.saveItems(listOf(item), retentionLinks = setOf(link))
        feedRepository.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(blockJson = ArticleBlockJson.toJson(blocks)),
        )

        val deleted = mutableSetOf<String>()
        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = setOf(link),
            maxAgeDays = 7,
            deleteRepositoryUrls = { urls -> deleted.addAll(urls) },
        )

        assertTrue("收藏旧文 cover 不应被删除", coverUrl !in deleted)
        assertTrue("收藏旧文正文 GIF 不应被删除", bodyGif !in deleted)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun favoriteOldItem_bodyBlockUrlsCollectedByCollectHttpUrlsForArticle() = runTest {
        val link = "https://example.com/fav-collect-${System.nanoTime()}"
        val item = FeedItem(
            title = "收藏旧文",
            link = link,
            description = "d",
            pubDate = oldPubDate,
            source = "源",
            imageUrl = coverUrl,
            imageUrls = emptyList(),
        )
        val bodyGif = "https://cdn.example.com/fav-body-collect-${System.nanoTime()}.gif"
        val blocks = listOf(ArticleBlock.ImageBlock(url = bodyGif))
        feedCacheDataStore.saveItems(listOf(item), retentionLinks = setOf(link))
        feedRepository.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(blockJson = ArticleBlockJson.toJson(blocks)),
        )

        val urls = CoilCacheCleaner.collectHttpUrlsForArticle(item, blocks, feedRepository)

        assertTrue(coverUrl in urls)
        assertTrue(bodyGif in urls)
    }

    private fun createFeedRepository(
        context: android.content.Context,
        feedCache: FeedCacheDataStore,
    ): FeedRepository {
        val scope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined,
        )
        val snapshotRepo = ArticleDetailSnapshotRepository(
            context,
            LightSpotJsonEngine.shared,
            EmptyHttpUrlsKeepSnapshotDeps,
            scope,
        )
        return FeedRepository(
            feedCache,
            com.xmankevin.lightspot.data.prefs.FavoritesDataStore(context, ListSqlStore(context)),
            RssSourceDataStore(context, ListSqlStore(context)),
            snapshotRepo,
        )
    }
}

private object EmptyHttpUrlsKeepSnapshotDeps : ArticleDetailSnapshotRebuildDeps {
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
