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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
        val first = async { repo.fetchAndMergeFeedRound().items }
        yieldUntil("fetcher started") { fetchCalls.get() >= 1 }
        val second = async { repo.fetchAndMergeFeedRound().items }
        delay(50)
        gate.complete(Unit)
        val a = first.await()
        val b = second.await()
        assertEquals(a.map { it.link }.toSet(), b.map { it.link }.toSet())
        assertTrue(a.any { it.link == "https://example.com/new-ithome-concurrency" })
        assertEquals(FeedSources.FIXED_SOURCES.size, fetchCalls.get())
    }

    @Test
    fun roundTimeout_keepsFinishedSources_andCountsRestAsFailed() = runBlocking {
        FeedRepository.rssFeedFetcherForTest = { src ->
            if (src.name != "IT之家") awaitCancellation()
            listOf(
                FeedItem(
                    title = "done",
                    link = "https://example.com/done-before-timeout",
                    description = "",
                    pubDate = com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate(
                        System.currentTimeMillis() - 60L * 60 * 1000,
                    ),
                    source = src.name,
                ),
            )
        }
        // 只放得下一部分源同时拉：没排上的源也要在到点后记失败，不能把这一轮拖住。
        val round = withTimeout(20_000) { repository().fetchAndMergeFeedRound(roundTimeoutMs = 500L) }
        assertTrue(round.failedSourceCount > 0)
        assertEquals(FeedSources.FIXED_SOURCES.size, round.succeededSourceCount + round.failedSourceCount)
        assertEquals(
            round.succeededSourceCount == 1,
            round.items.any { it.link == "https://example.com/done-before-timeout" },
        )
    }

    @Test
    fun everySourceThrows_reportsAllFailed() = runBlocking {
        FeedRepository.rssFeedFetcherForTest = { throw java.io.IOException("offline") }
        val round = repository().fetchAndMergeFeedRound()
        assertTrue(round.allSourcesFailed)
        assertEquals(FeedSources.FIXED_SOURCES.size, round.failedSourceCount)
    }

    /** 服务器发完响应头就停住：取消必须立刻断开，不能等读超时。 */
    @Test
    fun awaitRead_cancelsWhileBodyIsStalled() = runBlocking {
        java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            val headersSent = CompletableDeferred<Unit>()
            val serverJob = launch(Dispatchers.IO) {
                server.accept().use { socket ->
                    socket.getInputStream().read()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\npart".toByteArray())
                        flush()
                    }
                    headersSent.complete(Unit)
                    // 客户端断开后读到结尾或抛异常，两种都算断开。
                    runCatching { socket.getInputStream().readBytes() }
                }
            }
            val client = okhttp3.OkHttpClient.Builder()
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val request = okhttp3.Request.Builder().url("http://127.0.0.1:${server.localPort}/").build()
            val read = async(Dispatchers.IO) { client.newCall(request).awaitRead { it.body.bytes() } }
            withTimeout(10_000) {
                headersSent.await()
                read.cancelAndJoin()
                serverJob.join()
            }
            assertTrue(read.isCancelled)
        }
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
