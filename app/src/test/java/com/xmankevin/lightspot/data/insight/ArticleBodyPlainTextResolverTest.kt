package com.xmankevin.lightspot.data.insight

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
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.insight.article.ArticleBodySourceKind
import com.xmankevin.lightspot.data.insight.article.MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT
import com.xmankevin.lightspot.data.insight.article.resolveArticleBodyPlainText
@RunWith(RobolectricTestRunner::class)
class ArticleBodyPlainTextResolverTest {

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
    fun resolveArticleBodyPlainText_rssWhenNoBlock() = runBlocking {
        val repo = feedRepository()
        val item = FeedItem(
            title = "标题",
            link = "https://example.com/rss-only-${System.nanoTime()}",
            description = "RSS 摘要正文",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
        )
        val result = resolveArticleBodyPlainText(item, repo, unlimited = true)
        assertEquals(ArticleBodySourceKind.RSS, result.sourceKind)
        assertTrue(result.bodyPlainText.contains("RSS 摘要正文"))
    }

    @Test
    fun resolveArticleBodyPlainText_blockFullWhenCached() = runBlocking {
        val repo = feedRepository()
        val link = "https://example.com/block-full-${System.nanoTime()}"
        val longBody = "正文".repeat(200)
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan(longBody)),
                ),
            ),
        )
        repo.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(blockJson = blockJson, isFullTextVersion = true),
        )
        val item = FeedItem(
            title = "标题",
            link = link,
            description = "短 RSS",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
        )
        val result = resolveArticleBodyPlainText(item, repo, unlimited = true)
        assertEquals(ArticleBodySourceKind.BLOCK_FULL, result.sourceKind)
        assertTrue(result.bodyPlainText.length >= MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT)
        assertTrue(result.bodyPlainText.contains("正文"))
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
