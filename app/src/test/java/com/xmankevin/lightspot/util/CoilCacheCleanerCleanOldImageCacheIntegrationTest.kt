package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.image.ImageCacheCoordinator
import com.xmankevin.lightspot.data.image.ImageCachePruner
import com.xmankevin.lightspot.data.image.ImageCacheResolver
import com.xmankevin.lightspot.data.image.ImageCacheWriter
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.image.DataStoreImageCacheRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
 * 端到端：feed 收藏 + 正文 block → 正向逐文章删除（D 方案）→ Repository 真删 + 收藏保留。
 */
@RunWith(RobolectricTestRunner::class)
class CoilCacheCleanerCleanOldImageCacheIntegrationTest {

    private lateinit var context: Context
    private lateinit var feedRepository: FeedRepository
    private lateinit var feedCacheDataStore: FeedCacheDataStore
    private lateinit var favoritesDataStore: FavoritesDataStore
    private lateinit var imageRepository: DataStoreImageCacheRepository
    private lateinit var imageCoordinator: ImageCacheCoordinator

    private val oldPubDate = "Mon, 01 Jan 2020 00:00:00 GMT"

    private val favLink get() = "https://example.com/fav-${testId}"
    private val staleLink get() = "https://example.com/stale-${testId}"
    private val favCoverUrl get() = "https://cdn.example.com/fav-cover-${testId}.jpg"
    private val favBodyGifUrl get() = "https://cdn.example.com/fav-body-${testId}.gif"
    private val staleBodyGifUrl get() = "https://cdn.example.com/stale-body-${testId}.gif"

    private var testId: Long = 0L

    @Before
    fun setUp() {
        testId = System.nanoTime()
        context = ApplicationProvider.getApplicationContext()
        favoritesDataStore = FavoritesDataStore(context, ListSqlStore(context))
        feedCacheDataStore = FeedCacheDataStore(context, ListSqlStore(context))
        feedRepository = createFeedRepository(context, feedCacheDataStore)
        val imageDataStore = ImageCacheDataStore(context)
        imageRepository = DataStoreImageCacheRepository(imageDataStore)
        val pruner = ImageCachePruner(imageRepository)
        imageCoordinator = ImageCacheCoordinator(
            ImageCacheResolver(imageRepository),
            ImageCacheWriter(imageRepository),
            pruner,
        )
        runTest {
            imageRepository.clear()
        }
    }

    @Test
    fun collectCoilCacheKeysForArticleWithVideoCovers_favoriteBodyBlock_includesFullAndPreviewCoilKeys() = runTest {
        seedFeedWithFavoriteBodyBlockOnly()

        val favItem = feedRepository.getCachedOnly().first { it.link == favLink }
        val blocks = listOf(ArticleBlock.ImageBlock(url = favBodyGifUrl))
        val keys = CoilCacheCleaner.collectCoilCacheKeysForArticleWithVideoCovers(
            favItem,
            blocks,
            feedRepository,
        )

        assertTrue(FeedCoverImageCacheKeys.forHttpCoverUrl(favCoverUrl) in keys)
        assertTrue(ArticleImageCacheKeys.full(favBodyGifUrl) in keys)
        assertTrue(ArticleImageCacheKeys.preview(favBodyGifUrl, 1080) in keys)
        assertTrue(ArticleImageCacheKeys.preview(favBodyGifUrl, 1205) in keys)
    }

    @Test
    fun cleanOldImageCache_endToEnd_favoriteBodySurvives_staleRepositoryRemoved() = runTest {
        seedFeedWithFavoriteBodyBlockOnly()
        favoritesDataStore.addFavorite(favLink)

        imageRepository.set(favCoverUrl, "favCover")
        imageRepository.set(favBodyGifUrl, "R0lGO")
        imageRepository.set(staleBodyGifUrl, "stale")

        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = favoritesDataStore.getFavoriteLinks(),
            maxAgeDays = 7,
            deleteRepositoryUrls = { urls ->
                imageCoordinator.deleteUrls(urls)
            },
        )

        assertTrue(imageRepository.exists(favCoverUrl))
        assertTrue(imageRepository.exists(favBodyGifUrl))
        assertFalse(imageRepository.exists(staleBodyGifUrl))
        assertNull(imageRepository.get(staleBodyGifUrl))
    }

    @Test
    fun cleanOldImageCache_endToEnd_staleUrlsPassedToDeleteCallback() = runTest {
        seedFeedWithFavoriteBodyBlockOnly()
        favoritesDataStore.addFavorite(favLink)

        val deleted = mutableSetOf<String>()
        CoilCacheCleaner.cleanOldImageCache(
            context = context,
            feedRepository = feedRepository,
            favoriteLinks = favoritesDataStore.getFavoriteLinks(),
            maxAgeDays = 7,
            deleteRepositoryUrls = { urls -> deleted.addAll(urls) },
        )

        assertTrue(staleBodyGifUrl in deleted)
        assertFalse(favCoverUrl in deleted)
        assertFalse(favBodyGifUrl in deleted)
    }

    private suspend fun seedFeedWithFavoriteBodyBlockOnly() {
        val favItem = FeedItem(
            title = "收藏旧文",
            link = favLink,
            description = "d",
            pubDate = oldPubDate,
            source = "源",
            imageUrl = favCoverUrl,
            imageUrls = emptyList(),
        )
        val staleItem = FeedItem(
            title = "超龄非收藏",
            link = staleLink,
            description = "d",
            pubDate = oldPubDate,
            source = "源",
            imageUrl = null,
            imageUrls = emptyList(),
        )
        feedCacheDataStore.saveItems(listOf(favItem, staleItem), retentionLinks = setOf(favLink))

        val favBlocks = listOf(ArticleBlock.ImageBlock(url = favBodyGifUrl))
        feedRepository.saveArticleBlockCache(
            favLink,
            ArticleBlockCacheEntry(blockJson = ArticleBlockJson.toJson(favBlocks)),
        )
        val staleBlocks = listOf(ArticleBlock.ImageBlock(url = staleBodyGifUrl))
        feedRepository.saveArticleBlockCache(
            staleLink,
            ArticleBlockCacheEntry(blockJson = ArticleBlockJson.toJson(staleBlocks)),
        )
    }

    private fun createFeedRepository(context: Context, feedCache: FeedCacheDataStore): FeedRepository {
        val scope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined,
        )
        val snapshotRepo = ArticleDetailSnapshotRepository(
            context,
            LightSpotJsonEngine.shared,
            CleanOldImageCacheSnapshotDeps,
            scope,
        )
        return FeedRepository(
            feedCache,
            FavoritesDataStore(context, ListSqlStore(context)),
            RssSourceDataStore(context, ListSqlStore(context)),
            snapshotRepo,
        )
    }
}

private object CleanOldImageCacheSnapshotDeps : ArticleDetailSnapshotRebuildDeps {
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
