package com.xmankevin.lightspot.ui.screens

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyWebEnricher
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.home.HomeInsightSurface
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchScheduler
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContextBridge
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.orchestration.HomeLlmRuntime
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.summary.SummaryState
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiProfileDailyGateDataStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.AnomalyDismissStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.QuestionBoxDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.HomeFeedFilterPeek
import com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.HomeFeedCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 首页依赖：5 个真实协作者，不再用 12 个嵌套 StoreDeps 袋冒充 ≤15。
 */
data class HomeViewModelDependencies(
    val feed: HomeFeedCoordinator,
    val llm: HomeLlmRuntime,
    val insight: HomeInsightSurface,
    val library: HomeLibrarySupport,
    val process: HomeProcessSupport,
    val coldStart: HomeColdStartSnapshot,
    val awaitStartupReady: suspend () -> Unit = {},
    val setUiPerformanceProtected: (Boolean) -> Unit = {},
) {
    companion object {
        fun fromAppContainer(
            coldStartFeedSectionsSeed: Pair<List<Pair<String, List<FeedItem>>>, List<String>>? = null,
            coldStartFeedItems: List<FeedItem> = emptyList(),
            coldStartFormattedTitles: Map<String, String> = emptyMap(),
            coldStartHomeListMode: HomeFeedListMode = HomeFeedListMode.ORDINARY,
            coldStartHeapRecords: List<InboxTriageHeapRecord> = emptyList(),
            coldStartAnomalyAlerts: List<AnomalyAlert> = emptyList(),
            coldStartAnomalyReadSignatures: Set<String> = emptySet(),
            coldStartInboxRestoreReady: Boolean = false,
            coldStartLastAutoBumpKey: String? = null,
            coldStartSummary: SummaryState = SummaryState(),
            coldStartHeapMemberItems: List<FeedItem> = emptyList(),
            coldStartHomeFeedFilter: HomeFeedFilterPeek = HomeFeedFilterPeek(),
            coldStartUserRules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules =
                com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
        ): HomeViewModelDependencies = HomeViewModelDependencies(
            feed = HomeFeedCoordinator(
                feedRepository = AppContainer.feedRepository,
                selectedSourceFilterDataStore = AppContainer.selectedSourceFilterDataStore,
                preVecScheduler = AppContainer.preVecScheduler,
                feedCacheWarmupMeta = AppContainer.feedCacheWarmupCoordinator.meta,
                vectorizedLinksDataStore = AppContainer.vectorizedLinksDataStore,
                getFeedCacheForUi = AppContainer.coldStartFeed::getFeedCacheForUi,
                preVectorizationForegroundResume = com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().preVectorizationForegroundResume,
                notInterestedDataStore = AppContainer.notInterestedDataStore,
                notInterestedFeedItemSnapshotStore = AppContainer.notInterestedFeedItemSnapshotStore,
                notInterestedVectorPendingDataStore = AppContainer.notInterestedVectorPendingDataStore,
                isCpuResidencyEffective = {
                    AppContainer.isOnDeviceModelResidencyControllerInitialized() &&
                        AppContainer.onDeviceModelResidencyController.isCpuResidencyEffective()
                },
            ),
            llm = HomeLlmRuntime(
                llmTaskRouter = AppContainer.llmTaskRouter,
                aiRunners = AppContainer.aiRunners,
                onDeviceTaskQueue = AppContainer.onDeviceTaskQueue,
                inferenceTaskCoordinator = AppContainer.inferenceTaskCoordinator,
                foregroundTaskExecutor = AppContainer.foregroundTaskExecutor,
                vectorStore = AppContainer.vectorStore,
                onDeviceEmbedding = AppContainer.onDeviceEmbedding,
                semanticSearchHelper = AppContainer.semanticSearchHelper,
                onDeviceLlmDataStore = AppContainer.onDeviceLlmDataStore,
                interruptedTaskDataStore = AppContainer.interruptedTaskDataStore,
                inferenceTaskHistoryDataStore = AppContainer.inferenceTaskHistoryDataStore,
            ),
            insight = HomeInsightSurface(
                topicClassificationDataStore = AppContainer.topicClassificationDataStore,
                articleInsightDataStore = AppContainer.articleInsightDataStore,
                articleInsightRepository = AppContainer.articleInsightRepository,
                aiInsightBatchScheduler = AppContainer.aiInsightBatchScheduler,
                questionBoxDataStore = AppContainer.questionBoxDataStore,
                homeForegroundSchedulingContextBridge = AppContainer.homeForegroundSchedulingContextBridge,
                aiUserProfileDataStore = AppContainer.aiUserProfileDataStore,
                aiProfileDailyGateDataStore = AppContainer.aiProfileDailyGateDataStore,
                aiProfileScheduler = AppContainer.aiProfileScheduler,
                isAiProfileSchedulerInitialized = { AppContainer.isAiProfileSchedulerInitialized() },
                aiProfileReadingFactsWriter = AppContainer.aiProfileReadingFactsWriter,
                anomalyDismissStore = AppContainer.anomalyDismissStore,
                anomalyWebEnricher = AppContainer.anomalyWebEnricher,
                topicCoordinator = AppContainer.topicCoordinator,
            ),
            library = HomeLibrarySupport(
                favoritesDataStore = AppContainer.favoritesDataStore,
                favoriteAutoSummaryDataStore = AppContainer.favoriteAutoSummaryDataStore,
                readLaterDataStore = AppContainer.readLaterDataStore,
                deepSeekDataStore = AppContainer.deepSeekDataStore,
                showOriginalDataStore = AppContainer.showOriginalDataStore,
                showOriginalTitleInListDataStore = AppContainer.showOriginalTitleInListDataStore,
                searchHistoryDataStore = AppContainer.searchHistoryDataStore,
                readLinksDataStore = AppContainer.readLinksDataStore,
                imageCacheDataStore = AppContainer.imageCacheDataStore,
                podcastDataStore = AppContainer.podcastDataStore,
                pdfArticleRepository = AppContainer.pdfArticleRepository,
                generatePodcast = { entry -> AppContainer.podcastService.generatePodcast(entry) },
            ),
            process = HomeProcessSupport(
                nativeArticleDataStore = AppContainer.nativeArticleDataStore,
                articleContentEngine = AppContainer.articleContentEngine,
                articleDetailSnapshotRepository = AppContainer.articleDetailSnapshotRepository,
                inboxTriageDataStore = AppContainer.inboxTriageDataStore,
                uiPerformanceProtected = AppContainer.uiPerformanceProtected,
                uiPerformanceCoordinator = AppContainer.uiPerformanceCoordinator,
                translationCacheClearedEvents = AppContainer.translationNotify.translationCacheClearedEvents,
                appContext = AppContainer.appContext,
                appScope = AppContainer.appScope,
                appResumedFlow = AppContainer.appResumedFlow,
                setArticleOpenForPreVectorization = { com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().setArticleOpenForPreVectorization(it) },
                notifyTranslationCompletedForListRefresh = AppContainer.translationNotify::notifyTranslationCompletedForListRefresh,
                persistColdStartFirstScreen = { items ->
                    AppContainer.coldStartFeed.persistFirstScreenSnapshotWithItems(items, wait = true)
                },
                persistDisplayedHomeSnapshot = { items, layout ->
                    AppContainer.coldStartFeed.persistDisplayedHomeSnapshot(items, layout, wait = true)
                },
                consumeHomeFeedFiltersResetAfterCleanup =
                    AppContainer.coldStartFeed::consumeHomeFeedFiltersResetAfterCleanup,
            ),
            awaitStartupReady = { AppContainer.startupGate.awaitReady() },
            setUiPerformanceProtected = AppContainer::setUiPerformanceProtected,
            coldStart = HomeColdStartSnapshot(
                coldStartFeedSectionsSeed = coldStartFeedSectionsSeed,
                coldStartFeedItems = coldStartFeedItems,
                coldStartFormattedTitles = coldStartFormattedTitles,
                coldStartHomeListMode = coldStartHomeListMode,
                coldStartHeapRecords = coldStartHeapRecords,
                coldStartAnomalyAlerts = coldStartAnomalyAlerts,
                coldStartAnomalyReadSignatures = coldStartAnomalyReadSignatures,
                coldStartInboxRestoreReady = coldStartInboxRestoreReady,
                coldStartLastAutoBumpKey = coldStartLastAutoBumpKey,
                coldStartSummary = coldStartSummary,
                coldStartHeapMemberItems = coldStartHeapMemberItems,
                coldStartHomeFeedFilter = coldStartHomeFeedFilter,
                coldStartUserRules = coldStartUserRules,
            ),
        )
    }
}
