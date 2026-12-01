package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.update
import com.xmankevin.lightspot.data.article.ArticleSessionHost
import com.xmankevin.lightspot.data.article.ArticleSessionCoordinator
import com.xmankevin.lightspot.data.article.ArticleReloadUiMessages
import com.xmankevin.lightspot.data.article.reloadCurrentArticle

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import io.mockk.mockk
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.xmankevin.lightspot.fakes.asSessionWriter

@RunWith(RobolectricTestRunner::class)
class ArticleHelperReloadTest {

    private lateinit var helperScope: CoroutineScope

    @Before
    fun setUpScope() {
        helperScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDownScope() {
        helperScope.cancel()
    }

    private val link = "https://example.com/article-reload-vm"
    private val sampleItem = FeedItem(
        title = "旧标题",
        link = link,
        description = "摘要",
        pubDate = "Wed, 01 Apr 2026 10:00:00 +0800",
        source = "测试源",
    )
    private val sampleBlock = ArticleBlock.ParagraphBlock(
        spans = listOf(SpanSegment.TextSpan("正文")),
    )

    private class ReloadFixture(
        val state: MutableStateFlow<HomeUiState>,
        val session: MutableStateFlow<ArticleSessionUiState>,
    )

    private fun stateWithArticle(
        isArticleReloading: Boolean = false,
        favorite: Boolean = false,
        contentReloadGeneration: Int = 0,
    ): ReloadFixture = ReloadFixture(
        state = MutableStateFlow(
            HomeUiState(
                feed = FeedState(
                    items = listOf(sampleItem),
                    favoriteLinks = if (favorite) setOf(link) else emptySet(),
                ),
            ),
        ),
        session = MutableStateFlow(
            ArticleSessionUiState(
                article = ArticleState(
                    selectedArticle = sampleItem,
                    isArticleReloading = isArticleReloading,
                    preloadedBlocks = listOf(sampleBlock),
                    preloadedBlocksSettled = true,
                    contentReloadGeneration = contentReloadGeneration,
                ),
            ),
        ),
    )

    private fun feedRepository(): FeedRepository {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val snapshotRepo = ArticleDetailSnapshotRepository(
            ctx,
            LightSpotJsonEngine.shared,
            EmptyArticleDetailSnapshotRebuildDeps,
            helperScope,
        )
        return FeedRepository(
            FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            FavoritesDataStore(ctx, ListSqlStore(ctx)),
            RssSourceDataStore(ctx, ListSqlStore(ctx)),
            snapshotRepo,
        )
    }

    private fun createHelper(
        state: MutableStateFlow<HomeUiState>,
        session: MutableStateFlow<ArticleSessionUiState> = MutableStateFlow(ArticleSessionUiState()),
        reloadFromNetwork: suspend (FeedItem) -> FeedRepository.ArticleReloadOutcome,
        isNetworkAvailable: () -> Boolean = { true },
        summaryCapture: AtomicReference<Pair<String, Boolean>?> = AtomicReference(null),
    ): ArticleSessionCoordinator {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        return ArticleSessionCoordinator(
            host = stateHost(state),
            translatedDisplayCopy = UiTranslatedDisplayCopyResolver,
            searchState = MutableStateFlow(SearchState()),
            _session = session.asSessionWriter(),
            feedRepo = feedRepository(),
            onDeviceTaskQueue = OnDeviceTaskQueue(ctx),
            deepSeekDataStore = DeepSeekDataStore(ctx),
            readLinksDataStore = ReadLinksDataStore(ctx, ListSqlStore(ctx)),
            showOriginalDataStore = ShowOriginalDataStore(ctx, ListSqlStore(ctx)),
            showOriginalTitleInListDataStore = ShowOriginalTitleInListDataStore(ctx, ListSqlStore(ctx)),
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx)),
            searchHistoryDataStore = SearchHistoryDataStore(ctx, ListSqlStore(ctx)),
            checkBalanceAndSync = { true },
            runSilentAutoSummaryIfNeeded = { summaryLink, bypassCooldown ->
                summaryCapture.set(summaryLink to bypassCooldown)
                null
            },
            reloadArticleFromNetwork = reloadFromNetwork,
            isNetworkAvailable = isNetworkAvailable,
            nativeArticleDataStore = NativeArticleDataStore(ctx),
            articleDetailSnapshotRepository = ArticleDetailSnapshotRepository(
                ctx,
                LightSpotJsonEngine.shared,
                EmptyArticleDetailSnapshotRebuildDeps,
                helperScope,
            ),
            readLaterDataStore = ReadLaterDataStore(ctx, ListSqlStore(ctx)),
            articleContentEngine = mockk<ArticleContentEngine>(relaxed = true),
            appScope = helperScope,
            appContext = ctx,
            appendReadingFacts = { _, _ -> },
            setArticleOpenForPreVectorization = {},
        )
    }

    /** 测试宿主：与 [asArticleSessionHost] 同语义，直接落到 HomeUiState 流上，便于断言 toast / items。 */
    private fun stateHost(state: MutableStateFlow<HomeUiState>): ArticleSessionHost = object : ArticleSessionHost {
        override val favoriteLinks: Set<String> get() = state.value.feed.favoriteLinks
        override val readLinks: Set<String> get() = state.value.feed.readLinks
        override val feedItems: List<FeedItem> get() = state.value.feed.items
        override fun formattedTitle(link: String): String? = state.value.displayCopy.formattedTitles[link]
        override fun showToast(message: String?) {
            state.update { it.copy(toastMessage = message) }
        }
        override fun replaceFeedItem(link: String, item: FeedItem) {
            state.update { st -> st.copy(feed = st.feed.copy(items = st.feed.items.map { if (it.link == link) item else it })) }
        }
        override fun setUiPerformanceProtected(protected: Boolean) = Unit
        override fun resetHeavyContentGateMemory() = Unit
    }

    @Test
    fun reloadCurrentArticle_noSelectedArticle_returnsFalse() = runTest {
        val state = MutableStateFlow(HomeUiState())
        val reloadCalls = AtomicInteger(0)
        val helper = createHelper(
            state = state,
            reloadFromNetwork = { item ->
                reloadCalls.incrementAndGet()
                FeedRepository.ArticleReloadOutcome(item, listOf(sampleBlock), true)
            },
        )
        assertFalse(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertEquals(0, reloadCalls.get())
    }

    @Test
    fun reloadCurrentArticle_alreadyReloading_returnsFalse() = runTest {
        val fixture = stateWithArticle(isArticleReloading = true)
        val reloadCalls = AtomicInteger(0)
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                reloadCalls.incrementAndGet()
                FeedRepository.ArticleReloadOutcome(item, listOf(sampleBlock), true)
            },
        )
        assertFalse(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertEquals(0, reloadCalls.get())
    }

    @Test
    fun reloadCurrentArticle_offlinePreflight_showsToastWithoutReload() = runTest {
        val fixture = stateWithArticle(contentReloadGeneration = 2)
        val reloadCalled = AtomicBoolean(false)
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                reloadCalled.set(true)
                FeedRepository.ArticleReloadOutcome(item, listOf(sampleBlock), true)
            },
            isNetworkAvailable = { false },
        )
        assertFalse(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertFalse(reloadCalled.get())
        assertEquals(ArticleReloadUiMessages.offlinePreflightToast(), fixture.state.value.toastMessage)
        assertEquals(2, fixture.session.value.article.contentReloadGeneration)
        assertFalse(fixture.session.value.article.isArticleReloading)
    }

    @Test
    fun reloadCurrentArticle_success_updatesStateAndToast() = runTest {
        val fixture = stateWithArticle()
        val refreshed = sampleItem.copy(title = "新标题")
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                FeedRepository.ArticleReloadOutcome(
                    feedItem = refreshed,
                    blocks = listOf(sampleBlock),
                    isFullText = true,
                )
            },
        )
        assertTrue(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertEquals("新标题", fixture.session.value.article.selectedArticle?.title)
        assertEquals("新标题", fixture.state.value.feed.items.single().title)
        assertFalse(fixture.session.value.article.isArticleReloading)
        assertTrue(fixture.session.value.article.preloadedBlocksSettled)
        assertEquals(listOf(sampleBlock), fixture.session.value.article.preloadedBlocks)
        assertEquals(ArticleReloadUiMessages.SUCCESS, fixture.state.value.toastMessage)
        assertEquals(1, fixture.session.value.article.contentReloadGeneration)
    }

    @Test
    fun reloadCurrentArticle_success_favoritedWithBlocks_triggersSummary() = runTest {
        val fixture = stateWithArticle(favorite = true)
        val summaryCapture = AtomicReference<Pair<String, Boolean>?>(null)
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                FeedRepository.ArticleReloadOutcome(item, listOf(sampleBlock), true)
            },
            summaryCapture = summaryCapture,
        )
        assertTrue(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertEquals(link to true, summaryCapture.get())
    }

    @Test
    fun reloadCurrentArticle_emptyBlocks_showsRetryToast() = runTest {
        val fixture = stateWithArticle()
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                FeedRepository.ArticleReloadOutcome(item, emptyList(), false)
            },
        )
        assertTrue(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertNull(fixture.session.value.article.preloadedBlocks)
        assertTrue(fixture.session.value.article.preloadedBlocksSettled)
        assertTrue(fixture.state.value.toastMessage!!.contains(ArticleReloadUiMessages.RETRY_HINT))
    }

    @Test
    fun reloadCurrentArticle_failure_showsNetworkToastAndAllowsRetry() = runBlocking {
        val fixture = stateWithArticle()
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { _ ->
                throw UnknownHostException("offline.example")
            },
        )
        assertTrue(
            helper.reloadCurrentArticle { block -> runBlocking { block() } },
        )
        assertFalse(fixture.session.value.article.isArticleReloading)
        assertTrue(fixture.session.value.article.preloadedBlocksSettled)
        val toast = fixture.state.value.toastMessage!!
        assertTrue(toast.contains("无法连接网络"))
        assertTrue(toast.contains(ArticleReloadUiMessages.RETRY_HINT))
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
