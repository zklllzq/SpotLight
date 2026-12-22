package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.insight.favorite.FavoriteMutationService
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.aisearch.SearchCoordinator
import com.xmankevin.lightspot.data.llm.aisearch.SearchState
import com.xmankevin.lightspot.data.llm.summary.SummaryCoordinator
import com.xmankevin.lightspot.data.llm.summary.SummaryState
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_NONE
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.fakes.FakeFeedItem
import com.xmankevin.lightspot.fakes.FakeProcessGraphs
import com.xmankevin.lightspot.test.guard.SourceGuard
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.xmankevin.lightspot.fakes.asSessionWriter

/**
 * Home 公开入口快照 + Coordinator 行为驱动。
 * 搬家后本测必须仍绿；≥1 例须断言 StateFlow 行为（非纯 SourceGuard）。
 */
@RunWith(RobolectricTestRunner::class)
class HomeViewModelCharacterizationTest {

    @Before
    fun installGraphs() {
        FakeProcessGraphs.installMinimal()
    }

    @After
    fun clearGraphs() {
        FakeProcessGraphs.clear()
    }

    @Test
    fun publicDelegates_lockCallTargets() {
        val vm = SourceGuard.read("ui/screens/HomeViewModel.kt")
        val session = SourceGuard.read("ui/article/ArticleSessionViewModel.kt")
        assertTrue(!vm.hasCode("fun openArticle("))
        assertTrue(!vm.hasCode("fun closeArticle()"))
        assertTrue(session.hasCode("fun openArticle("))
        assertTrue(session.hasCode("fun closeArticle()"))
        assertTrue(session.hasCode("private val mutableSession"))
        assertTrue(session.hasCode("val sessionWriter: ArticleSessionStateWriter"))
        assertTrue(vm.hasCode("fun toggleFavorite(link: String) = favoriteActions.toggleFavorite(link)"))
        assertTrue(!vm.hasCode("fun retryTopicClassification()"))
        assertTrue(!vm.hasCode("fun reclassifyAllWithCustomTopics()"))
        val topicVm = SourceGuard.read("ui/screens/TopicClassificationViewModel.kt")
        assertTrue(topicVm.hasCode("fun retryTopicClassification()"))
        assertTrue(topicVm.hasCode("fun reclassifyAllWithCustomTopics()"))
        assertTrue(vm.hasCode("fun generateSummary("))
        assertTrue(vm.hasCode("notifyInboxTriageAfterFeedRefresh"))
        assertTrue(vm.hasCode("val inboxTriageTriggerGeneration: StateFlow<Long>"))
        assertTrue(session.hasCode("val article: StateFlow<ArticleState>"))
    }

    @Test
    fun articleState_roundTripSelectedItem() {
        val item = FakeFeedItem.sample(link = "https://lightspot.test/char")
        val state = ArticleState(selectedArticle = item, navigateToArticle = true)
        assertEquals(item.link, state.selectedArticle?.link)
        assertTrue(state.navigateToArticle)
        assertEquals(ArticleState().selectedArticle, null)
    }

    @Test
    fun searchAndTriage_keepVisibleContracts() {
        val search = SourceGuard.read("ui/screens/HomeSearchViewModel.kt")
        val models = SourceGuard.read("data/llm/aisearch/SearchModels.kt")
        val triage = SourceGuard.read("data/llm/inboxtriage/InboxTriageCoordinator.kt")
        assertTrue(search.hasCode("fun search(keyword: String)"))
        assertTrue(search.hasCode("if (!HomeSearchListScenePolicy.shouldSearchOnFieldText(keyword)) {"))
        assertTrue(
            SourceGuard.read("ui/screens/home/HomeSearchListScenePolicy.kt")
                .hasCode("fun shouldSearchOnFieldText(text: String): Boolean = text.isNotBlank()"),
        )
        assertTrue(models.hasCode("val searchQuery: String = \"\""))
        assertTrue(models.hasCode("val isSearchMode: Boolean = false"))
        assertTrue(triage.hasCode("fun bump("))
        assertTrue(triage.hasCode("HomeForegroundPipeline.evaluateTriageBump("))
    }

    @Test
    fun searchCoordinator_setSearchHistory_updatesOwnedStateFlow() {
        val coordinator = SearchCoordinator(
            feedItems = { emptyList() },
            onToast = {},
            onMergeDisplayCopy = {},
            _session = MutableStateFlow(ArticleSessionUiState()).asSessionWriter(),
            feedRepo = mockk(relaxed = true),
            favoriteAutoSummaryDataStore = mockk(relaxed = true),
            searchHistoryDataStore = mockk(relaxed = true),
            appContext = ApplicationProvider.getApplicationContext(),
            vectorStore = mockk(relaxed = true),
            llmTaskRouter = mockk(relaxed = true),
            semanticSearchHelper = mockk(relaxed = true),
            inferenceTaskCoordinator = mockk(relaxed = true),
            onDeviceLlmDataStore = mockk(relaxed = true),
            aiRunners = mockk(relaxed = true),
            inferenceCoordinatorReady = { true },
            embeddingBackend = { "cpu" },
            lastLoadBackend = { "cpu" },
        )
        assertEquals(SearchState().searchHistory, coordinator.state.value.searchHistory)
        coordinator.setSearchHistory(listOf("光点", "架构"))
        assertEquals(listOf("光点", "架构"), coordinator.state.value.searchHistory)
    }

    @Test
    fun summaryCoordinator_syncTaskQueue_clearsFlagsWhenQueueEmpty() {
        val inference = mockk<InferenceTaskCoordinator>()
        every { inference.queueState } returns MutableStateFlow(InferenceTaskQueueState())
        val coordinator = SummaryCoordinator(
            initialState = SummaryState(
                summaryLoading = true,
                weeklySummaryLoading = true,
                favoriteSummaryLoading = true,
            ),
            feedItems = { emptyList() },
            favoriteLinks = { emptySet() },
            aggregatedFavoriteTags = { emptyList() },
            onToast = {},
            feedRepo = mockk(relaxed = true),
            llmTaskRouter = mockk(relaxed = true),
            multiSummary = mockk(relaxed = true),
            onDeviceTaskQueue = mockk(relaxed = true),
            deepSeekDataStore = mockk(relaxed = true),
            inferenceTaskCoordinator = inference,
            foregroundTaskExecutor = mockk(relaxed = true),
            inboxTriageDataStore = mockk(relaxed = true),
            vectorStore = mockk(relaxed = true),
            onDeviceEmbedding = mockk(relaxed = true),
        )
        assertTrue(coordinator.state.value.summaryLoading)
        assertTrue(coordinator.state.value.weeklySummaryLoading)
        assertTrue(coordinator.state.value.favoriteSummaryLoading)
        coordinator.syncTaskQueue()
        assertFalse(coordinator.state.value.summaryLoading)
        assertFalse(coordinator.state.value.weeklySummaryLoading)
        assertFalse(coordinator.state.value.favoriteSummaryLoading)
    }

    @Test
    fun favoriteMutationService_toggleFavorite_writesDataStoreAndReturnsState() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val favorites = FavoritesDataStore(ctx, ListSqlStore(ctx))
        favorites.setFavoriteLinks(emptySet())
        val inference = mockk<InferenceTaskCoordinator>(relaxed = true)
        every { inference.queueState } returns MutableStateFlow(InferenceTaskQueueState())
        val mutations = FavoriteMutationService(
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            favoritesDataStore = favorites,
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx)),
            topicClassificationDataStore = TopicClassificationDataStore(ctx, ListSqlStore(ctx)),
            interruptedTaskDataStore = InterruptedTaskDataStore(ctx, ListSqlStore(ctx)),
            inferenceTaskCoordinator = inference,
            llmTaskRouter = mockk(relaxed = true),
            onDeviceTaskQueue = mockk(relaxed = true),
            cancelFavoriteSummaryJob = {},
            enqueueFavoriteSummaryAfterUserAction = {},
            runMigrationBatchIfNeeded = {},
            isAiProfileSchedulerInitialized = { false },
            aiProfileScheduler = mockk(relaxed = true),
        )
        val link = "https://lightspot.test/favorite-char"
        assertTrue(mutations.toggleFavorite(link))
        assertTrue(favorites.isFavorite(link))
        assertFalse(mutations.toggleFavorite(link))
        assertFalse(favorites.isFavorite(link))
    }

    @Test
    fun favoriteMutationService_disabledCapability_doesNotAddFavorite() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val favorites = FavoritesDataStore(ctx, ListSqlStore(ctx))
        favorites.setFavoriteLinks(emptySet())
        val inference = mockk<InferenceTaskCoordinator>(relaxed = true)
        every { inference.queueState } returns MutableStateFlow(InferenceTaskQueueState())
        val router = mockk<com.xmankevin.lightspot.data.llm.LlmTaskRouter>(relaxed = true)
        coEvery {
            router.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)
        } returns true
        val toasts = mutableListOf<String>()
        val mutations = FavoriteMutationService(
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            favoritesDataStore = favorites,
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx)),
            topicClassificationDataStore = TopicClassificationDataStore(ctx, ListSqlStore(ctx)),
            interruptedTaskDataStore = InterruptedTaskDataStore(ctx, ListSqlStore(ctx)),
            inferenceTaskCoordinator = inference,
            llmTaskRouter = router,
            onDeviceTaskQueue = mockk(relaxed = true),
            cancelFavoriteSummaryJob = {},
            enqueueFavoriteSummaryAfterUserAction = {},
            runMigrationBatchIfNeeded = {},
            isAiProfileSchedulerInitialized = { false },
            aiProfileScheduler = mockk(relaxed = true),
            onFavoriteToast = { message, _ -> toasts.add(message) },
        )
        val link = "https://lightspot.test/favorite-disabled"
        assertFalse(mutations.toggleFavorite(link))
        assertFalse(favorites.isFavorite(link))
        mutations.addFavorite(link)
        mutations.ensureFavoriteWithSilentSummary(link)
        mutations.setFavorite(link, favorite = true)
        assertFalse(favorites.isFavorite(link))
        assertTrue(toasts.isNotEmpty())
        assertTrue(toasts.all { it == AiCapability.FAVORITE_SUMMARY.disabledActionToast() })
    }

    @Test
    fun favoriteMutationService_undoFavoriteForCancelledSummary_cancelsTaskAndUnfavorites() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val link = "https://lightspot.test/favorite-cancelled-summary"
        val favorites = FavoritesDataStore(ctx, ListSqlStore(ctx))
        favorites.setFavoriteLinks(setOf(link))
        val autoSummary = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx))
        autoSummary.set(link, FavoriteAutoSummaryEntry("", emptyList(), 0L, FAV_AUTO_FAIL_NONE))
        val runningFavoriteTask = InferenceTaskState(
            taskId = "fav-task",
            taskType = InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL,
            status = InferenceTaskState.TaskStatus.Running,
            phase = "生成中",
            backend = "mnn_opencl",
            articleLink = link,
        )
        val inference = mockk<InferenceTaskCoordinator>(relaxed = true)
        every { inference.queueState } returns MutableStateFlow(InferenceTaskQueueState(runningTasks = listOf(runningFavoriteTask)))
        val queue = mockk<OnDeviceTaskQueue>(relaxed = true)
        val appJob = SupervisorJob()
        val mutations = FavoriteMutationService(
            appScope = CoroutineScope(appJob + Dispatchers.Unconfined),
            favoritesDataStore = favorites,
            favoriteAutoSummaryDataStore = autoSummary,
            topicClassificationDataStore = TopicClassificationDataStore(ctx, ListSqlStore(ctx)),
            interruptedTaskDataStore = InterruptedTaskDataStore(ctx, ListSqlStore(ctx)),
            inferenceTaskCoordinator = inference,
            llmTaskRouter = mockk(relaxed = true),
            onDeviceTaskQueue = queue,
            cancelFavoriteSummaryJob = {},
            enqueueFavoriteSummaryAfterUserAction = {},
            runMigrationBatchIfNeeded = {},
            isAiProfileSchedulerInitialized = { false },
            aiProfileScheduler = mockk(relaxed = true),
        )

        mutations.undoFavoriteForCancelledSummary(link)

        verify { queue.cancelTask("fav-task") }
        withTimeout(5_000L) { appJob.children.forEach { it.join() } }
        assertFalse(favorites.isFavorite(link))
        assertEquals(null, autoSummary.get(link))
    }
}
