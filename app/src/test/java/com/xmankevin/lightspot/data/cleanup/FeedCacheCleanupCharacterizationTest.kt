package com.xmankevin.lightspot.data.cleanup

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.prevec.PreVecSchedulerHost
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.fakes.EmptyArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.fakes.FakeImageCacheRepository
import com.xmankevin.lightspot.fakes.FakeVectorStore
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * [FeedCacheCleanupOrchestrator.cancelThenClear] 特征化：Robolectric 真实 DataStore + 真实 [FeedRepository]，
 * 只把取消宿主 / 预向量化调度器 / 图片仓库 / 向量库换成 fake。
 *
 * 现网语义是**整体清空**（清单见 [FeedCacheCleanupPolicy.clearTargets]）：收藏、已读、不感兴趣、向量、分流、稍后读、
 * 画像、速览、图片缓存全部清掉，仅 RSS 订阅源保留；不存在「收藏保留 / 按过期删」的部分清理。
 */
@RunWith(RobolectricTestRunner::class)
class FeedCacheCleanupCharacterizationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val rfc1123 = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)

    private lateinit var feedCache: FeedCacheDataStore
    private lateinit var favorites: FavoritesDataStore
    private lateinit var readLinks: ReadLinksDataStore
    private lateinit var notInterested: NotInterestedDataStore
    private lateinit var vectorizedLinks: VectorizedLinksDataStore
    private lateinit var selectedSources: SelectedSourceFilterDataStore
    private lateinit var rssSources: RssSourceDataStore
    private lateinit var feedRepository: FeedRepository
    private lateinit var niPending: NotInterestedVectorPendingDataStore
    private val mainVectorStore = FakeVectorStore()
    private val niVectorStore = FakeVectorStore()
    private val imageCache = FakeImageCacheRepository()
    private val preVecScheduler = mockk<PreVecScheduler>(relaxed = true)

    private var cancelInsightCalls = 0
    private var cancelInsightFailure: Throwable? = null
    private var warmupCleared = 0
    private var filtersResetMarked = 0
    private var preVecInitialized = true

    private var previousCleanupRuntime: FeedCacheCleanupRuntime? = null
    private var previousPreVecStores: PreVecSchedulerHost? = null

    private fun recentItem(name: String, source: String = "源A"): FeedItem = FeedItem(
        title = "标题-$name",
        link = "https://lightspot.test/cleanup/$name",
        description = "描述-$name",
        pubDate = rfc1123.format(Date(System.currentTimeMillis() - 60L * 60L * 1000L)),
        source = source,
    )

    @Before
    fun setUp() = runBlocking {
        feedCache = FeedCacheDataStore(context, ListSqlStore(context))
        favorites = FavoritesDataStore(context, ListSqlStore(context))
        readLinks = ReadLinksDataStore(context, ListSqlStore(context))
        notInterested = NotInterestedDataStore(context, ListSqlStore(context))
        vectorizedLinks = VectorizedLinksDataStore(context, ListSqlStore(context))
        selectedSources = SelectedSourceFilterDataStore(context)
        rssSources = RssSourceDataStore(context, ListSqlStore(context))
        niPending = NotInterestedVectorPendingDataStore(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        feedRepository = FeedRepository(
            feedCache,
            favorites,
            rssSources,
            ArticleDetailSnapshotRepository(context, LightSpotJsonEngine.shared, EmptyArticleDetailSnapshotRebuildDeps(), scope),
        )

        previousCleanupRuntime = FeedCacheCleanupGraph.runtime
        FeedCacheCleanupGraph.runtime = FeedCacheCleanupRuntime(
            stores = FeedCacheCleanupStores(
                feedRepository = feedRepository,
                favoritesDataStore = favorites,
                favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(context, ListSqlStore(context)),
                readLinksDataStore = readLinks,
                inboxTriageDataStore = InboxTriageDataStore(context, ListSqlStore(context)),
                readLaterDataStore = ReadLaterDataStore(context, ListSqlStore(context)),
                aiUserProfileDataStore = AiUserProfileDataStore(context),
                notInterestedDataStore = notInterested,
                articleInsightDataStore = ArticleInsightDataStore(context),
                vectorStore = mainVectorStore,
                vectorizedLinksDataStore = vectorizedLinks,
                imageCacheRepository = imageCache,
                selectedSourceFilterDataStore = selectedSources,
            ),
            requestCancelAiInsightBatchFromCleanup = {
                cancelInsightCalls++
                cancelInsightFailure?.let { throw it }
            },
            isPreVecSchedulerInitialized = { preVecInitialized },
            preVecSchedulerProvider = { preVecScheduler },
            clearFeedCacheWarmupAfterCleanup = { warmupCleared++ },
            markHomeFeedFiltersResetAfterCleanup = { filtersResetMarked++ },
        )
        // NotInterestedVectorRepository.clearAllVectors 经 PreVecGraph.stores 读 NI 向量库与待整理标记
        previousPreVecStores = PreVecGraph.stores
        PreVecGraph.stores = PreVecSchedulerHost(
            feedRepository = feedRepository,
            favoritesDataStore = favorites,
            vectorizedLinksDataStore = vectorizedLinks,
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(context, ListSqlStore(context)),
            notInterestedDataStore = notInterested,
            notInterestedVectorStore = niVectorStore,
            notInterestedVectorPendingDataStore = niPending,
            notInterestedFeedItemSnapshotStore = mockk<NotInterestedFeedItemSnapshotStore>(relaxed = true),
            vectorStore = mainVectorStore,
            rssSourceDataStore = rssSources,
            aiUserProfileDataStore = AiUserProfileDataStore(context),
            llmTaskRouter = mockk<LlmTaskRouter>(relaxed = true),
            onDeviceLlmManager = mockk<OnDeviceLlmManager>(relaxed = true),
            onDeviceLlmDataStore = mockk<OnDeviceLlmDataStore>(relaxed = true),
            semanticSearchHelper = mockk<SemanticSearchHelper>(relaxed = true),
        )
    }

    @After
    fun tearDown() {
        FeedCacheCleanupGraph.runtime = previousCleanupRuntime
        PreVecGraph.stores = previousPreVecStores
    }

    /** 收藏 a、已读 b、不感兴趣 c、向量 a/b、筛选源 A、RSS 源一条。 */
    private suspend fun seed(): List<FeedItem> {
        val items = listOf(recentItem("a"), recentItem("b"), recentItem("c", source = "源B"))
        feedCache.saveItems(items)
        favorites.setFavoriteLinks(setOf(items[0].link))
        readLinks.addRead(items[1].link)
        notInterested.add(items[2].link)
        vectorizedLinks.addVectorized(setOf(items[0].link, items[1].link))
        mainVectorStore.seed(items[0].link, items[1].link)
        niVectorStore.seed(items[2].link)
        niPending.setPendingConsolidation(true)
        selectedSources.setSelectedSources(setOf("源A"))
        rssSources.addSource("https://lightspot.test/rss.xml", "测试订阅源")
        imageCache.set("https://lightspot.test/cover.jpg", "base64")
        feedRepository.setLastRefreshCompletedAt(System.currentTimeMillis())
        return items
    }

    @Test
    fun cancelThenClear_wipesFavoritesReadsVectorsAndFeed_butKeepsRssSources() = runBlocking {
        val items = seed()
        val sourcesBefore = rssSources.getSources()
        assertTrue(feedRepository.getCachedOnly().map { it.link }.containsAll(items.map { it.link }))
        assertTrue(favorites.getFavoriteLinks().contains(items[0].link))

        FeedCacheCleanupOrchestrator.cancelThenClear(context)

        // 资讯列表与阅读记录：整体清空（含收藏，不做「收藏保留」）
        assertTrue(feedRepository.getCachedOnly().isEmpty())
        assertTrue("收藏项随清理一并清空", favorites.getFavoriteLinks().isEmpty())
        assertTrue(readLinks.getReadLinksWithTimestamps().isEmpty())
        assertTrue(notInterested.getNotInterestedLinks().isEmpty())
        assertTrue(vectorizedLinks.getVectorizedLinks().isEmpty())
        assertEquals(1, mainVectorStore.clearCalls)
        assertTrue(mainVectorStore.ids().isEmpty())
        assertEquals("不感兴趣向量副本一并清空", 1, niVectorStore.clearCalls)
        assertFalse(niPending.getPendingConsolidation())
        assertEquals(1, imageCache.clearCalls)
        assertTrue(imageCache.listCachedUrls().isEmpty())

        // 刷新态：时间戳归零 + 标记「清理后待手动刷新」+ 预热快照清掉
        assertEquals(0L, feedRepository.getLastRefreshCompletedAt())
        assertTrue(feedRepository.getPendingManualRefreshAfterCleanup())
        assertEquals(1, warmupCleared)

        // 成功后复位首页筛选
        assertTrue(selectedSources.getSelectedSources().isEmpty())
        assertEquals(1, filtersResetMarked)

        // 订阅源保留（retainTargets）；getSources 在未清空时含 FIXED_SOURCES，只断言自定义 URL 仍在
        assertTrue(
            "自定义 RSS 源须保留",
            rssSources.getSources().any { it.url == "https://lightspot.test/rss.xml" },
        )
        assertTrue(items.isNotEmpty())
    }

    @Test
    fun cancelThenClear_emitsProgressInFixedOrder_andCancelsInFlightWorkFirst() = runBlocking {
        seed()
        val progress = mutableListOf<Pair<String, Float>>()

        FeedCacheCleanupOrchestrator.cancelThenClear(context) { label, fraction -> progress += label to fraction }

        assertEquals(
            listOf(
                "停止进行中的任务" to 0.05f,
                "清理正文与侧缓存" to 0.15f,
                "清空资讯列表" to 0.30f,
                "清空收藏与已读" to 0.45f,
                "清空分流与稍后读" to 0.60f,
                "清空习惯与不感兴趣" to 0.72f,
                "清空向量与图片缓存" to 0.88f,
                "复位资讯筛选" to 0.96f,
                "清理完成" to 1f,
            ),
            progress,
        )
        assertEquals("先取消 AI 速览批", 1, cancelInsightCalls)
        verify(exactly = 1) { preVecScheduler.cancelActiveBatch() }
    }

    @Test
    fun cancelThenClear_cancelHookFailure_isSwallowed_andSchedulerSkippedWhenUninitialized() = runBlocking {
        seed()
        cancelInsightFailure = IllegalStateException("cancel hook boom")
        preVecInitialized = false

        FeedCacheCleanupOrchestrator.cancelThenClear(context)

        assertEquals(1, cancelInsightCalls)
        verify(exactly = 0) { preVecScheduler.cancelActiveBatch() }
        assertTrue("取消钩子失败不得中断清理", favorites.getFavoriteLinks().isEmpty())
        assertTrue(feedRepository.getCachedOnly().isEmpty())
    }

    @Test
    fun cancelThenClear_stepFailure_propagates_andLaterStepsNeverRun() = runBlocking {
        seed()
        imageCache.failOnClear = IllegalStateException("image cache boom")
        val progress = mutableListOf<String>()

        try {
            FeedCacheCleanupOrchestrator.cancelThenClear(context) { label, _ -> progress += label }
            fail("步骤失败必须向上抛出")
        } catch (e: IllegalStateException) {
            assertEquals("image cache boom", e.message)
        }

        // 中途停止：之前的步骤已生效，失败步骤之后的「复位资讯筛选 / 清理完成」不再进行
        assertEquals("清空向量与图片缓存", progress.last())
        assertFalse(progress.contains("复位资讯筛选"))
        assertFalse(progress.contains("清理完成"))
        assertTrue(favorites.getFavoriteLinks().isEmpty())
        assertTrue(feedRepository.getCachedOnly().isEmpty())
        assertEquals(1, mainVectorStore.clearCalls)
        assertEquals("失败步骤之后不得复位筛选", setOf("源A"), selectedSources.getSelectedSources())
        assertEquals(0, filtersResetMarked)
    }
}
