package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.deriveReadingInsight
import com.xmankevin.lightspot.data.insight.profile.hasPersistedProfile
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightTopicShare
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightDriftRow
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiProfileDailyCapTier
import com.xmankevin.lightspot.data.prefs.AiProfileDebounceTier
import com.xmankevin.lightspot.data.prefs.AiProfileSettingsDataStore
import com.xmankevin.lightspot.data.prefs.AiProfileSettingsSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.displayLabel
import com.xmankevin.lightspot.data.prefs.isAiProfileDailyCapExhausted
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RefreshKickoffTimeoutMs = 3_000L

data class MyAiProfileUiState(
    val profile: AiUserProfile? = null,
    val hasProfile: Boolean = false,
    val readingFacts: List<AiProfileReadingFactRecord> = emptyList(),
    val settings: AiProfileSettingsSnapshot = AiProfileSettingsSnapshot.default(),
    val debounceLabel: String = AiProfileDebounceTier.STANDARD.displayLabel(),
    val dailyCapLabel: String = AiProfileDailyCapTier.STANDARD.displayLabel(),
    val isRefreshing: Boolean = false,
    val loadingLabel: String = "生成中⋯",
    val showDailyCapHint: Boolean = false,
    val insightStoppedReason: String? = null,
    val insightSnapshots: List<ReadingInsightSnapshot> = emptyList(),
    val selectedInsightPeriod: ReadingInsightPeriod =
        ReadingInsightPeriod.THIS_WEEK,
    val insightReadCount: Int = 0,
    val insightAverageDepth: Float = 0f,
    val insightEmptyLabel: String? = null,
    val insightFillLinks: List<String?> = emptyList(),
    val niVectorCount: Int = 0,
    val insightConclusion: String = "",
    val insightTopicShares: List<ReadingInsightTopicShare> = emptyList(),
    val insightDriftRows: List<ReadingInsightDriftRow> = emptyList(),
    val insightBlindSpots: List<String> = emptyList(),
    val availableInsightPeriods: List<ReadingInsightPeriod> = emptyList(),
)

sealed interface MyAiProfileUiEvent {
    data class OpenArticle(val link: String) : MyAiProfileUiEvent
    data object ArticleExpired : MyAiProfileUiEvent
}

data class MyAiProfileViewModelDependencies(
    val feedRepository: FeedRepository,
    val readLinks: ReadLinksDataStore,
    val favorites: FavoritesDataStore,
    val aiUserProfile: AiUserProfileDataStore,
    val aiProfileSettings: AiProfileSettingsDataStore,
    val inferenceTasks: InferenceTaskCoordinator,
    val aiProfileScheduler: AiProfileScheduler,
    val insightsStore: ReadingInsightsDataStore,
    val onDeviceLlm: OnDeviceLlmDataStore,
    val notInterested: NotInterestedDataStore,
    val niVectors: VectorStore,
    val mainVectors: VectorStore,
    val preVecScheduler: PreVecScheduler,
)

/**
 * 我的 AI 画像页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入，身体不读总容器。
 */
class MyAiProfileViewModel(
    private val deps: MyAiProfileViewModelDependencies,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyAiProfileUiState())
    val uiState: StateFlow<MyAiProfileUiState> = _uiState.asStateFlow()

    /** 习惯页和它上面的「近期阅读」共用本 VM；用通道保证一次点击只被消费一次，不会重复打开。 */
    private val _events = Channel<MyAiProfileUiEvent>(Channel.BUFFERED)
    val events: Flow<MyAiProfileUiEvent> = _events.receiveAsFlow()

    private val awaitingKickoff = MutableStateFlow(false)
    private var kickoffTimeoutJob: Job? = null
    private var insightJob: Job? = null
    private var requestedInsightPeriod = ReadingInsightPeriod.THIS_WEEK

    /** 已缓存资讯（Screen 只订本切片，不直读 feedRepository）。 */
    val cachedFeedItems: StateFlow<List<FeedItem>> = deps.feedRepository.cachedItemsFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 已读 link 集合（Screen 只订本切片，不直读 DataStore）。 */
    val readLinks: StateFlow<Set<String>> = deps.readLinks.readLinks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** 收藏 link 集合（Screen 只订本切片，不直读 DataStore）。 */
    val favoriteLinks: StateFlow<Set<String>> = deps.favorites.favoriteLinks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    init {
        viewModelScope.launch {
            combine(
                deps.aiUserProfile.profileFlow,
                deps.readLinks.readLinks,
            ) { profile, _ -> profile }
                .collect { profile ->
                    val facts = profile?.readingFacts.orEmpty()
                        .sortedByDescending { it.lastReadAtMillis }
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            hasProfile = profile.hasPersistedProfile(),
                            readingFacts = facts,
                        )
                    }
                    refreshInsightDerived()
                }
        }
        viewModelScope.launch {
            // 首次计数由 onScreenVisible 负责；这里只跟画像更新，不随已读变化反复查向量库。
            deps.aiUserProfile.profileFlow.drop(1).collect { refreshNiVectorCount() }
        }
        viewModelScope.launch {
            deps.aiProfileSettings.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        settings = settings,
                        debounceLabel = settings.debounceTier.displayLabel(),
                        dailyCapLabel = settings.dailyCapTier.displayLabel(),
                        showDailyCapHint = isAiProfileDailyCapExhausted(settings),
                    )
                }
            }
        }
        viewModelScope.launch {
            deps.insightsStore.snapshotsFlow.collect { snapshots ->
                _uiState.update { it.copy(insightSnapshots = snapshots) }
                refreshInsightDerived()
            }
        }
        viewModelScope.launch {
            combine(cachedFeedItems, readLinks) { _, _ -> Unit }
                .collect { refreshInsightDerived() }
        }
        viewModelScope.launch {
            refreshInsightDisabledReason()
        }
        viewModelScope.launch {
            combine(
                deps.inferenceTasks.queueState,
                awaitingKickoff,
            ) { queueState, kickoff ->
                val profileTask = (queueState.runningTasks + queueState.queuedTasks)
                    .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE }
                RefreshDerived(
                    isRefreshing = kickoff || profileTask != null,
                    loadingLabel = profileTask?.phase?.trim()?.takeIf { it.isNotEmpty() } ?: "生成中⋯",
                    profileTaskPresent = profileTask != null,
                )
            }.collect { derived ->
                if (derived.profileTaskPresent) {
                    awaitingKickoff.value = false
                    kickoffTimeoutJob?.cancel()
                }
                _uiState.update {
                    it.copy(
                        isRefreshing = derived.isRefreshing,
                        loadingLabel = derived.loadingLabel,
                    )
                }
            }
        }
    }

    fun selectInsightPeriod(period: ReadingInsightPeriod) {
        requestedInsightPeriod = period
        refreshInsightDerived()
    }

    fun onFillArticleClick(link: String) {
        onReadingFactClick(link)
    }

    /** 要遍历整份资讯缓存，放后台算；算完把选中周期和内容一次换掉，标签和下方列表同一帧切换。 */
    private fun refreshInsightDerived() {
        insightJob?.cancel()
        insightJob = viewModelScope.launch {
            val state = _uiState.value
            val cached = cachedFeedItems.value
            val read = readLinks.value
            val requested = requestedInsightPeriod
            val derived = withContext(computeDispatcher) {
                deriveReadingInsight(
                    requestedPeriod = requested,
                    facts = state.readingFacts,
                    profile = state.profile,
                    snapshots = state.insightSnapshots,
                    cachedItems = cached,
                    readLinks = read,
                    nowMs = System.currentTimeMillis(),
                )
            }
            requestedInsightPeriod = derived.period
            _uiState.update {
                it.copy(
                    selectedInsightPeriod = derived.period,
                    availableInsightPeriods = derived.availablePeriods,
                    insightReadCount = derived.metrics.readCount,
                    insightAverageDepth = derived.metrics.averageDepth,
                    insightEmptyLabel = derived.metrics.emptyLabel,
                    insightFillLinks = derived.fillLinks,
                    insightConclusion = derived.conclusion,
                    insightTopicShares = derived.topicShares,
                    insightDriftRows = derived.driftRows,
                    insightBlindSpots = derived.blindSpots,
                )
            }
        }
    }

    private suspend fun refreshInsightDisabledReason() {
        val choice = deps.onDeviceLlm.getModelChoiceForCapability(
            AiCapability.AI_USER_PROFILE,
        )
        val disabled = choice == ModelChoice.DISABLED
        _uiState.update {
            it.copy(
                insightStoppedReason = if (disabled) {
                    "阅读洞察因 AI 画像关闭而停止"
                } else {
                    null
                },
            )
        }
    }

    /** 页面重新可见时轻量刷新 profile（阅读事实写入后及时展示）。 */
    fun onScreenVisible() {
        viewModelScope.launch {
            refreshInsightDisabledReason()
            refreshNiVectorCount()
            val latest = deps.aiUserProfile.getProfile() ?: return@launch
            val facts = latest.readingFacts.sortedByDescending { it.lastReadAtMillis }
            _uiState.update {
                it.copy(
                    profile = latest,
                    hasProfile = latest.hasPersistedProfile(),
                    readingFacts = facts,
                )
            }
            refreshInsightDerived()
        }
    }

    private suspend fun refreshNiVectorCount() {
        val links = deps.notInterested.getNotInterestedLinks()
        if (links.isEmpty()) {
            _uiState.update { it.copy(niVectorCount = 0) }
            return
        }
        NotInterestedVectorRepository.syncPendingCopiesFromMain()
        val niHits = if (deps.niVectors.isAvailable()) {
            deps.niVectors.getVectorsByIds(links).filter { it.value.isNotEmpty() }.keys
        } else {
            emptySet()
        }
        val missing = links - niHits
        val mainHits = if (missing.isNotEmpty() && deps.mainVectors.isAvailable()) {
            deps.mainVectors.getVectorsByIds(missing).filter { it.value.isNotEmpty() }.keys
        } else {
            emptySet()
        }
        val stillMissing = missing - mainHits
        if (stillMissing.isNotEmpty()) {
            val items = deps.feedRepository.recoverNotInterestedFeedItemsForPreVectorization(stillMissing)
            if (items.isNotEmpty()) {
                deps.preVecScheduler.scheduleForNotInterestedItems(items)
            } else {
                deps.preVecScheduler.ensureNiAwaitingPreVectorizationScheduled("profile-hero")
            }
        }
        _uiState.update { it.copy(niVectorCount = niHits.size + mainHits.size) }
    }

    fun refreshProfile() {
        if (_uiState.value.isRefreshing) return
        awaitingKickoff.value = true
        kickoffTimeoutJob?.cancel()
        kickoffTimeoutJob = viewModelScope.launch {
            deps.aiProfileScheduler.enqueueManualProfileRefresh()
            delay(RefreshKickoffTimeoutMs)
            if (awaitingKickoff.value) {
                awaitingKickoff.value = false
            }
        }
    }

    fun setDebounceTier(tier: AiProfileDebounceTier) {
        viewModelScope.launch {
            deps.aiProfileSettings.setDebounceTier(tier)
        }
    }

    fun setDailyCapTier(tier: AiProfileDailyCapTier) {
        viewModelScope.launch {
            deps.aiProfileSettings.setDailyCapTier(tier)
        }
    }

    fun onReadingFactClick(link: String) {
        val normalized = link.trim()
        if (normalized.isEmpty()) return
        viewModelScope.launch {
            val cached = deps.feedRepository.getCachedItemByLink(normalized)
            if (cached != null) {
                _events.send(MyAiProfileUiEvent.OpenArticle(normalized))
            } else {
                _events.send(MyAiProfileUiEvent.ArticleExpired)
            }
        }
    }

    private data class RefreshDerived(
        val isRefreshing: Boolean,
        val loadingLabel: String,
        val profileTaskPresent: Boolean,
    )

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MyAiProfileViewModel(
                        MyAiProfileViewModelDependencies(
                            feedRepository = AppContainer.feedRepository,
                            readLinks = AppContainer.readLinksDataStore,
                            favorites = AppContainer.favoritesDataStore,
                            aiUserProfile = AppContainer.aiUserProfileDataStore,
                            aiProfileSettings = AppContainer.aiProfileSettingsDataStore,
                            inferenceTasks = AppContainer.inferenceTaskCoordinator,
                            aiProfileScheduler = AppContainer.aiProfileScheduler,
                            insightsStore = AppContainer.readingInsightsDataStore,
                            onDeviceLlm = AppContainer.onDeviceLlmDataStore,
                            notInterested = AppContainer.notInterestedDataStore,
                            niVectors = AppContainer.notInterestedVectorStore,
                            mainVectors = AppContainer.vectorStore,
                            preVecScheduler = AppContainer.preVecScheduler,
                        ),
                    ) as T
            }
    }
}
