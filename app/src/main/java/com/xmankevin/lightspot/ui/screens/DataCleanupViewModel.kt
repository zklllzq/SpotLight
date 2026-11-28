package com.xmankevin.lightspot.ui.screens

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupOrchestrator
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupPhase
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupPolicy
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.translate.TranslationNotifyHost
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DataCleanupState(
    val toastMessage: String? = null,
    val confirmMmapTarget: Boolean = false,
    val confirmVectorTarget: Boolean = false,
    val confirmNotInterestedVectorTarget: Boolean = false,
    val confirmDeployTarget: Boolean = false,
    val confirmInferenceHistoryTarget: Boolean = false,
    val confirmTranslationTarget: Boolean = false,
    val confirmInsightTarget: Boolean = false,
    val confirmAiProfileTarget: Boolean = false,
    val confirmPodcastTarget: Boolean = false,
    val confirmFeedCacheTarget: Boolean = false,
    val confirmInboxTriageTarget: Boolean = false,
    val feedCachePhase: FeedCacheCleanupPhase = FeedCacheCleanupPhase.Hidden,
    val feedCacheProgressLabel: String = "",
    val feedCacheProgress: Float = 0f,
    val feedCacheCountdownSec: Int = 0,
)

/**
 * 清理 AI 速览持久化数据前会先取消正在执行的批量 AI 速览；
 * [clearAll] 会置位「待重新排队」，下次首页有资讯列表时按当前 feed 重新排队。
 */
suspend fun clearArticleInsightDataOnly(
    onBeforeClearInsight: suspend () -> Unit = {},
    clearInsightData: suspend () -> Unit,
) {
    onBeforeClearInsight()
    clearInsightData()
}

data class DataCleanupStores(
    val onDeviceLlm: OnDeviceLlmDataStore,
    val inferenceHistory: InferenceTaskHistoryDataStore,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore,
    val notInterestedVectorPendingDataStore: NotInterestedVectorPendingDataStore,
    val aiUserProfile: AiUserProfileDataStore,
    val feedRepository: FeedRepository,
    val showOriginal: ShowOriginalDataStore,
    val showOriginalTitle: ShowOriginalTitleInListDataStore,
    val articleInsight: ArticleInsightDataStore,
    val inboxTriage: com.xmankevin.lightspot.data.prefs.InboxTriageDataStore,
)

data class DataCleanupRuntime(
    val llmEngine: LlmEngineOperations,
    val vectorStore: VectorStore,
    val vectorizedLinks: VectorizedLinksDataStore,
    val onDeviceLlmManager: OnDeviceLlmManager,
    val translationNotify: TranslationNotifyHost,
    val requestCancelInsightBatch: suspend () -> Unit,
    val cancelAiProfileIfInitialized: suspend () -> Unit,
    val playback: PodcastPlaybackCoordinator,
)

data class DataCleanupViewModelDependencies(
    val stores: DataCleanupStores,
    val runtime: DataCleanupRuntime,
)

class DataCleanupViewModel(
    private val deps: DataCleanupViewModelDependencies,
) : ViewModel() {
    private val stores = deps.stores
    private val runtime = deps.runtime

    private val _state = MutableStateFlow(DataCleanupState())
    val state: StateFlow<DataCleanupState> = _state.asStateFlow()

    /** 「垃圾输出自动清除 mmap」开关（Screen 只订本切片，不直读 DataStore）。 */
    val autoCleanMmapOnGarbage: StateFlow<Boolean> =
        stores.onDeviceLlm.autoCleanMmapOnGarbage
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAutoCleanMmapOnGarbage(enabled: Boolean) {
        viewModelScope.launch {
            stores.onDeviceLlm.setAutoCleanMmapOnGarbage(enabled)
        }
    }

    fun showInferenceHistoryConfirm() {
        _state.update { it.copy(confirmInferenceHistoryTarget = true) }
    }

    fun dismissInferenceHistoryConfirm() {
        _state.update { it.copy(confirmInferenceHistoryTarget = false) }
    }

    fun clearInferenceTaskHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                stores.inferenceHistory.clearAllRecords()
            }
            _state.update {
                it.copy(
                    toastMessage = "推理任务历史已清空",
                    confirmInferenceHistoryTarget = false,
                )
            }
        }
    }

    fun clearMmapCache() {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { runtime.llmEngine.clearAllMmapCache() }
            _state.update {
                it.copy(
                    toastMessage = if (deleted) {
                        "mmap 已清除（已保留 OpenCL 分块预编译缓存），下次推理将重新 warmup"
                    } else {
                        "mmap 缓存目录不存在或清除失败"
                    },
                    confirmMmapTarget = false
                )
            }
        }
    }

    fun clearVectorStore() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (runtime.vectorStore.isAvailable()) {
                        runtime.vectorStore.clear()
                    }
                    runtime.vectorizedLinks.clearAll()
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "向量数据库已清除",
                            confirmVectorTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmVectorTarget = false
                        )
                    }
                }
            )
        }
    }

    fun clearNotInterestedVectorStore() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    // v14810：NI 向量库 + 快照 + pending 标记一并清；不动主向量库与 NI 标记本身
                    NotInterestedVectorRepository.clearAllVectors()
                    stores.notInterestedFeedItemSnapshotStore.clearAll()
                    stores.notInterestedVectorPendingDataStore.setPendingConsolidation(false)
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "不感兴趣向量数据已清除",
                            confirmNotInterestedVectorTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmNotInterestedVectorTarget = false
                        )
                    }
                }
            )
        }
    }

    fun resetDeploymentState() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val cleaned = runtime.onDeviceLlmManager.cleanupDeploymentArtifactsAndState()
                    runtime.llmEngine.clearAllMmapCache()
                    check(cleaned) { "端侧模型文件清理失败" }
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "端侧模型部署已清除，请重新导入模型",
                            confirmDeployTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "重置失败: ${err.message}",
                            confirmDeployTarget = false
                        )
                    }
                }
            )
        }
    }

    fun showMmapConfirm() {
        _state.update { it.copy(confirmMmapTarget = true) }
    }

    fun showVectorConfirm() {
        _state.update { it.copy(confirmVectorTarget = true) }
    }

    fun showNotInterestedVectorConfirm() {
        _state.update { it.copy(confirmNotInterestedVectorTarget = true) }
    }

    fun showDeployConfirm() {
        _state.update { it.copy(confirmDeployTarget = true) }
    }

    fun dismissMmapConfirm() {
        _state.update { it.copy(confirmMmapTarget = false) }
    }

    fun dismissVectorConfirm() {
        _state.update { it.copy(confirmVectorTarget = false) }
    }

    fun dismissNotInterestedVectorConfirm() {
        _state.update { it.copy(confirmNotInterestedVectorTarget = false) }
    }

    fun dismissDeployConfirm() {
        _state.update { it.copy(confirmDeployTarget = false) }
    }

    fun showTranslationConfirm() {
        _state.update { it.copy(confirmTranslationTarget = true) }
    }

    fun dismissTranslationConfirm() {
        _state.update { it.copy(confirmTranslationTarget = false) }
    }

    fun showInsightConfirm() {
        _state.update { it.copy(confirmInsightTarget = true) }
    }

    fun dismissInsightConfirm() {
        _state.update { it.copy(confirmInsightTarget = false) }
    }

    fun showAiProfileConfirm() {
        _state.update { it.copy(confirmAiProfileTarget = true) }
    }

    fun dismissAiProfileConfirm() {
        _state.update { it.copy(confirmAiProfileTarget = false) }
    }

    fun clearAiUserProfile() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    runtime.cancelAiProfileIfInitialized()
                    stores.aiUserProfile.clearAll()
                    stores.aiUserProfile.setPendingFullRefreshAfterCleanup(true)
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "AI 画像已清除，下次分类或收藏变更后将重新生成",
                            confirmAiProfileTarget = false,
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmAiProfileTarget = false,
                        )
                    }
                }
            )
        }
    }

    fun showFeedCacheConfirm() {
        _state.update {
            it.copy(
                confirmFeedCacheTarget = true,
                feedCachePhase = FeedCacheCleanupPhase.Confirm,
            )
        }
    }

    fun dismissFeedCacheConfirm() {
        _state.update {
            it.copy(
                confirmFeedCacheTarget = false,
                feedCachePhase = FeedCacheCleanupPhase.Hidden,
            )
        }
    }

    fun showInboxTriageConfirm() {
        _state.update { it.copy(confirmInboxTriageTarget = true) }
    }

    fun dismissInboxTriageConfirm() {
        _state.update { it.copy(confirmInboxTriageTarget = false) }
    }

    fun clearInboxTriageCache() {
        viewModelScope.launch {
            _state.update { it.copy(confirmInboxTriageTarget = false) }
            runCatching { stores.inboxTriage.clearUserTriageCache() }
                .onFailure { err ->
                    _state.update { it.copy(toastMessage = "清除失败: ${err.message}") }
                }
        }
    }

    fun clearFeedCache(appContext: android.content.Context) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    confirmFeedCacheTarget = false,
                    feedCachePhase = FeedCacheCleanupPhase.Working,
                    feedCacheProgressLabel = FeedCacheCleanupPolicy.WORKING_TEXT,
                    feedCacheProgress = 0f,
                )
            }
            runCatching {
                FeedCacheCleanupOrchestrator.cancelThenClear(appContext) { label, fraction ->
                    _state.update { s ->
                        s.copy(
                            feedCachePhase = FeedCacheCleanupPhase.Working,
                            feedCacheProgressLabel = label,
                            feedCacheProgress = fraction,
                        )
                    }
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            feedCachePhase = FeedCacheCleanupPhase.Countdown,
                            feedCacheProgressLabel = "清理完成，即将重启",
                            feedCacheProgress = 1f,
                            feedCacheCountdownSec = FeedCacheCleanupPolicy.countdownSeconds(),
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            feedCachePhase = FeedCacheCleanupPhase.Hidden,
                        )
                    }
                },
            )
        }
    }

    fun tickFeedCacheCountdown() {
        _state.update { s ->
            val next = (s.feedCacheCountdownSec - 1).coerceAtLeast(0)
            s.copy(feedCacheCountdownSec = next)
        }
    }

    fun showPodcastConfirm() {
        _state.update { it.copy(confirmPodcastTarget = true) }
    }

    fun dismissPodcastConfirm() {
        _state.update { it.copy(confirmPodcastTarget = false) }
    }

    fun clearTranslationCache() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val stats = stores.feedRepository.clearAllTranslationCache()
                    stores.showOriginal.clearAll()
                    stores.showOriginalTitle.clearAll()
                    Log.i(
                        "LightSpot/Translate",
                        "clearTranslationCache button: shardsRemoved=${stats.translationShardsRemoved} " +
                            "snapshotsStripped=${stats.snapshotsStripped}",
                    )
                }
                runtime.translationNotify.notifyTranslationCacheCleared()
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "译文缓存已清除",
                            confirmTranslationTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmTranslationTarget = false
                        )
                    }
                }
            )
        }
    }

    fun clearArticleInsightData() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    clearArticleInsightDataOnly(
                        onBeforeClearInsight = { runtime.requestCancelInsightBatch() },
                        clearInsightData = { stores.articleInsight.clearAll() },
                    )
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "AI 速览数据已清除",
                            confirmInsightTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmInsightTarget = false
                        )
                    }
                }
            )
        }
    }

    fun clearPodcastData() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    runtime.playback.clearAllPodcasts()
                }
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            toastMessage = "播客缓存与列表已清除",
                            confirmPodcastTarget = false
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            toastMessage = "清除失败: ${err.message}",
                            confirmPodcastTarget = false
                        )
                    }
                }
            )
        }
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DataCleanupViewModel(
                        DataCleanupViewModelDependencies(
                            stores = DataCleanupStores(
                                onDeviceLlm = AppContainer.onDeviceLlmDataStore,
                                inferenceHistory = AppContainer.inferenceTaskHistoryDataStore,
                                notInterestedFeedItemSnapshotStore = AppContainer.notInterestedFeedItemSnapshotStore,
                                notInterestedVectorPendingDataStore = AppContainer.notInterestedVectorPendingDataStore,
                                aiUserProfile = AppContainer.aiUserProfileDataStore,
                                feedRepository = AppContainer.feedRepository,
                                showOriginal = AppContainer.showOriginalDataStore,
                                showOriginalTitle = AppContainer.showOriginalTitleInListDataStore,
                                articleInsight = AppContainer.articleInsightDataStore,
                                inboxTriage = AppContainer.inboxTriageDataStore,
                            ),
                            runtime = DataCleanupRuntime(
                                llmEngine = LlmEngineOperations(AppContainer.llmTaskRouter),
                                vectorStore = AppContainer.vectorStore,
                                vectorizedLinks = AppContainer.vectorizedLinksDataStore,
                                onDeviceLlmManager = AppContainer.onDeviceLlmManager,
                                translationNotify = AppContainer.translationNotify,
                                requestCancelInsightBatch = {
                                    AppContainer.cleanupCancel.requestCancelAiInsightBatchFromCleanup()
                                },
                                cancelAiProfileIfInitialized = {
                                    if (AppContainer.isAiProfileSchedulerInitialized()) {
                                        AppContainer.aiProfileScheduler.cancelRunningFromCleanup()
                                    }
                                },
                                playback = AppContainer.podcastPlaybackCoordinator,
                            ),
                        ),
                    ) as T
            }
    }
}
