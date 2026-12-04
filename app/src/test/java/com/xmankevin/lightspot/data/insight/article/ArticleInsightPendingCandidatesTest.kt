package com.xmankevin.lightspot.data.insight.article

import android.app.Application
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [ArticleInsightRepository.listPendingInsightGenerationItems] 的候选筛选与「待全文回填」标记：
 * 只有因正文不足阈值而跳过的条目留标记；熔断、可复用、已入选的条目都要把旧标记清掉，
 * 否则正文缓存到达时会对它们白白重判一次。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ArticleInsightPendingCandidatesTest {

    private val insights = mutableMapOf<String, ArticleInsight>()
    private val readLinks = mutableSetOf<String>()
    private var quickReadDisabled = false

    private val store = mockk<ArticleInsightDataStore>().also { s ->
        coEvery { s.get(any()) } answers { insights[firstArg()] }
    }
    private val readLinksStore = mockk<ReadLinksDataStore>().also { s ->
        coEvery { s.getReadLinks() } answers { readLinks.toSet() }
    }
    private val router = mockk<LlmTaskRouter>().also { r ->
        coEvery { r.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ) } answers { quickReadDisabled }
    }
    private val feedRepository = mockk<FeedRepository>().also { f ->
        coEvery { f.getArticleBlockCache(any()) } returns null
        coEvery { f.descriptionHtmlOf(any()) } returns null
    }
    private val repository = ArticleInsightRepository(
        store = store,
        readLinksStore = readLinksStore,
        runtime = ArticleInsightRepositoryRuntime(
            llmTaskRouterProvider = { router },
            feedRepositoryProvider = { feedRepository },
            aiRunnersProvider = { mockk(relaxed = true) },
            topicClassificationDataStore = mockk(relaxed = true),
            favoritesDataStore = mockk(relaxed = true),
            favoriteAutoSummaryDataStore = mockk(relaxed = true),
            inboxTriageDataStore = mockk(relaxed = true),
        ),
    )

    private fun item(link: String, body: String, ageMs: Long = HOUR_MS): FeedItem = FeedItem(
        title = link,
        link = link,
        description = body,
        pubDate = "",
        source = "测试源",
        firstSeenAt = System.currentTimeMillis() - ageMs,
    )

    private fun list(vararg items: FeedItem): List<FeedItem> = runBlocking {
        repository.listPendingInsightGenerationItems(items.toList())
    }

    @Test
    fun `正文不足阈值的条目留待回填标记且不入选`() {
        val short = item(SHORT, "短正文")

        assertEquals(emptyList<FeedItem>(), list(short))
        assertEquals(setOf(SHORT), repository.linksAwaitingBodyBackfillSnapshot())
    }

    @Test
    fun `正文达到阈值的条目入选并清掉旧标记`() {
        list(item(LINK, "短正文"))
        assertEquals(setOf(LINK), repository.linksAwaitingBodyBackfillSnapshot())

        val pending = list(item(LINK, LONG_BODY))

        assertEquals(listOf(LINK), pending.map { it.link })
        assertTrue(repository.linksAwaitingBodyBackfillSnapshot().isEmpty())
    }

    @Test
    fun `可复用的已有速览直接跳过不读正文并清掉旧标记`() {
        list(item(LINK, "短正文"))
        assertEquals(setOf(LINK), repository.linksAwaitingBodyBackfillSnapshot())
        insights[LINK] = ArticleInsight(
            link = LINK,
            meta = InsightStatusMeta(insightInputKind = InsightInputKind.FULL_BODY),
        )

        val pending = list(item(LINK, "短正文"))

        assertEquals(emptyList<FeedItem>(), pending)
        assertTrue(repository.linksAwaitingBodyBackfillSnapshot().isEmpty())
        coVerify(exactly = 1) { feedRepository.getArticleBlockCache(LINK) }
    }

    @Test
    fun `熔断中的已有速览直接跳过不读正文并清掉旧标记`() {
        list(item(LINK, "短正文"))
        assertEquals(setOf(LINK), repository.linksAwaitingBodyBackfillSnapshot())
        insights[LINK] = ArticleInsight(
            link = LINK,
            meta = InsightStatusMeta(
                insightInputKind = InsightInputKind.RSS,
                recentFailureCount = 2,
                lastFailureAt = System.currentTimeMillis() - HOUR_MS,
            ),
        )

        val pending = list(item(LINK, LONG_BODY))

        assertEquals(emptyList<FeedItem>(), pending)
        assertTrue(repository.linksAwaitingBodyBackfillSnapshot().isEmpty())
        coVerify(exactly = 1) { feedRepository.getArticleBlockCache(LINK) }
    }

    @Test
    fun `已读与超过24小时的条目不入选也不留标记`() {
        readLinks += READ
        val read = item(READ, "短正文")
        val old = item(OLD, "短正文", ageMs = 3 * DAY_MS)

        assertEquals(emptyList<FeedItem>(), list(read, old))
        assertTrue(repository.linksAwaitingBodyBackfillSnapshot().isEmpty())
        coVerify(exactly = 0) { store.get(any()) }
    }

    @Test
    fun `关闭速览能力时不筛任何候选`() {
        quickReadDisabled = true

        assertEquals(emptyList<FeedItem>(), list(item(SHORT, "短正文"), item(LINK, LONG_BODY)))
        assertTrue(repository.linksAwaitingBodyBackfillSnapshot().isEmpty())
        coVerify(exactly = 0) { readLinksStore.getReadLinks() }
    }

    private companion object {
        const val HOUR_MS = 60L * 60L * 1000L
        const val DAY_MS = 24L * HOUR_MS
        const val LINK = "https://example.com/a"
        const val SHORT = "https://example.com/short"
        const val READ = "https://example.com/read"
        const val OLD = "https://example.com/old"
        val LONG_BODY = "字".repeat(6000)
    }
}
