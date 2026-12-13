package com.xmankevin.lightspot
import android.app.Application
import android.content.Context
import com.xmankevin.lightspot.core.migration.MigrationBootstrapResult
import com.xmankevin.lightspot.core.migration.MigrationStateBootstrap
import com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator
import com.xmankevin.lightspot.core.migration.VersionAwareMigrationEngine
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarStore
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.article.WafChallengeHostRegistry
import com.xmankevin.lightspot.data.llm.reconcileAtMostOneBackgroundRunningLane
import com.xmankevin.lightspot.data.llm.applyPreVectorizationScheduleStatus
import com.xmankevin.lightspot.data.llm.engine.clearAllMmapCache
import com.xmankevin.lightspot.data.llm.applyEnhancementPreVectorScheduleForCurrentUi
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveCoordinator
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.hasPreVectorizationKeepAliveWork
import com.xmankevin.lightspot.data.llm.shouldHoldKeepAliveOverlay
import com.xmankevin.lightspot.data.llm.shouldHoldSharedInferenceForegroundService
import com.xmankevin.lightspot.data.llm.formatPreVectorizationNotificationMessageInternal
import com.xmankevin.lightspot.data.llm.preVectorizationCardPhaseLine
import com.xmankevin.lightspot.data.llm.preVectorizationCardLabelsFromConfiguredMode
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.withOptionalPreVectorizationPipelineLabels
import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchScheduler
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContextBridge
import com.xmankevin.lightspot.data.llm.orchestration.registerHomeForegroundResumeProviders
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.llm.engine.MnnLlmEngine
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.orchestration.InsightCapabilityCoordinator
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.engine.MnnEmbedding
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.OnDeviceLlmEngine
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.prevec.SqliteVectorStore
import com.xmankevin.lightspot.data.llm.prevec.StubVectorStore
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.orchestration.ThermalStateMonitor
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import com.xmankevin.lightspot.data.image.ImageCacheCoordinator
import com.xmankevin.lightspot.data.image.ImageCachePruner
import com.xmankevin.lightspot.data.image.ImageCacheResolver
import com.xmankevin.lightspot.data.image.ImageCacheWriter
import com.xmankevin.lightspot.data.image.DataStoreImageCacheRepository
import com.xmankevin.lightspot.data.image.ImageCacheRepository
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactsWriter
import com.xmankevin.lightspot.data.prefs.AiProfileDailyGateDataStore
import com.xmankevin.lightspot.data.prefs.AiProfileSettingsDataStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskListFilterDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheSettingsDataStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.BriefBuilderDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.QuestionBoxDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.TopicInsightDataStore
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.data.prefs.WatchlistDataStore
import com.xmankevin.lightspot.data.prefs.WafChallengeRegistryDataStore
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackController
import com.xmankevin.lightspot.service.InferenceService
import com.xmankevin.lightspot.data.article.DefaultArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.feedLinkSetsEqual
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
import com.xmankevin.lightspot.data.podcast.generation.PodcastService
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
import com.xmankevin.lightspot.core.startup.ColdStartFeedBootstrap
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.ui.screens.HomeSectionInputs
import com.xmankevin.lightspot.ui.screens.SearchState
import com.xmankevin.lightspot.ui.screens.FeedState
import com.xmankevin.lightspot.ui.screens.computeHomeFeedSections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecListStructure
import com.xmankevin.lightspot.data.llm.orchestration.toListStructure
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.withLock
object AppContainer {
    data class FeedCacheWarmupMeta(
        val revision: Long,
        val signature: String,
    )
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val processLifecycleCoordinator = ProcessLifecycleCoordinator(appScope)
    lateinit var feedRepository: FeedRepository
    lateinit var feedCacheStore: com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
        private set
    lateinit var ithomeEventRepository: IthomeEventRepository
    lateinit var articleContentEngine: ArticleContentEngine
        private set
    lateinit var articleDetailSnapshotRepository: ArticleDetailSnapshotRepository
        private set
    lateinit var articleDetailSnapshotRebuildDeps: DefaultArticleDetailSnapshotRebuildDeps
        private set
    lateinit var favoritesDataStore: FavoritesDataStore
        private set
    lateinit var readLinksDataStore: ReadLinksDataStore
        private set
    lateinit var inboxTriageDataStore: InboxTriageDataStore
        private set
    lateinit var anomalyDismissStore: com.xmankevin.lightspot.data.prefs.AnomalyDismissStore
        private set
    lateinit var anomalyWebEnricher: com.xmankevin.lightspot.data.insight.anomaly.AnomalyWebEnricher
        private set
    lateinit var vectorizedLinksDataStore: VectorizedLinksDataStore
        private set
    lateinit var deepSeekDataStore: DeepSeekDataStore
        private set
    lateinit var rssSourceDataStore: RssSourceDataStore
        private set
    lateinit var searchHistoryDataStore: SearchHistoryDataStore
        private set
    lateinit var selectedSourceFilterDataStore: SelectedSourceFilterDataStore
        private set
    lateinit var showOriginalDataStore: ShowOriginalDataStore
        private set
    lateinit var showOriginalTitleInListDataStore: ShowOriginalTitleInListDataStore
        private set
    lateinit var imageCacheDataStore: ImageCacheDataStore
        private set
    lateinit var imageCacheRepository: ImageCacheRepository
        private set
    lateinit var imageCacheCoordinator: ImageCacheCoordinator
        private set
    lateinit var favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore
        private set
    lateinit var onDeviceLlmDataStore: OnDeviceLlmDataStore
        private set
    lateinit var hdrDisplaySettingsDataStore: com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore
        private set
    lateinit var debugAdaptiveSettingsDataStore: com.xmankevin.lightspot.data.prefs.DebugAdaptiveSettingsDataStore
        private set
    lateinit var hdrCapabilitiesRepository: com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository
        private set
    lateinit var onDeviceLlmManager: OnDeviceLlmManager
        private set
    lateinit var openClDeviceSupportCoordinator: com.xmankevin.lightspot.data.llm.engine.OpenClDeviceSupportCoordinator
        private set
    lateinit var hexagonDeviceSupportCoordinator: com.xmankevin.lightspot.data.llm.engine.HexagonDeviceSupportCoordinator
        private set
    lateinit var appContext: android.content.Context
        private set
    val appJson: kotlinx.serialization.json.Json get() = com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared
    val translationNotify = com.xmankevin.lightspot.data.llm.translate.TranslationNotifyHost(processLifecycleCoordinator)
    val cleanupCancel = com.xmankevin.lightspot.data.cleanup.CleanupCancelHost()
    val uiPerformanceCoordinator = com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator()
    val uiPerformanceProtected: StateFlow<Boolean> = uiPerformanceCoordinator.protected
    val feedCacheWarmupCoordinator = com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator()
    val coldStartFeed = com.xmankevin.lightspot.core.startup.ColdStartFeedHost(
        warmup = feedCacheWarmupCoordinator,
        processLifecycle = processLifecycleCoordinator,
        feedRepository = { if (::feedRepository.isInitialized) feedRepository else null },
        feedCacheStore = { if (::feedCacheStore.isInitialized) feedCacheStore else null },
        favoritesReady = { ::favoritesDataStore.isInitialized },
        filesDir = { if (::appContext.isInitialized) appContext.filesDir else null },
        inboxLayoutProvider = {
            if (!::inboxTriageDataStore.isInitialized) null
            else {
                val mode = inboxTriageDataStore.peekHomeListMode()
                val heaps = inboxTriageDataStore.peekHomeHeapRecords()
                val alerts = inboxTriageDataStore.peekHomeAnomalyAlerts()
                if (mode == null || heaps == null || alerts == null) null
                else com.xmankevin.lightspot.core.startup.ColdStartInboxLayout(
                    mode, heaps, alerts, inboxTriageDataStore.peekLastTriagedCandidateKey(),
                )
            }
        },
        preloadHomeFeedFilter = {
            if (::selectedSourceFilterDataStore.isInitialized) selectedSourceFilterDataStore.preloadHomeFeedFilter()
        },
        peekReadSignatures = {
            if (::anomalyDismissStore.isInitialized) {
                anomalyDismissStore.peekReadSignatures().orEmpty()
            } else {
                emptySet()
            }
        },
    )

    fun resumeAiProfilePendingIfAny() {
        if (::aiProfileScheduler.isInitialized) {
            aiProfileScheduler.resumePendingIfAny()
        }
    }

    lateinit var homeForegroundSchedulingContextBridge: HomeForegroundSchedulingContextBridge
        private set
    lateinit var aiInsightBatchScheduler: AiInsightBatchScheduler
        private set

    private val resourcePressure = com.xmankevin.lightspot.core.ui.ResourcePressureCoordinator(uiPerformanceCoordinator)
    val resourcePressureState: StateFlow<ResourcePressureState> = resourcePressure.state
    fun setUiPerformanceProtected(protected: Boolean) = resourcePressure.setUiPerformanceProtected(protected)
    fun setLowMemoryPressure(active: Boolean) = resourcePressure.setLowMemoryPressure(active)

    var onDeviceLlmEngine: OnDeviceLlmEngine = MnnLlmEngine()
        private set

    lateinit var llmTaskRouter: LlmTaskRouter
        private set
    fun isLlmTaskRouterInitialized(): Boolean = ::llmTaskRouter.isInitialized
    fun isOnDeviceTaskQueueInitialized(): Boolean = ::onDeviceTaskQueue.isInitialized
    fun isPreVecSchedulerInitialized(): Boolean = ::preVecScheduler.isInitialized
    fun isAiProfileSchedulerInitialized(): Boolean = ::aiProfileScheduler.isInitialized
    fun isInferenceTaskCoordinatorInitialized(): Boolean = ::inferenceTaskCoordinator.isInitialized
    fun isOnDeviceModelResidencyControllerInitialized(): Boolean = ::onDeviceModelResidencyController.isInitialized

    lateinit var aiRunners: AiCapabilityRunners
        private set

    lateinit var insightCapabilityCoordinator: InsightCapabilityCoordinator
        private set

    lateinit var onDeviceTaskQueue: OnDeviceTaskQueue
        private set

    lateinit var onDeviceModelResidencyController: OnDeviceModelResidencyController
        private set

    var onDeviceEmbedding: OnDeviceEmbedding = MnnEmbedding()
        private set

    var vectorStore: VectorStore = StubVectorStore()
        private set

    val packedVectors = com.xmankevin.lightspot.data.llm.prevec.PackedVectorHost(
        processLifecycle = processLifecycleCoordinator,
        mainStore = { vectorStore },
        notInterestedStore = { if (::notInterestedVectorStore.isInitialized) notInterestedVectorStore else null },
    )

    lateinit var notInterestedVectorStore: VectorStore
        private set

    lateinit var notInterestedVectorPendingDataStore: NotInterestedVectorPendingDataStore
    lateinit var notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore
        private set

    lateinit var semanticSearchHelper: SemanticSearchHelper
        private set

    lateinit var inferenceStageRecorder: InferenceStageRecorder
        private set

    lateinit var inferenceTaskCoordinator: InferenceTaskCoordinator
    lateinit var foregroundTaskExecutor: ForegroundTaskExecutor
        private set

    lateinit var preVecScheduler: PreVecScheduler
    lateinit var aiProfileScheduler: com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
        private set


    lateinit var inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore
        private set

    lateinit var inferenceTaskListFilterDataStore: InferenceTaskListFilterDataStore
        private set

    lateinit var topicClassificationDataStore: TopicClassificationDataStore
        private set
    lateinit var aiUserProfileDataStore: AiUserProfileDataStore
        private set
    lateinit var aiProfileSettingsDataStore: AiProfileSettingsDataStore
        private set
    private val _llmSettingsModelLoadInProgress = MutableStateFlow(false)
    val llmSettingsModelLoadInProgress: StateFlow<Boolean> = _llmSettingsModelLoadInProgress.asStateFlow()

    fun setLlmSettingsModelLoadInProgress(inProgress: Boolean) {
        _llmSettingsModelLoadInProgress.value = inProgress
    }

    lateinit var aiProfileDailyGateDataStore: AiProfileDailyGateDataStore
        private set
    lateinit var aiProfileReadingFactsWriter: AiProfileReadingFactsWriter
        private set

    lateinit var interruptedTaskDataStore: InterruptedTaskDataStore
        private set

    lateinit var migrationEngine: VersionAwareMigrationEngine
        private set

    val startupGate = com.xmankevin.lightspot.core.startup.StartupGate()

    lateinit var bootstrapStores: com.xmankevin.lightspot.core.startup.bootstrap.LightSpotBootstrapStores
        private set
    lateinit var migrationDependencies: com.xmankevin.lightspot.core.startup.migrationdeps.LightSpotMigrationDependencies
        private set
    var deferredRuntime: com.xmankevin.lightspot.core.startup.deferred.LightSpotDeferredRuntime? = null
        private set

    private var pendingGgufCleanup = false
    private var pendingMmapClearToVersion: Int? = null

    var lastBootstrapResult: MigrationBootstrapResult? = null
        private set

    lateinit var nativeArticleDataStore: NativeArticleDataStore
        private set

    lateinit var articleAutoCacheSettingsDataStore: ArticleAutoCacheSettingsDataStore
        private set
    lateinit var articleInsightDataStore: ArticleInsightDataStore
        private set
    lateinit var topicInsightDataStore: TopicInsightDataStore
        private set
    lateinit var readLaterDataStore: ReadLaterDataStore
        private set
    lateinit var notInterestedDataStore: NotInterestedDataStore
        private set
    lateinit var watchlistDataStore: WatchlistDataStore
        private set
    lateinit var questionBoxDataStore: QuestionBoxDataStore
        private set
    lateinit var briefBuilderDataStore: BriefBuilderDataStore
        private set
    lateinit var readingInsightsDataStore: ReadingInsightsDataStore
        private set
    lateinit var articleInsightRepository: ArticleInsightRepository
        private set

    fun requestArticleDetailSnapshotRebuild(link: String) {
        if (!::articleDetailSnapshotRepository.isInitialized) return
        articleDetailSnapshotRepository.scheduleRebuild(link)
    }


    lateinit var podcastDataStore: PodcastDataStore
        private set
    lateinit var podcastSettingsDataStore: PodcastSettingsDataStore
        private set
    lateinit var volcEngineTtsDataStore: VolcEngineTtsDataStore
        private set
    lateinit var podcastPlaybackController: PodcastPlaybackController
        private set
    /** 主题分类动作唯一实例（进程级 scope）；首页与关注主题页 VM 共用，经 [TopicCoordinator.toasts] 收提示。 */
    val topicCoordinator: com.xmankevin.lightspot.data.insight.topic.TopicCoordinator by lazy {
        com.xmankevin.lightspot.core.graph.assembleTopicCoordinator(this)
    }
    /** PDF 原件识别与译本发布唯一实例：识别锁、发布锁和最近一次识别结果都挂在它上面。 */
    val pdfArticleRepository: com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository by lazy {
        com.xmankevin.lightspot.core.graph.assemblePdfArticleRepository(this)
    }
    /** 播控单写门面唯一实例；UI / VM 只经它读写播客与播放器。 */
    val podcastPlaybackCoordinator: com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator by lazy {
        com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator(
            controller = podcastPlaybackController,
            settings = podcastSettingsDataStore,
            podcasts = podcastDataStore,
        )
    }
    lateinit var podcastPlaybackStateStore: com.xmankevin.lightspot.data.podcast.PodcastPlaybackStateStore
        private set
    lateinit var podcastPlaybackPositionStore: com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
        private set
    lateinit var podcastPlaybackCommandHub: com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandHub
        private set
    lateinit var podcastPlaybackCommandIds: com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandIds
        private set
    lateinit var podcastMediaItemFactory: com.xmankevin.lightspot.data.podcast.PodcastMediaItemFactory
        private set
    lateinit var podcastService: PodcastService
        private set

    fun init(application: Application) {
        val ctx = application.applicationContext
        appContext = ctx
        PreVecKeepAliveGraph.host = PreVecKeepAliveCoordinator(
            appScope = appScope,
            appContext = { if (::appContext.isInitialized) appContext else null },
            startupReady = { startupGate.ready },
            taskQueue = { if (::onDeviceTaskQueue.isInitialized) onDeviceTaskQueue else null },
            inferenceCoordinator = { if (::inferenceTaskCoordinator.isInitialized) inferenceTaskCoordinator else null },
            preVecScheduler = { if (::preVecScheduler.isInitialized) preVecScheduler else null },
            embeddingBackendMode = {
                if (::onDeviceLlmDataStore.isInitialized) onDeviceLlmDataStore.getEmbeddingBackendMode() else null
            },
            ensureKeepAliveOverlay = { force ->
                if (::appContext.isInitialized) {
                    (appContext.applicationContext as? LightSpotApp)?.ensureKeepAliveOverlayIfNeeded(force = force)
                }
            },
            dismissKeepAliveOverlay = {
                if (::appContext.isInitialized) {
                    (appContext.applicationContext as? LightSpotApp)?.dismissKeepAliveOverlayIfShowing()
                }
            },
        )
        InferenceDiskLog.init(ctx)
        com.xmankevin.lightspot.debug.DebugSessionDiskLog.init(ctx)
        com.xmankevin.lightspot.debug.DebugLogcatPump.start()
        ThermalStateMonitor.register(ctx) { status, throttled ->
            resourcePressure.setThermalThrottled(throttled)
            PowerThermalTelemetry.onThermalStatusChanged(status)
        }

        // 版本升级清理：从 < 1.2.0 升级到 1.2.0 时，清理所有槽位的旧 GGUF 模型文件
        val prefs = ctx.getSharedPreferences("app_version", Context.MODE_PRIVATE)
        val lastVersionCode = prefs.getInt("last_version_code", 0)
        val currentVersionCode = BuildConfig.VERSION_CODE
        if (lastVersionCode > 0 && lastVersionCode < 19 && currentVersionCode >= 19) {
            pendingGgufCleanup = true
        }
        lastBootstrapResult = MigrationStateBootstrap.runFromContext(
            context = ctx,
            targetVersion = BuildConfig.VERSION_CODE,
        )
        if (lastBootstrapResult is MigrationBootstrapResult.PersistFailed) {
            android.util.Log.e("AppContainer", "MigrationStateBootstrap persist failed; skip last_version_code write")
        }
        bootstrapStores = com.xmankevin.lightspot.core.startup.bootstrap.LightSpotBootstrapStores(ctx)
        migrationDependencies = com.xmankevin.lightspot.core.startup.migrationdeps.LightSpotMigrationDependencies(bootstrapStores)

        // 尽早创建 feed 磁盘缓存并启动 IO 预热（与下方大量 DataStore 构造并行，缩短 MainActivity 前就绪时间）
        val listStore = com.xmankevin.lightspot.data.prefs.sql.ListSqlStore(ctx)
        feedCacheStore = com.xmankevin.lightspot.data.prefs.FeedCacheDataStore(
            context = ctx,
            db = listStore,
            onItemsSaved = { items, revision -> coldStartFeed.publishFeedCacheWarmup(items, revision) },
        )
        selectedSourceFilterDataStore = SelectedSourceFilterDataStore(ctx)
        processLifecycleCoordinator.preloadSelectedSourceFilter(selectedSourceFilterDataStore)
        anomalyDismissStore = com.xmankevin.lightspot.data.prefs.AnomalyDismissStore(ctx)
        processLifecycleCoordinator.preloadAnomalyDismiss(anomalyDismissStore)
        processLifecycleCoordinator.warmupEarlyFeed(coldStartFeed)

        favoritesDataStore = FavoritesDataStore(ctx, listStore)
        favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, listStore)
        readLinksDataStore = ReadLinksDataStore(ctx, listStore)
        inboxTriageDataStore = InboxTriageDataStore(ctx, listStore)
        processLifecycleCoordinator.preloadInboxSnapshot(inboxTriageDataStore, coldStartFeed)
        processLifecycleCoordinator.preloadSummaryCaches(feedCacheStore)
        vectorizedLinksDataStore = VectorizedLinksDataStore(ctx, listStore)
        deepSeekDataStore = DeepSeekDataStore(ctx)
        rssSourceDataStore = RssSourceDataStore(ctx, listStore)
        WafChallengeHostRegistry.configure(WafChallengeRegistryDataStore(ctx))
        searchHistoryDataStore = SearchHistoryDataStore(ctx, listStore)
        showOriginalDataStore = ShowOriginalDataStore(ctx, listStore)
        showOriginalTitleInListDataStore = ShowOriginalTitleInListDataStore(ctx, listStore)
        imageCacheDataStore = ImageCacheDataStore(ctx)
        imageCacheRepository = DataStoreImageCacheRepository(imageCacheDataStore)
        imageCacheCoordinator = ImageCacheCoordinator(
            resolver = ImageCacheResolver(imageCacheRepository),
            writer = ImageCacheWriter(imageCacheRepository),
            pruner = ImageCachePruner(imageCacheRepository),
        )
        onDeviceLlmDataStore = OnDeviceLlmDataStore(ctx)
        com.xmankevin.lightspot.util.power.PowerThermalTelemetry.updateLiquidGlass(true)
        hdrDisplaySettingsDataStore = com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore(ctx)
        debugAdaptiveSettingsDataStore = com.xmankevin.lightspot.data.prefs.DebugAdaptiveSettingsDataStore(ctx)
        hdrCapabilitiesRepository = com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository(ctx)
        onDeviceLlmManager = OnDeviceLlmManager(
            ctx,
            onDeviceLlmDataStore,
            isLlmTaskRouterInitialized = { isLlmTaskRouterInitialized() },
            openClSerialChunkWarmup = { modelPath, isMainLite ->
                llmTaskRouter.openClSerialChunkWarmupForImport(modelPath, isMainLite)
            },
        )
        openClDeviceSupportCoordinator = com.xmankevin.lightspot.data.llm.engine.OpenClDeviceSupportCoordinator(
            onDeviceLlmDataStore,
        )
        hexagonDeviceSupportCoordinator = com.xmankevin.lightspot.data.llm.engine.HexagonDeviceSupportCoordinator(
            dataStore = onDeviceLlmDataStore,
            nativeLibDir = ctx.applicationInfo.nativeLibraryDir.orEmpty(),
        )
        anomalyWebEnricher = com.xmankevin.lightspot.data.insight.anomaly.AnomalyWebEnricher(
            onDeviceLlmDataStore,
            deepSeekDataStore,
        )
        vectorStore = SqliteVectorStore(ctx)
        notInterestedVectorStore = SqliteVectorStore(
            ctx,
            dbFile = File(ctx.filesDir, "not_interested_vectors/vector_store.db"),
        )
        notInterestedVectorPendingDataStore = NotInterestedVectorPendingDataStore(ctx)
        notInterestedFeedItemSnapshotStore = NotInterestedFeedItemSnapshotStore(ctx, listStore)
        inferenceTaskHistoryDataStore = InferenceTaskHistoryDataStore(ctx, listStore)
        inferenceTaskListFilterDataStore = InferenceTaskListFilterDataStore(ctx)
        topicClassificationDataStore = TopicClassificationDataStore(ctx, listStore)
        aiUserProfileDataStore = AiUserProfileDataStore(ctx)
        aiProfileSettingsDataStore = AiProfileSettingsDataStore(ctx)
        aiProfileDailyGateDataStore = AiProfileDailyGateDataStore(ctx)
        interruptedTaskDataStore = InterruptedTaskDataStore(ctx, listStore)
        nativeArticleDataStore = NativeArticleDataStore(ctx)
        articleAutoCacheSettingsDataStore = ArticleAutoCacheSettingsDataStore(ctx)
        articleInsightDataStore = ArticleInsightDataStore(ctx)
        topicInsightDataStore = TopicInsightDataStore(ctx, listStore)
        readLaterDataStore = ReadLaterDataStore(ctx, listStore)
        notInterestedDataStore = NotInterestedDataStore(ctx, listStore)
        watchlistDataStore = WatchlistDataStore(ctx, listStore)
        questionBoxDataStore = QuestionBoxDataStore(ctx, listStore)
        briefBuilderDataStore = BriefBuilderDataStore(ctx, listStore)
        readingInsightsDataStore = ReadingInsightsDataStore(ctx, listStore)
        articleInsightRepository = ArticleInsightRepository(
            articleInsightDataStore,
            readLinksDataStore,
            runtime = com.xmankevin.lightspot.core.graph.bindArticleInsightRepositoryRuntime(this),
        )
        podcastDataStore = PodcastDataStore(ctx, listStore)
        podcastSettingsDataStore = PodcastSettingsDataStore(ctx)
        volcEngineTtsDataStore = VolcEngineTtsDataStore(ctx)
        podcastPlaybackStateStore = com.xmankevin.lightspot.data.podcast.PodcastPlaybackStateStore()
        podcastPlaybackPositionStore = com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore(
            com.xmankevin.lightspot.data.podcast.SqlPodcastPlaybackPositionStore(ctx, listStore),
        )
        podcastPlaybackCommandHub = com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandHub()
        podcastPlaybackCommandIds = com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandIds()
        podcastMediaItemFactory = com.xmankevin.lightspot.data.podcast.PodcastMediaItemFactory(ctx)
        podcastPlaybackController = PodcastPlaybackController(
            ctx,
            podcastPlaybackStateStore,
            podcastPlaybackCommandHub,
            podcastPlaybackCommandIds,
            podcastSettingsDataStore,
        )

        // 创建推理任务协调器（注入历史存储，任务完成时写入历史）
        inferenceStageRecorder = InferenceStageRecorder()
        inferenceTaskCoordinator = com.xmankevin.lightspot.core.graph.assembleInferenceTaskCoordinator(this)
        foregroundTaskExecutor = ForegroundTaskExecutor(inferenceTaskCoordinator)
        podcastService = PodcastService(
            ctx,
            foregroundTaskExecutor,
            runtime = com.xmankevin.lightspot.core.graph.bindPodcastServiceRuntime(this),
        )
        processLifecycleCoordinator.syncPreVecLanesOnForegroundCount(inferenceTaskCoordinator)
        processLifecycleCoordinator.refreshOpenClSupport(openClDeviceSupportCoordinator)
        processLifecycleCoordinator.refreshHexagonAfterStartupQuiet(hexagonDeviceSupportCoordinator)

        // 创建路由（注入协调器用于进度上报；InferenceTaskCoordinator 实现 InferenceProgressReporter；cloudTaskScope 用于云端任务队尾队列 worker，主题分类合并到队尾执行）
        llmTaskRouter = LlmTaskRouter(
            ctx,
            onDeviceLlmDataStore,
            onDeviceLlmManager,
            onDeviceLlmEngine,
            runtime = com.xmankevin.lightspot.core.graph.bindLlmRouterRuntime(this),
            progressReporter = inferenceTaskCoordinator,
            cloudTaskScope = appScope,
            foregroundTaskExecutor = foregroundTaskExecutor,
            deepSeekDataStore = deepSeekDataStore,
        )
        aiRunners = AiCapabilityRunners.create(llmTaskRouter)
        insightCapabilityCoordinator = InsightCapabilityCoordinator(
            runners = aiRunners,
            router = llmTaskRouter,
            topicInsightStore = topicInsightDataStore,
            readingInsightsStore = readingInsightsDataStore,
            briefBuilderStore = briefBuilderDataStore,
        )
        processLifecycleCoordinator.refreshModelChoiceSnapshot(llmTaskRouter)

        // 口径 A：常驻/预载跟快照（禁止 Main 同步 JNI 抢 g_llm_mutex）
        onDeviceModelResidencyController = com.xmankevin.lightspot.core.graph.assembleOnDeviceModelResidencyController(this)
        processLifecycleCoordinator.startResidencyAfterStartupQuiet(onDeviceModelResidencyController)

        // 方案 A：SUMMARY 用后延迟卸载；驻留开启时跳过。逻辑归 ProcessLifecycleCoordinator，此处只装配。
        val idleUnloadScheduler: (ModelSlot, Boolean) -> kotlinx.coroutines.Job = { slot, summarySucceeded ->
            processLifecycleCoordinator.scheduleIdleUnload(
                slot = slot,
                summarySucceeded = summarySucceeded,
                residency = onDeviceModelResidencyController,
                taskQueue = onDeviceTaskQueue,
                llmManager = onDeviceLlmManager,
                engine = onDeviceLlmEngine,
                coordinator = inferenceTaskCoordinator,
            )
        }

        // 创建任务队列（注入协调器、已中断任务存储与空闲卸载 scheduler）
        onDeviceTaskQueue = OnDeviceTaskQueue(
            ctx,
            inferenceTaskCoordinator,
            interruptedTaskDataStore,
            idleUnloadScheduler = idleUnloadScheduler,
            shouldRetainInferenceService = { PreVecKeepAliveGraph.require().shouldRetainInferenceServiceForPreVectorization() },
            onSharedInferenceServiceStarted = { PreVecKeepAliveGraph.require().refreshPreVectorizationNotificationIfKeepAlive() },
            foregroundTaskExecutor = foregroundTaskExecutor,
            modelResidencyEnabled = {
                ::onDeviceModelResidencyController.isInitialized &&
                    onDeviceModelResidencyController.isCpuResidencyEffective()
            },
            runtime = com.xmankevin.lightspot.core.graph.bindOnDeviceTaskQueueRuntime(this),
        )

        val lastMmapClearedVc = prefs.getInt("last_mmap_cleared_version_code", 0)
        if (currentVersionCode > lastMmapClearedVc) {
            pendingMmapClearToVersion = currentVersionCode
        }

        // D1：应用从后台恢复时若检测到任务卡死，释放引擎以便后续任务干净加载
        onDeviceTaskQueue.onAppResumedStuckCallback = {
            processLifecycleCoordinator.resetEngineAfterStuck(llmTaskRouter)
        }

        semanticSearchHelper = SemanticSearchHelper(
            onDeviceEmbedding,
            vectorStore,
            runtime = com.xmankevin.lightspot.core.graph.bindSemanticSearchRuntime(this),
        )
        val articleDetailSnapshotModule = com.xmankevin.lightspot.core.graph.assembleArticleDetailSnapshotModule(this)
        articleDetailSnapshotRebuildDeps = articleDetailSnapshotModule.rebuildDeps
        articleDetailSnapshotRepository = articleDetailSnapshotModule.repository
        feedRepository = FeedRepository(
            feedCacheStore,
            favoritesDataStore,
            rssSourceDataStore,
            articleDetailSnapshotRepository,
            runtime = com.xmankevin.lightspot.core.graph.bindFeedRepositoryRuntime(this),
        )
        coldStartFeed.ensureColdStartFeedBootstrapStarted()
        ithomeEventRepository = IthomeEventRepository()
        articleContentEngine = ArticleContentEngine(feedRepository)
        processLifecycleCoordinator.warmupRssSources(rssSourceDataStore)
        processLifecycleCoordinator.bootstrapNativeRuntime(ctx)

        // Embedding 改为首次使用时懒加载（ensureEmbeddingLoaded 由语义搜索等调用时触发），不阻塞启动
        
        // 设置 InferenceService 的阶段更新回调
        com.xmankevin.lightspot.service.InferenceService.setupPhaseUpdateCallback(ctx)

        com.xmankevin.lightspot.core.graph.bindEarlyProcessGraphs(this)
        preVecScheduler = com.xmankevin.lightspot.core.graph.createBoundPreVecScheduler()
        com.xmankevin.lightspot.core.graph.bindSchedulerProcessGraphs(this)
        aiProfileScheduler = com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler(
            foregroundTaskExecutor = foregroundTaskExecutor,
            settingsProvider = { aiProfileSettingsDataStore.getSnapshot() },
            onAutoIncrementRecorded = { aiProfileSettingsDataStore.recordAutoIncrementToday() },
        )
        com.xmankevin.lightspot.core.graph.bindLateProcessGraphs(this)
        homeForegroundSchedulingContextBridge = HomeForegroundSchedulingContextBridge()
        aiInsightBatchScheduler = AiInsightBatchScheduler(
            coordinator = inferenceTaskCoordinator,
            foregroundTaskExecutor = foregroundTaskExecutor,
            contextBridge = homeForegroundSchedulingContextBridge,
            articleInsightRepository = articleInsightRepository,
            readLinksDataStore = readLinksDataStore,
            runtime = com.xmankevin.lightspot.core.graph.bindAiInsightBatchSchedulerRuntime(this),
        )
        registerHomeForegroundResumeProviders(
            contextBridge = homeForegroundSchedulingContextBridge,
            aiInsightBatchScheduler = aiInsightBatchScheduler,
        )
        cleanupCancel.registerCancelAiInsightBatchHandler {
            aiInsightBatchScheduler.cancelFromCleanup()
        }
        aiProfileReadingFactsWriter = AiProfileReadingFactsWriter(
            readLinksDataStore = readLinksDataStore,
            inboxTriageDataStore = inboxTriageDataStore,
            favoritesDataStore = favoritesDataStore,
            aiProfileScheduler = aiProfileScheduler,
            aiUserProfileDataStore = aiUserProfileDataStore,
        )
        cleanupCancel.registerCancelAiProfileHandler {
            aiProfileScheduler.cancelRunningFromCleanup()
        }
        // L1 门控 → 调度器编排：模式转移与解锁重试统一经 Listener 转发（见 bindPreVecRunModeGateListener）。
        com.xmankevin.lightspot.core.graph.bindPreVecRunModeGateListener(this)
        processLifecycleCoordinator.bindPreVecGatesToSettings(onDeviceLlmDataStore)
        preVecScheduler.startMainLoop()
        PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive()
        migrationEngine = com.xmankevin.lightspot.core.graph.assembleMigrationEngine(this)
        migrationEngine.primeColdStartIfAlreadyTerminal()
    }

    fun requestMigrationThenDeferredRuntime() {
        processLifecycleCoordinator.runMigrationThenBootstrapFeed(migrationEngine, coldStartFeed)
    }

    @Synchronized
    fun startDeferredRuntime(token: com.xmankevin.lightspot.core.startup.StartupReadyToken) {
        val ready = startupGate.requireReady()
        require(token.nonce == ready.nonce) { "StartupReadyToken 无效或伪造" }
        if (deferredRuntime != null) return
        val runtime = com.xmankevin.lightspot.core.startup.deferred.LightSpotDeferredRuntime(
            token,
            processLifecycleCoordinator,
            appContext,
            clearAllMmapCache = { llmTaskRouter.clearAllMmapCache() },
        )
        deferredRuntime = runtime
        val gguf = pendingGgufCleanup
        pendingGgufCleanup = false
        val mmapTo = pendingMmapClearToVersion
        pendingMmapClearToVersion = null
        runtime.runPendingUpgradeWork(gguf, mmapTo)
        processLifecycleCoordinator.loadFullFeedAfterHomeFirstFrame(coldStartFeed)
    }
    private val _appResumedFlow = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)
    val appResumedFlow: SharedFlow<Unit> = _appResumedFlow.asSharedFlow()
    fun onAppResumed() {
        if (::onDeviceTaskQueue.isInitialized) onDeviceTaskQueue.onAppResumed()
        processLifecycleCoordinator.emitAppResumed(_appResumedFlow)
    }
}
