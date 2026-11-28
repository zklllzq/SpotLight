package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.insight.article.resolveArticlePagePlainBodyForInsightThreshold
import com.xmankevin.lightspot.data.insight.article.shouldRunInsightLlmForArticlePagePlainBody
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
@RunWith(RobolectricTestRunner::class)
class ArticleInsightArticlePagePlainBodyTest {

    @Test
    fun cachedShortBlocks_ignoreLongDescriptionHtml_forThreshold() = runBlocking {
        val repo = feedRepository()
        val link = "https://example.com/page-short-${System.nanoTime()}"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("短文".repeat(80))),
                ),
            ),
        )
        repo.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(
                blockJson = blockJson,
                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                isFullTextVersion = false,
                contentSource = "rss_summary",
            ),
        )
        val item = FeedItem(
            title = "标题",
            link = link,
            description = "列表短摘要",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
            descriptionHtml = "<p>" + "长".repeat(4000) + "</p>",
        )
        val plain = resolveArticlePagePlainBodyForInsightThreshold(item, repo)
        assertFalse(shouldRunInsightLlmForArticlePagePlainBody(plain))
    }

    @Test
    fun cachedBlocks_withUnsupportedRaw_useVisiblePlainTextOnly() = runBlocking {
        val repo = feedRepository()
        val link = "https://example.com/unsupported-${System.nanoTime()}"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("可见正文。"))),
                ArticleBlock.UnsupportedBlock(raw = "x".repeat(8000), reason = "test"),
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
        val item = FeedItem(
            title = "标题",
            link = link,
            description = "短",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
        )
        val plain = resolveArticlePagePlainBodyForInsightThreshold(item, repo)
        assertTrue(plain.length < ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD)
        assertFalse(shouldRunInsightLlmForArticlePagePlainBody(plain))
    }

    @Test
    fun cachedLongProse_meetsThreshold() = runBlocking {
        val repo = feedRepository()
        val link = "https://example.com/page-long-${System.nanoTime()}"
        val blockJson = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("文".repeat(5000))),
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
        val item = FeedItem(
            title = "标题",
            link = link,
            description = "短",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            source = "源",
        )
        val plain = resolveArticlePagePlainBodyForInsightThreshold(item, repo)
        assertTrue(shouldRunInsightLlmForArticlePagePlainBody(plain))
    }

    private fun feedRepository(): FeedRepository {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val snapshotRepo = ArticleDetailSnapshotRepository(
            ctx,
            LightSpotJsonEngine.shared,
            InsightArticlePagePlainBodyTestDeps,
            scope,
        )
        return FeedRepository(
            FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            FavoritesDataStore(ctx, ListSqlStore(ctx)),
            RssSourceDataStore(ctx, ListSqlStore(ctx)),
            snapshotRepo,
        )
    }
}

private object InsightArticlePagePlainBodyTestDeps : ArticleDetailSnapshotRebuildDeps {
    override fun isUiPerformanceProtected(): Boolean = false
    override suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? = null
    override suspend fun getCachedFeedItems(): List<FeedItem> = emptyList()
    override suspend fun getFeedItemForLink(link: String): FeedItem? = null
    override suspend fun getTranslationCache(link: String): com.xmankevin.lightspot.data.prefs.TranslationCacheEntry? = null
    override suspend fun getShowOriginal(link: String): Boolean? = null
    override suspend fun getFavoriteLinks(): Set<String> = emptySet()
    override suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry? = null
    override suspend fun getPodcastByArticleLink(link: String): com.xmankevin.lightspot.data.prefs.PodcastEntry? = null
    override suspend fun isNativeArticleEnabled(): Boolean = false
}
