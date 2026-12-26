package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleReloadUiMessages
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.favorite.FavoriteSummaryCoordinator
import com.xmankevin.lightspot.data.remote.SummaryCloudModelDisplayLabels
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_OTHER
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageBlockingAiInsightInQueue
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryTaskPolicy
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkRunPendingStore
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.favorite.NotInterestedIngestCoordinator
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageCoordinator
import com.xmankevin.lightspot.data.llm.translate.TranslationCoordinator
import com.xmankevin.lightspot.data.llm.translate.translatedBodyToHtml
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.summary.SummaryCoordinator
import com.xmankevin.lightspot.data.prefs.HomeFeedFilterPeek
internal fun translationBodyToPreWrapHtml(plain: String): String = translatedBodyToHtml(plain)
internal const val TAG = "LS.Home.Session"
internal const val PREVEC_TAG = "LightSpot/VectorPrecompute"
@OptIn(FlowPreview::class)
class HomeFeedViewModel(
    internal val deps: HomeViewModelDependencies,
    internal val savedStateHandle: SavedStateHandle,
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    val homeSearch: HomeSearchViewModel,
    internal val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    internal val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    internal val articleSessionState = articleSession.sessionWriter
    internal val articleSessionFlow = articleSession.session

    /** Factory 注入的首屏分组（创建时已就绪）。 */
    val coldStartFeedSectionsSeed: Pair<List<Pair<String, List<FeedItem>>>, List<String>>? =
        deps.coldStart.coldStartFeedSectionsSeed

    internal val exceptionHandler = CoroutineExceptionHandler { _, t -> Log.e(TAG, "Unhandled", t) }

    internal val feedRepo get() = deps.feed.feedRepository
    internal val llmTaskRouter get() = deps.llm.llmTaskRouter
    internal val aiRunners get() = deps.llm.aiRunners
    internal val onDeviceTaskQueue get() = deps.llm.onDeviceTaskQueue
    internal val inferenceTaskCoordinator get() = deps.llm.inferenceTaskCoordinator
    internal val favoritesDataStore get() = deps.library.favoritesDataStore
    internal val readLinksDataStore get() = deps.library.readLinksDataStore
    internal val deepSeekDataStore get() = deps.library.deepSeekDataStore
    internal val showOriginalDataStore get() = deps.library.showOriginalDataStore
    internal val showOriginalTitleInListDataStore get() = deps.library.showOriginalTitleInListDataStore
    internal val favoriteAutoSummaryDataStore get() = deps.library.favoriteAutoSummaryDataStore
    internal val searchHistoryDataStore get() = deps.library.searchHistoryDataStore
    internal val selectedSourceFilterDataStore get() = deps.feed.selectedSourceFilterDataStore

    internal fun triggerIncrementalPreVectorization() = deps.feed.preVecScheduler.triggerIncremental()

    internal fun triggerPreVectorizationAfterFavoriteSummary(links: Set<String> = emptySet()) =
        deps.feed.preVecScheduler.triggerAfterFavoriteSummary(links)

    internal fun schedulePreVectorizationForItems(items: List<FeedItem>) =
        deps.feed.preVecScheduler.scheduleForItems(items)

    internal var lastDisplayCopyBackfillLinks: List<String> = emptyList()
    internal var firstDisplayCopyReadOnlyDone: Boolean = false
    internal val initialWarmedFeedItems = deps.coldStart.coldStartFeedItems
    internal var lastLoadedFeedCacheRevision: Long = initialFeedCacheRevisionHint()
    internal var lastLoadedFeedCacheSignature: String = initialFeedCacheSignatureHint()
    internal val _state = MutableStateFlow(
        HomeUiState(
            feed = FeedState(
                items = initialWarmedFeedItems,
                isLoading = initialWarmedFeedItems.isEmpty(),
            ).withSavedHomeFilter(deps.coldStart.coldStartHomeFeedFilter),
            displayCopy = buildInitialDisplayCopyForFeed(deps.coldStart.coldStartFormattedTitles),
        ),
    )
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val feedState: StateFlow<FeedState> = _state.map { it.feed }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _state.value.feed)
    val searchHelper get() = homeSearch.coordinator
    val summaryState: StateFlow<SummaryState> get() = summaryHelper.state
    val displayCopyState: StateFlow<DisplayCopyState> = _state.map { it.displayCopy }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), _state.value.displayCopy)
    val toastState: StateFlow<ToastFields> = _state.map {
        ToastFields(
            it.favoriteToastMessage,
            it.toastMessage,
            it.favoriteAutoSummaryGenerating,
            it.favoriteAutoSummarySkipReason
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ToastFields())

    /** 关注主题页数据预热，避免 TopicClassificationScreen 首次组合时同步 I/O 卡顿 */
    val topicClassificationTagToTopic: StateFlow<Map<String, String>> = deps.insight.topicClassificationDataStore.tagToTopic.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val topicClassificationCustomTopics: StateFlow<Set<String>> = deps.insight.topicClassificationDataStore.customTopics.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val topicClassificationHiddenTags: StateFlow<Set<String>> = deps.insight.topicClassificationDataStore.hiddenTags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** 选择标签面板能否按主题分组：分类已完成且「AI 分类」未关闭（Screen 只订本切片）。 */
    val topicTagPanelUsesTopics: StateFlow<Boolean> = topicTagPanelUsesTopicsFlow(deps)
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 首页 AI 画像快照（Screen 只订本切片，不直读 DataStore）。 */
    val aiUserProfile: StateFlow<AiUserProfile?> = deps.insight.aiUserProfileDataStore.profileFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 首页 AI 速览 reschedule pending（Screen 只订本切片，不直读 DataStore）。 */
    val aiInsightReschedulePending: StateFlow<Boolean> = deps.insight.articleInsightDataStore.rescheduleBatchPendingFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 任一首页 batch slot 仍有 runPending（Screen 只订本切片，不直读门面）。 */
    val homeBatchRunPending: StateFlow<Boolean> = ForegroundWorkRunPendingStore.anyHomeBatchPendingFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 分流 runPending（上一轮没收尾时由分流协调器的自动驱动续跑）。 */
    internal val inboxTriageRunPending: StateFlow<Boolean> = deps.process.inboxTriageDataStore.runPendingFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    internal val _pullTriageFollowPending = MutableStateFlow(false)
    /** 刷新结束前：还在判断这次要不要接着走分流。 */
    val pullTriageFollowPending: StateFlow<Boolean> = _pullTriageFollowPending.asStateFlow()
    internal val _pullTriageFollow = MutableStateFlow(false)
    /**
     * 这次刷新之后，胶囊要接上分流阶段。
     * 这一轮分流结束就必须清掉。退后台时界面收不到 running 的上升沿，旗标还停在 true 会让回前台的胶囊一直停在「正在刷新分流」。
     */
    val pullTriageFollow: StateFlow<Boolean> = _pullTriageFollow.asStateFlow()
    /** 每一轮分流 collect 结束时写成那一轮的触发代号。刷新跟随用它判断「要等的那轮已经结束」，不靠界面有没有看见 running。 */
    internal val triageRunFinishedGeneration = MutableStateFlow(0L)
    internal val pullTriageFollowArm = AtomicLong(0L)
    /** 当前这面跟随旗标绑的是哪一轮、哪一次刷新。旧轮结束不得清掉新一轮。 */
    internal val pullTriageFollowBoundGeneration = AtomicLong(0L)
    internal val pullTriageFollowBoundArm = AtomicLong(0L)
    internal val _pullTriageCancelled = MutableStateFlow(false)
    /** 用户在分流阶段取消了这次刷新后面的 AI 分流。 */
    val pullTriageCancelled: StateFlow<Boolean> = _pullTriageCancelled.asStateFlow()

    /** 展开了证据链的异常组。只活在这次进程里。 */
    internal val expandedEvidenceHeaps = MutableStateFlow<Set<String>>(emptySet())

    fun toggleAnomalyEvidenceFold(heapId: String) {
        expandedEvidenceHeaps.update { current ->
            if (heapId in current) current - heapId else current + heapId
        }
    }

    /** 稍后读整表（Screen 不直读 DataStore；仅分流「稍后」子组 collect）。 */
    val readLaterEntries: StateFlow<Map<String, ReadLaterEntry>> = deps.library.readLaterDataStore.allEntriesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** 有关联已生成文章播客的资讯 link 集合，用于卡片展示「播客」标签；随播客数据增删自动更新，播客缓存清掉后自动移除。 */
    internal val _articlePodcastLinksState = MutableStateFlow<Set<String>>(emptySet())
    val articlePodcastLinksState: StateFlow<Set<String>> = _articlePodcastLinksState.asStateFlow()

    val pendingNotInterestedRequest get() = favoriteActions.pendingNotInterestedRequest

    // —— 首页列表侧 AI 速览切片（卡片字段 / L2 列表）——
    val articleInsightsAll = deps.insight.articleInsightDataStore.allEntriesFlow
    internal fun observeArticleInsightCardFields(link: String): Flow<ArticleInsightCardFields?> =
        deps.insight.articleInsightDataStore.observe(link)
            .map { insight ->
                insight?.let {
                    ArticleInsightCardFields(
                        quickReadSummary = it.quickConclusion,
                        relevanceReason = it.relevanceReason,
                        changeSummary = it.changeSummary,
                    )
                }
            }
            .distinctUntilChanged()

    suspend fun getCachedFeedItemsOnly(): List<FeedItem> = feedRepo.getCachedOnly()

    internal var hasAutoRefreshed = false

    internal var refreshJob: Job? = null
    internal var lastRefreshCompletedAt: Long = 0L
    internal var favoriteGeneratingLinks: Set<String> = emptySet()

    internal fun markFavoriteGenerating(link: String, generating: Boolean) {
        favoriteGeneratingLinks = FavoriteSummaryTaskPolicy.applyLinkGenerating(
            favoriteGeneratingLinks,
            link,
            generating,
        )
    }

    internal fun HomeUiState.withFavoriteGenerating(): HomeUiState = copy(
        favoriteAutoSummaryGenerating = FavoriteSummaryTaskPolicy.uiGenerating(
            favoriteGeneratingLinks,
            articleSessionState.value.article.selectedArticle?.link,
        ),
    )
    /** 连续空输出计数，用于退避策略：达到 3 次后停止自动重试 */
    internal val emptyOutputCounts = mutableMapOf<String, Int>()
    /**
     * 收藏摘要重试冷却：link → 上次 runSilentAutoSummaryIfNeeded 启动的时间戳。
     *
     * 场景：收藏任务失败写入 FAV_AUTO_FAIL_OTHER 后，[com.xmankevin.lightspot.data.article.ArticleSessionCoordinator.openArticle] 每次打开文章都会自动
     * 调用 runSilentAutoSummaryIfNeeded；若用户连续进出同一篇失败文章，会反复跑 ~30s 的端侧推理。
     * 加 30s 冷却窗避免短时间内重复触发；达到 3 次 EMPTY_OUTPUT 的硬停逻辑仍在 [emptyOutputCounts] 控制。
     */
    internal val silentAutoSummaryLastTriggerMs = mutableMapOf<String, Long>()
    internal val SILENT_AUTO_SUMMARY_RETRY_COOLDOWN_MS = 30_000L
    /** 启动与恢复共用一次检查；临时准入失败时释放，允许下次恢复再查。 */
    internal var yesterdayCheckTriggered: Boolean = false

    /** 转场保护窗内挂起的已读集合；转场结束后 flush 到列表 state（Phase D decouple）。 */
    @Volatile
    internal var pendingReadLinksForUi: Set<String>? = null

    /** 转场保护窗内挂起的 feed 缓存 revision；结束后 flush，避免与文章进场叠帧。 */
    @Volatile
    internal var pendingFeedCacheWarmupMeta: FeedCacheWarmupCoordinator.WarmupMeta? = null

    /** 刷新完成但用户仍在滑动时挂起的全量列表替换。 */
    @Volatile
    internal var pendingFeedRefreshItems: List<FeedItem>? = null
    internal var pendingFeedRefreshFlushJob: Job? = null
    @Volatile
    internal var homeFeedListScrollInProgress: Boolean = false
    /** 完整磁盘/刷新缓存；滑动中不写进 Compose，空闲后整表进 LazyColumn 虚拟化。分流候选也按它算（见 [feedItemsForWork]）。 */
    internal val completeFeedItemsFlow = MutableStateFlow<List<FeedItem>>(emptyList())
    internal var completeFeedItems: List<FeedItem>
        get() = completeFeedItemsFlow.value
        set(value) {
            completeFeedItemsFlow.value = value
        }
    /** 分流从 running→idle 的 elapsedRealtime 时间戳；用于 6.6 idle detection（速览放行窗）。 */
    internal var triageIdleSinceElapsedMs: Long = SystemClock.elapsedRealtime()
    internal var lastTriageRunning: Boolean = false

    internal val inboxTriageIgnoreDoneNextRun = AtomicBoolean(false)
    /** 每次重算可见分组领一个号；落屏时号已过期（后面又起了一次重算）就让给新的那次。 */
    internal val visibleHeapsComputeSeq = java.util.concurrent.atomic.AtomicLong()

    /** 快照就绪前被跳过的昨日简报检查原因；就绪后补一次。 */
    internal var yesterdayCheckAwaitingSnapshot: String? = null

    // 首帧沿用冷启动恢复的列表模式；快照没就绪时不按默认关闭打成普通列表，由分流选择流校正。
    private val triageEnabledAtStart = !llmTaskRouter.modelChoiceSnapshotReady.value ||
        !llmTaskRouter.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE)

    internal val _inboxTriageUiState = MutableStateFlow(
        InboxTriageUiState(
            capabilityEnabled = triageEnabledAtStart,
            listMode = deps.coldStart.coldStartHomeListMode.orOrdinaryIfDisabled(triageEnabledAtStart),
            heapRecords = deps.coldStart.coldStartHeapRecords,
            anomalyAlerts = deps.coldStart.coldStartAnomalyAlerts,
            anomalyReadSignatures = deps.coldStart.coldStartAnomalyReadSignatures,
            restoreFinished = deps.coldStart.coldStartInboxRestoreReady,
            lastAutoBumpKey = deps.coldStart.coldStartLastAutoBumpKey,
            userRules = deps.coldStart.coldStartUserRules,
        ),
    )
    val inboxTriageUiState: StateFlow<InboxTriageUiState> = _inboxTriageUiState.asStateFlow()

    internal val triageDoneLinksState = MutableStateFlow<Set<String>>(emptySet())
    /** 分流完成 link 集合（Screen 只订本切片，不直读 DataStore）。 */
    val triageDoneLinks: StateFlow<Set<String>> = triageDoneLinksState.asStateFlow()

    internal val inboxTriage = InboxTriageCoordinator(
        llmTaskRouter, deps.process.inboxTriageDataStore, viewModelScope, exceptionHandler,
        { _inboxTriageUiState.value.capabilityEnabled },
        { _inboxTriageUiState.value.running },
        { _inboxTriageUiState.value.lastAutoBumpKey },
        { key -> _inboxTriageUiState.update { it.copy(lastAutoBumpKey = key) } },
        { key ->
            _inboxTriageUiState.update {
                if (it.lastAutoBumpKey == key) it.copy(lastAutoBumpKey = null) else it
            }
        },
        ioDispatcher = ioDispatcher,
    )

    /** 首页 AI 分流：统一用 [inboxTriageTriggerGeneration] 触发；勿再与 Compose 本地 nonce 双轨。 */
    val inboxTriageTriggerGeneration: StateFlow<Long> = inboxTriage.triggerGeneration

    internal fun consumeHomeFeedFiltersResetAfterCleanup(): Boolean =
        deps.process.consumeHomeFeedFiltersResetAfterCleanup()

    internal fun isCpuResidencyEffectiveForResumeRefresh(): Boolean =
        deps.feed.isCpuResidencyEffective()

    internal val favoriteSummary = FavoriteSummaryCoordinator(asFavoriteSummaryHost())
    internal val favoriteActions = createFavoriteActions(favoriteSummary)
    internal val topicActions get() = deps.insight.topicCoordinator

    /** 摘要卡底栏云端模型名（随 AI 能力管理「云侧模型」实时更新）。 */
    internal val _summaryCloudModelLabels = MutableStateFlow(SummaryCloudModelDisplayLabels())
    val summaryCloudModelLabels: StateFlow<SummaryCloudModelDisplayLabels> =
        _summaryCloudModelLabels.asStateFlow()

    internal fun bumpInboxTriageTrigger(
        force: Boolean = false,
        applyAutoCooldown: Boolean = true,
        triageCandidateKey: String = "",
        lastAutoBumpKey: String? = _inboxTriageUiState.value.lastAutoBumpKey,
    ): Boolean {
        return inboxTriage.bump(
            force = force,
            applyAutoCooldown = applyAutoCooldown,
            triageCandidateKey = triageCandidateKey,
            lastAutoBumpKey = lastAutoBumpKey,
        )
    }

    fun markInboxTriageAutoRunFinished() = inboxTriage.markAutoRunFinished()

    fun retryInterruptedTask(descriptor: InterruptedTaskDescriptor) = retryInterruptedTaskImpl(descriptor)
    fun notifyInboxTriageAfterFeedRefresh(candidateKey: String? = null): Boolean =
        inboxTriage.notifyAfterFeedRefresh(candidateKey)

    internal fun isInboxTriageCapabilityEnabledNow(): Boolean = inboxTriage.isCapabilityEnabledNow()

    internal fun claimInboxTriageCandidateKey(key: String?) = inboxTriage.claimCandidateKey(key)

    internal fun markInboxTriageCandidatePersisted(key: String?) = inboxTriage.markCandidatePersisted(key)

    internal fun unclaimInboxTriageIncomplete(key: String? = _inboxTriageUiState.value.lastAutoBumpKey) =
        inboxTriage.unclaimIncomplete(key)

    /** 生成前校验 API 额度并同步到设置页余额；不足或接口错误时设置 toast 并返回 false */
    internal suspend fun checkBalanceAndSync(): Boolean {
        when (val result = DeepSeekCallGuard.checkBalanceAndSync(deepSeekDataStore)) {
            is DeepSeekCallGuard.BalanceCheckResult.CanProceed -> return true
            is DeepSeekCallGuard.BalanceCheckResult.Insufficient -> {
                _state.update { it.copy(toastMessage = "API 额度已用完，请充值") }
                return false
            }
            is DeepSeekCallGuard.BalanceCheckResult.ApiError -> return false
        }
    }

    val summaryHelper = SummaryCoordinator(
        initialState = deps.coldStart.coldStartSummary,
        feedItems = { _state.value.feed.items },
        favoriteLinks = { _state.value.feed.favoriteLinks },
        aggregatedFavoriteTags = { _state.value.feed.aggregatedFavoriteTags },
        onToast = { msg -> _state.update { it.copy(toastMessage = msg) } },
        feedRepo = feedRepo,
        llmTaskRouter = llmTaskRouter,
        multiSummary = aiRunners.multiSummary,
        onDeviceTaskQueue = onDeviceTaskQueue,
        deepSeekDataStore = deepSeekDataStore,
        inferenceTaskCoordinator = inferenceTaskCoordinator,
        foregroundTaskExecutor = deps.llm.foregroundTaskExecutor,
        inboxTriageDataStore = deps.process.inboxTriageDataStore,
        vectorStore = deps.llm.vectorStore,
        onDeviceEmbedding = deps.llm.onDeviceEmbedding,
        cancelOnDeviceTasksByType = { taskType ->
            val q = deps.llm.inferenceTaskCoordinator.queueState.value
            (q.runningTasks + q.queuedTasks).filter { it.taskType == taskType }.forEach {
                if (it.backend.contains("云端")) {
                    deps.llm.llmTaskRouter.cancelCloudTask(it.taskId)
                    deps.llm.inferenceTaskCoordinator.requestTaskCancelled(it.taskId)
                } else {
                    deps.llm.onDeviceTaskQueue.cancelTask(it.taskId)
                }
            }
        },
        getExistingFavoriteSummaries = {
            withContext(Dispatchers.IO) { deps.library.favoriteAutoSummaryDataStore.getAll() }
        },
    )

    val translationHelper = TranslationCoordinator(
        articleSession.sessionWriter, feedRepo, llmTaskRouter, aiRunners.translation,
        onDeviceTaskQueue, deepSeekDataStore, ::checkBalanceAndSync,
        deps.process.uiPerformanceProtected, { PreVecKeepAliveGraph.require().isArticleOpenForPreVectorization() },
        inferenceTaskCoordinator, showOriginalDataStore, showOriginalTitleInListDataStore,
        onToast = { msg -> _state.update { it.copy(toastMessage = msg) } },
        pdfRepository = deps.library.pdfArticleRepository,
        onTranslationSuccess = {
            triggerIncrementalPreVectorization()
            deps.process.notifyTranslationCompletedForListRefresh()
        },
        onTranslationFinishedForLink = { link -> articleHelper.onTranslationFinishedForLink(link) },
    )

    val articleHelper = createArticleHelper()

    init {
        viewModelScope.launch(exceptionHandler) {
            deps.process.inboxTriageDataStore.skipPromotedToNow.collect { link -> applySkipPromotedToNow(link) }
        }
        homeSearch.bindHomeFeed(
            feedItems = { _state.value.feed.items },
            onToast = { msg -> _state.update { it.copy(toastMessage = msg) } },
            onMergeDisplayCopy = { maps ->
                _state.update { it.copy(displayCopy = mergeDisplayCopyState(it.displayCopy, maps)) }
            },
        )
        articleSession.bindHome(
            deps, _state, exceptionHandler, articleHelper, translationHelper, feedRepo,
        ) { withFavoriteGenerating() }
    }

    init {
        viewModelScope.launch { topicActions.toasts.collect { msg -> _state.update { it.copy(toastMessage = msg) } } }
    }
    init {
        installHomeInitFeed()
        installHomeInitTriageCollectors()
        installHomeInitTriageRun()
    }

    /** 云/端批量 AI 速览均须等「AI 分流」前台卡出队后再启动 worker（协调器为唯一依据）。 */
    internal fun isInboxTriageBlockingAiInsight(): Boolean =
        isInboxTriageBlockingAiInsightInQueue(deps.llm.inferenceTaskCoordinator.queueState.value)

    /** 分流前同步画像后：若占位卡仍在队列（跳过/无变更未 taskCompleted），出队以触发协调器释放分流依赖。 */
    internal fun dismissEnqueuedProfilePlaceholderAfterPreTriage(profileTaskId: String) {
        val coordinator = inferenceTaskCoordinator
        val stillTracked = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
            .any { it.taskId == profileTaskId }
        if (stillTracked) {
            coordinator.requestTaskCancelled(profileTaskId)
        }
    }

    internal val notInterestedIngest = NotInterestedIngestCoordinator(
        feed = deps.feed,
        favoriteAutoSummaryDataStore = favoriteAutoSummaryDataStore,
        topicClassificationDataStore = deps.insight.topicClassificationDataStore,
        resolveLocalFeedItem = { link ->
            _state.value.feed.items.firstOrNull { it.link == link }
                ?: articleSessionState.value.article.selectedArticle?.takeIf { it.link == link }
        },
        hasPodcast = { link -> link in _articlePodcastLinksState.value },
    )

    internal suspend fun scheduleNotInterestedVectorIngest(entry: NotInterestedEntry, feedItem: FeedItem?) =
        notInterestedIngest.scheduleVectorIngest(entry, feedItem)

    // ── Summary delegates ──

    fun cancelSummaryGeneration() = summaryHelper.cancelSummaryGeneration()
    fun cancelWeeklySummaryGeneration() = summaryHelper.cancelWeeklySummaryGeneration()
    fun cancelFavoriteSummaryGeneration() = summaryHelper.cancelFavoriteSummaryGeneration()

    fun updateAiInsightTriageSkipLinks(links: Set<String>) {
        deps.insight.aiInsightBatchScheduler.updateTriageSkipLinks(links)
    }

    /** 已参与过 AI 速览调度的 link 集合；VM 内 diff 用，避免每次刷新全量重判。VM 重建后重置（E1 accept-concern）。 */
    internal val lastScheduledLinks = LinkedHashSet<String>()

    fun scheduleAiInsightForFeedItems(items: List<FeedItem>) {
        val newItems = if (lastScheduledLinks.isEmpty()) {
            items
        } else {
            items.filter { it.link !in lastScheduledLinks }
        }
        lastScheduledLinks.clear()
        lastScheduledLinks.addAll(items.map { it.link }.take(MAX_SCHEDULED_LINKS_TRACKED))
        if (newItems.isNotEmpty()) {
            deps.insight.aiInsightBatchScheduler.scheduleForFeedItems(newItems)
        }
    }

    fun refresh() = refreshImpl()
    fun cancelRefresh() = cancelRefreshImpl()
    fun cancelPullRefreshTriage() = cancelPullRefreshTriageImpl()
    fun clearPullTriageCancelled() {
        _pullTriageCancelled.value = false
    }
    fun setHomeFeedListMode(mode: HomeFeedListMode) = setHomeFeedListModeImpl(mode)
    fun followHeapTopic(title: String) = followHeapTopicImpl(title)
    fun markAnomalyRead(signature: String) = markAnomalyReadImpl(signature)
    fun mergeHeap(sourceHeapId: String, targetHeapId: String) = mergeHeapImpl(sourceHeapId, targetHeapId)
    fun moveArticleToHeap(link: String, fromHeapId: String, targetHeapId: String, bucket: String) =
        moveArticleToHeapImpl(link, fromHeapId, targetHeapId, bucket)
    fun renameHeap(heapId: String, title: String, mergeIfTaken: Boolean = false) = renameHeapImpl(heapId, title, mergeIfTaken)
    fun moveArticleToNewNamedHeap(link: String, from: String, bucket: String, title: String) = moveArticleToNewNamedHeapImpl(link, from, bucket, title)
    fun cancelHeapMerge(sourceHeapId: String) = cancelHeapMergeImpl(sourceHeapId)
    fun ignoreSurgeHeap(heapId: String) = ignoreSurgeHeapImpl(heapId)
    fun cancelIgnoredSurge(topic: String) = cancelIgnoredSurgeImpl(topic)

    // ── Feed / remaining methods ────────────────────────────────
    fun setSourceFilter(sources: Set<String>) {
        _state.update { it.copy(feed = it.feed.copy(selectedSources = sources)) }
        persistHomeFeedListFilter()
    }

    /** 多选：切换来源，null 表示"全部来源" */
    fun toggleSources(source: String?) {
        if (source == null) {
            setSourceFilter(emptySet())
            return
        }
        _state.update { current ->
            val next = if (current.feed.selectedSources.contains(source)) current.feed.selectedSources - source else current.feed.selectedSources + source
            current.copy(feed = current.feed.copy(selectedSources = next))
        }
        persistHomeFeedListFilter()
    }

    fun setDateFilter(dateLabel: String?) {
        _state.update { it.copy(feed = it.feed.copy(selectedDateLabel = dateLabel, selectedDateLabels = if (dateLabel != null) setOf(dateLabel) else emptySet())) }
        persistHomeFeedListFilter()
    }

    fun setFilterMode(mode: FilterMode) {
        _state.update { it.copy(feed = it.feed.copy(filterMode = mode, selectedFilterModes = if (mode == FilterMode.ALL) emptySet() else setOf(mode))) }
        persistHomeFeedListFilter()
        if (mode == FilterMode.ALL) applyPendingFeedRefreshForUserSwitch()
    }

    /** 多选：切换日期标签，null 表示"全部日期" */
    fun toggleDateLabels(label: String?) {
        _state.update {
            if (label == null) it.copy(feed = it.feed.copy(selectedDateLabels = emptySet(), selectedDateLabel = null))
            else {
                val next = if (it.feed.selectedDateLabels.contains(label)) it.feed.selectedDateLabels - label else it.feed.selectedDateLabels + label
                it.copy(feed = it.feed.copy(selectedDateLabels = next, selectedDateLabel = if (next.size == 1) next.single() else null))
            }
        }
        persistHomeFeedListFilter()
    }

    /** 多选：切换状态，FilterMode.ALL 表示"全部状态" */
    fun toggleFilterModes(mode: FilterMode) {
        _state.update {
            if (mode == FilterMode.ALL) it.copy(feed = it.feed.copy(selectedFilterModes = emptySet(), filterMode = FilterMode.ALL))
            else {
                val next = if (it.feed.selectedFilterModes.contains(mode)) it.feed.selectedFilterModes - mode else it.feed.selectedFilterModes + mode
                it.copy(feed = it.feed.copy(selectedFilterModes = next, filterMode = if (next.isEmpty()) FilterMode.ALL else if (next.size == 1) next.single() else it.feed.filterMode))
            }
        }
        persistHomeFeedListFilter()
        if (_state.value.feed.filterMode == FilterMode.ALL) applyPendingFeedRefreshForUserSwitch()
    }

    private fun persistHomeFeedListFilter() {
        val feed = _state.value.feed
        viewModelScope.launch(exceptionHandler) {
            selectedSourceFilterDataStore.setHomeFeedFilter(
                selectedSources = feed.selectedSources,
                selectedDateLabels = feed.selectedDateLabels,
                selectedFilterModes = feed.selectedFilterModes
                    .filter { it != FilterMode.ALL }
                    .map { it.name }
                    .toSet(),
            )
            awaitVisibleHeapsFromCurrentFeed(allowReorder = false)
        }
    }

    fun addFavorite(link: String) = favoriteActions.addFavorite(link)
    fun ensureFavoriteWithSilentSummary(link: String) = favoriteActions.ensureFavoriteWithSilentSummary(link)
    fun removeFavorite(link: String) = favoriteActions.removeFavorite(link)
    fun removeFromNotInterested(link: String) = favoriteActions.removeFromNotInterested(link)
    fun toggleNotInterested(link: String) = favoriteActions.toggleNotInterested(link)
    fun requestNotInterestedConfirm(
        link: String,
        source: NotInterestedEntrySource,
        feedItem: FeedItem? = null,
    ) = favoriteActions.requestNotInterestedConfirm(link, source, feedItem)
    fun dismissNotInterestedConfirm() = favoriteActions.dismissNotInterestedConfirm()
    fun confirmNotInterested(types: Set<NotInterestedReasonType>, note: String) =
        favoriteActions.confirmNotInterested(types, note)
    fun markNotInterestedAndRemoveFromReadLater(
        link: String,
        reasonTypes: Set<NotInterestedReasonType> = NotInterestedReasonType.LEGACY_DEFAULT,
        note: String = "",
    ) = favoriteActions.markNotInterestedAndRemoveFromReadLater(link, reasonTypes, note)
    fun toggleFavorite(link: String) = favoriteActions.toggleFavorite(link)

    internal fun refreshAggregatedFavoriteTags() = favoriteSummary.refreshAggregatedFavoriteTags()
    internal fun enqueueFavoriteSummaryAfterUserAction(link: String) =
        favoriteSummary.enqueueFavoriteSummaryAfterUserAction(link)
    internal fun runSilentAutoSummaryIfNeeded(
        link: String,
        bypassCooldown: Boolean = false,
        notifyIfDisabled: Boolean = false,
        onComplete: (() -> Unit)? = null,
    ) = favoriteSummary.runSilentAutoSummaryIfNeeded(link, bypassCooldown, notifyIfDisabled, onComplete)
    internal fun runRetryOtherFavoritesWithoutSummary(exceptLink: String) =
        favoriteSummary.runRetryOtherFavoritesWithoutSummary(exceptLink)
    internal fun runMigrationBatchIfNeeded(justAddedLink: String? = null) =
        favoriteSummary.runMigrationBatchIfNeeded(justAddedLink)

    internal suspend fun runIncrementalTopicClassificationSuspending(tags: List<String>) =
        topicActions.runIncrementalTopicClassificationSuspending(tags)
    internal suspend fun refreshTopicTagSelectionCache() = topicActions.refreshTopicTagSelectionCache()

    suspend fun loadFromCacheAfterImport() = reloadFeedCacheAfterImport()

    fun generateWeeklySummary(customTopic: String? = null) =
        summaryHelper.startWeeklySummary(viewModelScope, exceptionHandler, customTopic)
    fun generateFavoriteSummary(customTopic: String? = null) =
        summaryHelper.startFavoriteSummary(viewModelScope, exceptionHandler, customTopic)
    fun generateSummary(customTopic: String? = null, forDateYmd: String? = null) =
        summaryHelper.startDailySummary(viewModelScope, exceptionHandler, customTopic, forDateYmd)

    fun clearFavoriteToast() {
        _state.update { it.copy(favoriteToastMessage = null) }
    }

    fun clearFavoriteAutoSummaryGenerating() {
        articleSessionState.value.article.selectedArticle?.link?.let { markFavoriteGenerating(it, false) }
        _state.update { it.withFavoriteGenerating() }
    }

    fun clearFavoriteAutoSummarySkipReason() {
        _state.update { it.copy(favoriteAutoSummarySkipReason = null) }
    }

    fun clearToastMessage() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun notifyArticleFullTextWafBlocked() {
        _state.update { it.copy(toastMessage = ArticleReloadUiMessages.wafBlockedPartialToast()) }
    }
    override fun onCleared() {
        deps.insight.homeForegroundSchedulingContextBridge.unregister()
    }

    companion object {
        /** lastScheduledLinks 容量上限，避免无限增长；首页 feed 通常远小于此值。 */
        private const val MAX_SCHEDULED_LINKS_TRACKED = 200

        fun Factory(
            articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
            homeSearch: HomeSearchViewModel,
        ): ViewModelProvider.Factory = homeViewModelFactory(articleSession, homeSearch)
    }
}

typealias HomeViewModel = HomeFeedViewModel

internal fun FeedState.withSavedHomeFilter(
    saved: HomeFeedFilterPeek,
): FeedState {
    val modes = saved.selectedFilterModes.mapNotNull { name ->
        runCatching { FilterMode.valueOf(name) }.getOrNull()
    }.filter { it != FilterMode.ALL }.toSet()
    return copy(
        selectedSources = saved.selectedSources,
        selectedDateLabels = saved.selectedDateLabels,
        selectedDateLabel = saved.selectedDateLabels.singleOrNull(),
        selectedFilterModes = modes,
        filterMode = when {
            modes.isEmpty() -> FilterMode.ALL
            modes.size == 1 -> modes.single()
            else -> modes.first()
        },
    )
}
