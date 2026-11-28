package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.DefaultArticleDetailSnapshotRebuildDeps
@RunWith(RobolectricTestRunner::class)
class DefaultArticleDetailSnapshotRebuildDepsTest {

    @Test
    fun `deps reads block translation and metadata from backing stores`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val suffix = System.nanoTime().toString()
        val link = "https://example.com/contract-$suffix"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("contract")),
                ),
            ),
        )
        val block = ArticleBlockCacheEntry(
            blockJson = blockJson,
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            isFullTextVersion = true,
        )
        val feedItem = FeedItem(
            title = "Contract Title",
            link = link,
            description = "desc",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "Source",
        )
        val feedCache = FeedCacheDataStore(ctx, ListSqlStore(ctx))
        val showOriginal = ShowOriginalDataStore(ctx, ListSqlStore(ctx))
        val favorites = FavoritesDataStore(ctx, ListSqlStore(ctx))
        val favoriteAutoSummary = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx))
        val podcast = PodcastDataStore(ctx, ListSqlStore(ctx))
        val nativeArticle = NativeArticleDataStore(ctx)

        feedCache.saveItems(listOf(feedItem))
        feedCache.saveTranslationCache(
            link = link,
            translatedTitle = "标题",
            translatedBody = "正文",
            generatedAt = 1234L,
        )
        feedCache.saveArticleBlockCache(link, block)
        showOriginal.setShowOriginal(link, true)
        favorites.addFavorite(link)
        favoriteAutoSummary.set(
            link = link,
            entry = FavoriteAutoSummaryEntry(
                oneLineSummary = "one-line",
                tags = listOf("tag-1", "tag-2"),
                generatedAt = 2000L,
            ),
        )
        podcast.save(
            PodcastEntry(
                id = "pod-$suffix",
                type = PodcastType.ARTICLE,
                style = PodcastStyle.SINGLE_NARRATE,
                title = "Podcast",
                articleLink = link,
                status = PodcastStatus.SUCCESS,
                createdAt = 3000L,
            ),
        )
        nativeArticle.setNativeArticleEnabled(false)

        val deps = DefaultArticleDetailSnapshotRebuildDeps(
            feedCacheStore = feedCache,
            showOriginalDataStore = showOriginal,
            favoritesDataStore = favorites,
            favoriteAutoSummaryDataStore = favoriteAutoSummary,
            podcastDataStore = podcast,
            nativeArticleDataStore = nativeArticle,
            uiPerformanceProtected = { false },
        )

        assertFalse(deps.isUiPerformanceProtected())
        val blockRead = deps.getArticleBlockCache(link)
        assertEquals(block.blockVersion, blockRead?.blockVersion)
        assertEquals(block.isFullTextVersion, blockRead?.isFullTextVersion)
        assertTrue(blockRead?.blockJson?.contains("contract") == true)
        assertEquals("正文", deps.getTranslationCache(link)?.translatedBody)
        assertEquals(true, deps.getShowOriginal(link))
        assertTrue(link in deps.getFavoriteLinks())
        assertEquals("one-line", deps.getFavoriteAutoSummary(link)?.oneLineSummary)
        assertEquals(PodcastStatus.SUCCESS, deps.getPodcastByArticleLink(link)?.status)
        assertFalse(deps.isNativeArticleEnabled())
        assertTrue(deps.getCachedFeedItems().any { it.link == link })
        // B4：按 link 单条回查（不整包解析）应命中同一条目
        assertEquals("Contract Title", deps.getFeedItemForLink(link)?.title)
    }
}
