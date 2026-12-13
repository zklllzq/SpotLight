package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository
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
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleFileKind
import com.xmankevin.lightspot.data.article.ClientRenderFailureCache
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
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
import io.mockk.coVerify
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
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
        engine: ArticleContentEngine = mockk(relaxed = true),
        fileScope: CoroutineScope = helperScope,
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
            articleContentEngine = engine,
            appScope = fileScope,
            appContext = ctx,
            appendReadingFacts = { _, _ -> },
            setArticleOpenForPreVectorization = {},
            pdfRepository = PdfArticleRepository(ctx),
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
    fun extensionlessCachedPdfClaimsBodyBeforeSilentPeriodEndsAndSkipsWebFetch() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val item = sampleItem.copy(link = "https://example.org/download?id=42")
        val file = ArticlePdfDocumentStore.fileFor(ctx, item.link)
        val session = MutableStateFlow(ArticleSessionUiState())
        val engine = mockk<ArticleContentEngine>(relaxed = true)
        // 暂停文件打开任务，验证早期 IO 自身已接管正文，不靠阅读器抢先完成。
        val scheduler = TestCoroutineScheduler()
        val fileScope = CoroutineScope(StandardTestDispatcher(scheduler))
        val helper = createHelper(
            state = MutableStateFlow(HomeUiState()),
            session = session,
            reloadFromNetwork = { error("不应重新加载") },
            engine = engine,
            fileScope = fileScope,
        )
        val ordinaryLoading = AtomicBoolean(false)
        val observer = helperScope.launch {
            session.collect { state ->
                val article = state.article
                if (article.selectedArticle?.link == item.link && !article.openingBodyCachePending && article.fileBody == null) {
                    ordinaryLoading.set(true)
                }
            }
        }
        try {
            file.writeBytes("%PDF-1.7\n".toByteArray())
            helper.openArticle(
                item, isDark = false,
                launchIO = { block -> launch { block() } },
                launchDefault = { block -> launch { block() } },
            )
            assertFalse(session.value.article.openingBodyCachePending)
            assertTrue(session.value.article.fileBody is ArticleFileBody.PdfLoading)
            val job = fileScope.coroutineContext.job.children.single()
            helper.openArticleFileBody(item.link, ArticleFileKind.PDF)
            assertSame(job, fileScope.coroutineContext.job.children.single())
            assertTrue(helper.commitStagedArticleBlocks(item.link))
            assertTrue(helper.startStagedArticlePostOpenWork(item.link) { block -> launch { block() } })
            helper.openArticleHeavyIOJob?.join()
            assertFalse("不应先进入普通正文加载", ordinaryLoading.get())
            coVerify(exactly = 0) { engine.fetchAndMergeFullTextIfNeeded(any(), any(), any(), any()) }
        } finally {
            observer.cancel()
            fileScope.cancel()
            scheduler.runCurrent()
            file.delete()
            helper.finalizeCloseArticle()
        }
    }

    @Test
    fun extensionlessCacheNeedsPublishedPdfHeader() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val file = ArticlePdfDocumentStore.fileFor(ctx, link)
        try {
            for (invalid in listOf("", "%PD", "<html>登录</html>")) {
                file.writeBytes(invalid.toByteArray())
                assertFalse(ArticlePdfDocumentStore.isCached(ctx, link, Dispatchers.IO))
            }
            file.writeBytes("%PDF-1.7\n".toByteArray())
            assertTrue(ArticlePdfDocumentStore.isCached(ctx, link, Dispatchers.IO))
            assertFalse(ArticlePdfDocumentStore.isCached(ctx, "$link-other", Dispatchers.IO))
            val checks = mutableListOf<Boolean>()
            val uri = ArticlePdfDocumentStore.ensureContentUri(ctx, link, Dispatchers.IO) { checks.add(it) }
            assertEquals(listOf(true), checks)
            assertEquals(ArticlePdfDocumentStore.uriFor(ctx, file), uri)
        } finally {
            file.delete()
        }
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
    fun reloadCurrentArticle_metadataOnlyAndFailedFetch_settlesAsFailureWithoutPreview() = runTest {
        val fixture = stateWithArticle()
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { item ->
                assertTrue(fixture.session.value.article.isArticleReloading)
                assertFalse(fixture.session.value.article.preloadedBlocksSettled)
                FeedRepository.ArticleReloadOutcome(
                    feedItem = item,
                    blocks = listOf(ArticleBlock.ParagraphBlock(listOf(
                        SpanSegment.TextSpan("Article URL: "),
                        SpanSegment.TextSpan("查看原文", link = "https://example.org/a"),
                    ))),
                    isFullText = false,
                    attempt = ArticleContentEngine.FullTextFetchAttempt(outcome = null, fetchFailed = true),
                )
            },
        )
        assertTrue(helper.reloadCurrentArticle { block -> runBlocking { block() } })
        val article = fixture.session.value.article
        assertNull(article.preloadedBlocks)
        assertTrue(article.bodyLoadFailed)
        assertTrue(articleBodySettled(article, pagePending = false, translationPending = false))
        assertNotEquals(ArticleReloadUiMessages.SUCCESS, fixture.state.value.toastMessage)
    }

    @Test
    fun browserFailureCooldownIsTerminalWithoutAnotherLoadingOrPreview() = runTest {
        val fixture = stateWithArticle()
        fixture.session.update { it.copy(article = it.article.copy(preloadedBlocks = null)) }
        val helper = createHelper(
            state = fixture.state,
            session = fixture.session,
            reloadFromNetwork = { error("冷却期间不重新加载") },
        )
        ClientRenderFailureCache.record(link)
        try {
            helper.routeOpenedBody(
                sampleItem,
                ArticleContentEngine.FullTextFetchAttempt(outcome = null, openOriginalPage = true),
                opened = null,
            )
            val result = fixture.session.value.article
            assertFalse(result.wafUnlockInProgress)
            assertTrue(result.bodyLoadFailed)
            assertNull(result.preloadedBlocks)
            assertTrue(articleBodySettled(result, pagePending = false, translationPending = false))
        } finally {
            ClientRenderFailureCache.clear(link)
        }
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
