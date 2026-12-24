package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileGraph
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileRuntime
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchRuntime
import com.xmankevin.lightspot.data.llm.engine.LlmEngineAccess
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchGraph
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchSchedulerRuntime
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerRuntime
import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessGraph
import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessRuntime
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityGraph
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityRuntime
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeGraph
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRuntime
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionRuntime
import com.xmankevin.lightspot.data.llm.orchestration.InferenceQueueBindingsGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceQueueBindingsRuntime
import com.xmankevin.lightspot.data.llm.orchestration.LlmRouterFlags
import com.xmankevin.lightspot.data.llm.orchestration.LlmRouterRuntime
import com.xmankevin.lightspot.data.llm.orchestration.OnDeviceTaskQueueRuntime
import com.xmankevin.lightspot.data.llm.orchestration.PreVecHistoryWriterGraph
import com.xmankevin.lightspot.data.llm.orchestration.PreVecHistoryWriterRuntime
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksGraph
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksRuntime
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecLaneHost
import com.xmankevin.lightspot.data.llm.prevec.PreVecNotifierHost
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.prevec.PreVecSchedulerHost

/*
 * 端侧 LLM 域（data/llm）进程级 Graph 装配：预向量化 / 路由 / 队列 / 前台能力 / 画像 / 语义搜索。
 * 函数体只做「从 [AppContainer] 取值 → 构造 XxxRuntime / 赋给 XxxGraph」；data 层不再认识 AppContainer。
 */

/** 装配入口：只收 container 参数，不写 AppContainer 点号直读。 */
internal fun bindPreVecDependencies(container: AppContainer) {
    PreVecGraph.stores = PreVecSchedulerHost(
        feedRepository = container.feedRepository,
        favoritesDataStore = container.favoritesDataStore,
        vectorizedLinksDataStore = container.vectorizedLinksDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        notInterestedDataStore = container.notInterestedDataStore,
        notInterestedVectorStore = container.notInterestedVectorStore,
        notInterestedVectorPendingDataStore = container.notInterestedVectorPendingDataStore,
        notInterestedFeedItemSnapshotStore = container.notInterestedFeedItemSnapshotStore,
        vectorStore = container.vectorStore,
        rssSourceDataStore = container.rssSourceDataStore,
        aiUserProfileDataStore = container.aiUserProfileDataStore,
        llmTaskRouter = container.llmTaskRouter,
        onDeviceLlmManager = container.onDeviceLlmManager,
        onDeviceLlmDataStore = container.onDeviceLlmDataStore,
        semanticSearchHelper = container.semanticSearchHelper,
    )
    PreVecGraph.runtime = PreVecLaneHost(
        onDeviceTaskQueue = container.onDeviceTaskQueue,
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        onDeviceEmbedding = container.onDeviceEmbedding,
        appScope = container.appScope,
        appContext = container.appContext,
        backgroundPreVectorizationState = PreVecKeepAliveGraph.require().backgroundPreVectorizationState,
        uiPerformanceProtected = container.uiPerformanceProtected,
        aiProfileScheduler = {
            if (container.isAiProfileSchedulerInitialized()) container.aiProfileScheduler else null
        },
        isOnDeviceTaskQueueInitialized = { container.isOnDeviceTaskQueueInitialized() },
        isInferenceTaskCoordinatorInitialized = { container.isInferenceTaskCoordinatorInitialized() },
        isMainLlmModelLoadActive = { PreVecKeepAliveGraph.require().isMainLlmModelLoadActive() },
        hasActiveBackgroundPreVectorizationWork = { PreVecKeepAliveGraph.require().hasActiveBackgroundPreVectorizationWork() },
        isPreVectorizationEmbeddingLoadActive = { PreVecKeepAliveGraph.require().isPreVectorizationEmbeddingLoadActive() },
        isPreVectorizationEncodeActive = { PreVecKeepAliveGraph.require().isPreVectorizationEncodeActive() },
        isPreVectorizationGateWaitActive = { PreVecKeepAliveGraph.require().isPreVectorizationGateWaitActive() },
    )
    PreVecGraph.notifier = PreVecNotifierHost(
        shouldHoldKeepAliveOverlayNow = { PreVecKeepAliveGraph.require().shouldHoldKeepAliveOverlayNow() },
        isPreVecSchedulerInitialized = { container.isPreVecSchedulerInitialized() },
        onBecameInteractive = {
            PreVecKeepAliveGraph.require().dismissSharedInferenceNotificationWhenInteractive()
            container.coldStartFeed.refreshFeedCacheWarmup()
            PreVecKeepAliveGraph.require().emitPreVectorizationForegroundResume()
        },
        setUiPerformanceProtected = { container.setUiPerformanceProtected(it) },
        armPreVectorizationBackgroundKeepAlive = { PreVecKeepAliveGraph.require().armPreVectorizationBackgroundKeepAlive() },
        disarmPreVectorizationBackgroundKeepAlive = { PreVecKeepAliveGraph.require().disarmPreVectorizationBackgroundKeepAlive() },
        refreshPreVectorizationPipelineLabelsForConfiguredMode = {
            PreVecKeepAliveGraph.require().refreshPreVectorizationPipelineLabelsForConfiguredMode()
        },
        updateBackgroundPreVectorizationState = { PreVecKeepAliveGraph.require().updateBackgroundPreVectorizationState(it) },
        applyPreVectorizationScheduleForCurrentUi = { task, enhancement ->
            PreVecKeepAliveGraph.require().applyPreVectorizationScheduleForCurrentUi(task, enhancement)
        },
        setPreVectorizationEmbeddingLoadActive = { PreVecKeepAliveGraph.require().setPreVectorizationEmbeddingLoadActive(it) },
        setPreVectorizationEncodeActive = { PreVecKeepAliveGraph.require().setPreVectorizationEncodeActive(it) },
        setPreVectorizationGateWaitActive = { PreVecKeepAliveGraph.require().setPreVectorizationGateWaitActive(it) },
        syncPreVectorizationLaneStatusesForCurrentUi = {
            PreVecKeepAliveGraph.require().syncPreVectorizationLaneStatusesForCurrentUi()
        },
        refreshPreVectorizationNotificationIfKeepAlive = {
            PreVecKeepAliveGraph.require().refreshPreVectorizationNotificationIfKeepAlive()
        },
        syncPreVectorizationBackgroundKeepAlive = { PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive() },
    )
}

/** 须在 [bindPreVecDependencies] 之后调用：用已装配的 stores / runtime / notifier 创建调度器并登记到 [PreVecGraph]。 */
internal fun createBoundPreVecScheduler(): PreVecScheduler {
    val scheduler = PreVecScheduler(
        PreVecGraph.requireStores(),
        PreVecGraph.requireRuntime(),
        PreVecGraph.requireNotifier(),
    )
    PreVecGraph.scheduler = scheduler
    return scheduler
}

internal fun bindAiProfileRuntime(container: AppContainer) {
    AiProfileGraph.runtime = AiProfileRuntime(
        appScope = container.appScope,
        appContext = container.appContext,
        aiUserProfileDataStore = container.aiUserProfileDataStore,
        llmTaskRouter = container.llmTaskRouter,
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        onDeviceTaskQueue = container.onDeviceTaskQueue,
        backgroundPreVectorizationState = PreVecKeepAliveGraph.require().backgroundPreVectorizationState,
        topicClassificationDataStore = container.topicClassificationDataStore,
        notInterestedDataStore = container.notInterestedDataStore,
        favoritesDataStore = container.favoritesDataStore,
        notInterestedVectorStore = container.notInterestedVectorStore,
        readingInsightsDataStore = container.readingInsightsDataStore,
        readLaterDataStore = container.readLaterDataStore,
        podcastDataStore = container.podcastDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
    )
}

internal fun bindSemanticSearchRuntime(container: AppContainer): SemanticSearchRuntime =
    SemanticSearchRuntime(
        llmTaskRouter = container.llmTaskRouter,
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        uiPerformanceProtected = container.uiPerformanceProtected,
        setPreVectorizationEncodeActive = { PreVecKeepAliveGraph.require().setPreVectorizationEncodeActive(it) },
        touchPreVectorizationNativeEncodeStarted = { PreVecKeepAliveGraph.require().touchPreVectorizationNativeEncodeStarted() },
        onPreVectorizationItemsEncoded = { phase, count ->
            PreVecKeepAliveGraph.require().onPreVectorizationItemsEncoded(phase, count)
        },
        refreshPreVectorizationNotificationIfKeepAlive = {
            PreVecKeepAliveGraph.require().refreshPreVectorizationNotificationIfKeepAlive()
        },
    )

internal fun bindAiInsightBatchSchedulerRuntime(container: AppContainer): AiInsightBatchSchedulerRuntime {
    val runtime = AiInsightBatchSchedulerRuntime(
        appScope = container.appScope,
        articleInsightDataStore = container.articleInsightDataStore,
        onDeviceTaskQueue = container.onDeviceTaskQueue,
        llmTaskRouter = container.llmTaskRouter,
        favoritesDataStore = container.favoritesDataStore,
        inboxTriageDataStore = container.inboxTriageDataStore,
    )
    AiInsightBatchGraph.runtime = runtime
    return runtime
}

internal fun bindAiRunnerRuntime(container: AppContainer) {
    val router = container.llmTaskRouter
    AiRunnerGraph.runtime = AiRunnerRuntime(
        engineAccess = LlmEngineAccess(
            context = router.context,
            dataStore = router.dataStore,
            engine = router.engine,
            manager = router.manager,
            progressReporter = router.progressReporter,
            cloudTaskScope = router.cloudTaskScope,
            activeAiSummaryTaskCount = router.activeAiSummaryTaskCount,
            lastLoadedSummaryUsedMainLite = router.lastLoadedSummaryUsedMainLite,
            lastLoadedMmapDir = router.lastLoadedMmapDir,
        ),
        topicClassificationDataStore = container.topicClassificationDataStore,
        inboxTriageDataStore = container.inboxTriageDataStore,
        notInterestedDataStore = container.notInterestedDataStore,
        favoritesDataStore = container.favoritesDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        resourcePressureState = container.resourcePressureState,
        consumeTranslationLowMemoryFallback = { container.translationNotify.consumeTranslationLowMemoryFallback() },
        isAiProfileSchedulerInitialized = { container.isAiProfileSchedulerInitialized() },
        onDeviceTaskQueueProvider = { container.onDeviceTaskQueue },
        feedRepositoryProvider = { container.feedRepository },
        aiProfileSchedulerProvider = { container.aiProfileScheduler },
    )
}

internal fun bindEmbeddingAccessRuntime(container: AppContainer) {
    EmbeddingAccessGraph.runtime = EmbeddingAccessRuntime(
        onDeviceLlmDataStore = container.onDeviceLlmDataStore,
        vectorStore = container.vectorStore,
        onDeviceEmbedding = container.onDeviceEmbedding,
        onDeviceModelResidencyControllerProvider = { container.onDeviceModelResidencyController },
        resourcePressureState = container.resourcePressureState,
    )
}

internal fun bindForegroundCapabilityRuntime(container: AppContainer) {
    ForegroundCapabilityGraph.runtime = ForegroundCapabilityRuntime(
        coordinatorInit = { container.isInferenceTaskCoordinatorInitialized() },
        coordinator = { container.inferenceTaskCoordinator },
        inboxTriageDataStore = container.inboxTriageDataStore,
        articleInsightRepository = container.articleInsightRepository,
        routerInit = { container.isLlmTaskRouterInitialized() },
        router = { container.llmTaskRouter },
        queueInit = { container.isOnDeviceTaskQueueInitialized() },
        queue = { container.onDeviceTaskQueue },
    )
}

internal fun bindForegroundWorkResumeRuntime(container: AppContainer) {
    ForegroundWorkResumeGraph.runtime = ForegroundWorkResumeRuntime(
        appScope = container.appScope,
        inboxTriageDataStore = container.inboxTriageDataStore,
        articleInsightDataStore = container.articleInsightDataStore,
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        llmTaskRouter = container.llmTaskRouter,
        aiProfileScheduler = container.aiProfileScheduler,
        isAiProfileSchedulerInitialized = { container.isAiProfileSchedulerInitialized() },
        isInferenceTaskCoordinatorInitialized = { container.isInferenceTaskCoordinatorInitialized() },
        isLlmTaskRouterInitialized = { container.isLlmTaskRouterInitialized() },
        resumeAiProfilePendingIfAny = { container.resumeAiProfilePendingIfAny() },
        requestCancelAiProfileFromCleanup = { container.cleanupCancel.requestCancelAiProfileFromCleanup() },
        inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
        isOnDeviceTaskQueueInitialized = { container.isOnDeviceTaskQueueInitialized() },
        isPreVecSchedulerInitialized = { container.isPreVecSchedulerInitialized() },
        preVecSchedulerProvider = { container.preVecScheduler },
    )
}

internal fun bindInferenceExecutionRuntime(container: AppContainer) {
    InferenceExecutionGraph.runtime = InferenceExecutionRuntime(
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        inferenceStageRecorder = container.inferenceStageRecorder,
        appContext = container.appContext,
    )
}

internal fun bindInferenceQueueBindingsRuntime(container: AppContainer) {
    InferenceQueueBindingsGraph.runtime = InferenceQueueBindingsRuntime(
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        backgroundPreVectorizationListStructure = PreVecKeepAliveGraph.require().backgroundPreVectorizationListStructure,
        backgroundPreVectorizationState = PreVecKeepAliveGraph.require().backgroundPreVectorizationState,
    )
}

internal fun bindLlmRouterRuntime(container: AppContainer): LlmRouterRuntime =
    LlmRouterRuntime(
        flags = LlmRouterFlags(
            syncPreVectorizationBackgroundKeepAlive = { PreVecKeepAliveGraph.require().syncPreVectorizationBackgroundKeepAlive() },
            setMainLlmModelLoadActive = { PreVecKeepAliveGraph.require().setMainLlmModelLoadActive(it) },
            isPreVecSchedulerInitialized = { container.isPreVecSchedulerInitialized() },
            isPreVectorizationEncodeActive = { PreVecKeepAliveGraph.require().isPreVectorizationEncodeActive() },
            isPreVectorizationEmbeddingLoadActive = { PreVecKeepAliveGraph.require().isPreVectorizationEmbeddingLoadActive() },
            isOnDeviceTaskQueueInitialized = { container.isOnDeviceTaskQueueInitialized() },
            setPreVectorizationEmbeddingLoadActive = { PreVecKeepAliveGraph.require().setPreVectorizationEmbeddingLoadActive(it) },
            refreshPreVectorizationNotificationIfKeepAlive = {
                PreVecKeepAliveGraph.require().refreshPreVectorizationNotificationIfKeepAlive()
            },
            setLlmSettingsModelLoadInProgress = { container.setLlmSettingsModelLoadInProgress(it) },
            uiPerformanceProtected = container.uiPerformanceProtected,
            llmSettingsModelLoadInProgress = container.llmSettingsModelLoadInProgress,
            resourcePressureState = container.resourcePressureState,
        ),
        onDeviceTaskQueueProvider = { container.onDeviceTaskQueue },
        preVecSchedulerProvider = { container.preVecScheduler },
        residencyProvider = { container.onDeviceModelResidencyController },
        uiPerformanceCoordinator = container.uiPerformanceCoordinator,
        deepSeekDataStore = container.deepSeekDataStore,
    )

internal fun bindOnDeviceTaskQueueRuntime(container: AppContainer): OnDeviceTaskQueueRuntime =
    OnDeviceTaskQueueRuntime(
        isInferenceTaskCoordinatorInitialized = { container.isInferenceTaskCoordinatorInitialized() },
        syncPreVectorizationLaneStatusesForCurrentUi = {
            PreVecKeepAliveGraph.require().syncPreVectorizationLaneStatusesForCurrentUi()
        },
        isOnDeviceModelResidencyControllerInitialized = {
            container.isOnDeviceModelResidencyControllerInitialized()
        },
        onDeviceModelResidencyControllerProvider = { container.onDeviceModelResidencyController },
        releaseInferenceServiceIfIdle = { PreVecKeepAliveGraph.require().releaseInferenceServiceIfIdle() },
    )

internal fun bindPreVecHistoryWriterRuntime(container: AppContainer) {
    PreVecHistoryWriterGraph.runtime = PreVecHistoryWriterRuntime(
        backgroundPreVectorizationState = PreVecKeepAliveGraph.require().backgroundPreVectorizationState,
        inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
        llmTaskRouter = container.llmTaskRouter,
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        updateBackgroundPreVectorizationState = { PreVecKeepAliveGraph.require().updateBackgroundPreVectorizationState(it) },
    )
}

internal fun bindProcessHooksRuntime(container: AppContainer) {
    ProcessHooksGraph.runtime = ProcessHooksRuntime(
        requestArticleDetailSnapshotRebuild = { container.requestArticleDetailSnapshotRebuild(it) },
        isLlmTaskRouterInitialized = { container.isLlmTaskRouterInitialized() },
        isInferenceTaskCoordinatorInitialized = { container.isInferenceTaskCoordinatorInitialized() },
        llmTaskRouterProvider = { container.llmTaskRouter },
        migrationEngineProvider = { container.migrationEngine },
    )
}

/** 进程级纠偏：无 DeepSeek/火山/端侧时，自动改运行方式或关开关。 */
internal fun bindAiCapabilityRunModeCoordinator(container: AppContainer) {
    com.xmankevin.lightspot.data.prefs.AiCapabilityRunModeCoordinator.startObserving(
        scope = container.appScope,
        ioDispatcher = kotlinx.coroutines.Dispatchers.IO,
        deepSeekDataStore = container.deepSeekDataStore,
        volcEngineTtsDataStore = container.volcEngineTtsDataStore,
        onDeviceLlmManager = container.onDeviceLlmManager,
        onDeviceLlmDataStore = container.onDeviceLlmDataStore,
    )
}
