package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.hasPersistedProfile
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
)

/**
 * 我的 AI 画像页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入，身体不读总容器。
 */
class MyAiProfileViewModel(
    private val deps: MyAiProfileViewModelDependencies,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyAiProfileUiState())
    val uiState: StateFlow<MyAiProfileUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MyAiProfileUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<MyAiProfileUiEvent> = _events.asSharedFlow()

    private val awaitingKickoff = MutableStateFlow(false)
    private var kickoffTimeoutJob: Job? = null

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
                }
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

    /** 页面重新可见时轻量刷新 profile（阅读事实写入后及时展示）。 */
    fun onScreenVisible() {
        viewModelScope.launch {
            val latest = deps.aiUserProfile.getProfile() ?: return@launch
            val facts = latest.readingFacts.sortedByDescending { it.lastReadAtMillis }
            _uiState.update {
                it.copy(
                    profile = latest,
                    hasProfile = latest.hasPersistedProfile(),
                    readingFacts = facts,
                )
            }
        }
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
                _events.emit(MyAiProfileUiEvent.OpenArticle(normalized))
            } else {
                _events.emit(MyAiProfileUiEvent.ArticleExpired)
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
                        ),
                    ) as T
            }
    }
}
