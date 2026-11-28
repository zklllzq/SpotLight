package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
@RunWith(RobolectricTestRunner::class)
class FeedRepositoryFetchMergeConcurrencyTest {

    @After
    fun tearDown() {
        FeedRepository.rssFeedFetcherForTest = null
    }

    @Test
    fun concurrentFetchAndMerge_joinsOneFlight_sameCommittedList() = runBlocking {
        val repo = repository()
        val fetchCalls = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        FeedRepository.rssFeedFetcherForTest = { src ->
            fetchCalls.incrementAndGet()
            gate.await()
            if (src.name == "IT之家") {
                listOf(
                    FeedItem(
                        title = "new",
                        link = "https://example.com/new-ithome-concurrency",
                        description = "",
                        pubDate = com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate(
                            System.currentTimeMillis() - 60L * 60 * 1000,
                        ),
                        source = src.name,
                    ),
                )
            } else {
                emptyList()
            }
        }
        val first = async { repo.fetchAndMergeFeeds() }
        yieldUntil("fetcher started") { fetchCalls.get() >= 1 }
        val second = async { repo.fetchAndMergeFeeds() }
        delay(50)
        gate.complete(Unit)
        val a = first.await()
        val b = second.await()
        assertEquals(a.map { it.link }.toSet(), b.map { it.link }.toSet())
        assertTrue(a.any { it.link == "https://example.com/new-ithome-concurrency" })
        assertEquals(FeedSources.FIXED_SOURCES.size, fetchCalls.get())
    }

    private suspend fun yieldUntil(label: String, predicate: () -> Boolean) {
        repeat(50) {
            if (predicate()) return
            delay(20)
        }
        assertTrue("yieldUntil timed out: $label", predicate())
    }

    private fun repository(): FeedRepository {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val snapshotRepo = ArticleDetailSnapshotRepository(
            ctx,
            LightSpotJsonEngine.shared,
            ConcurrencyTestSnapshotDeps,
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

private object ConcurrencyTestSnapshotDeps : ArticleDetailSnapshotRebuildDeps {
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
