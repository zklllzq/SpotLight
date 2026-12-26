package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.dailyPodcastDisplayTitle
import com.xmankevin.lightspot.data.llm.podcast.PodcastCapabilityCreateGate
import com.xmankevin.lightspot.data.podcast.PodcastGeneratingReconcilePolicy
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.podcast.generation.PodcastService
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class PodcastViewModelDependencies(
    val playback: PodcastPlaybackCoordinator,
    val inferenceTasks: InferenceTaskCoordinator,
    val podcastService: PodcastService,
    val interruptedTasks: InterruptedTaskDataStore,
    val isPodcastCapabilityDisabled: suspend () -> Boolean,
    val onDeviceLlm: OnDeviceLlmDataStore,
    val topicClassification: TopicClassificationDataStore,
    val isNetworkAvailable: () -> Boolean,
    val awaitStartupReady: suspend () -> Unit = {},
)

/**
 * 播客页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入，身体不读总容器。
 */
class PodcastViewModel(
    private val deps: PodcastViewModelDependencies,
) : ViewModel() {

    data class PodcastUiState(
        val podcasts: List<PodcastEntry> = emptyList(),
        val allPodcasts: List<PodcastEntry> = emptyList(),
        val filterType: PodcastType? = null,
        /** true 时仅展示收藏的播客（isFavorite 或 isFavoriteLinked） */
        val filterFavoritesOnly: Boolean = false,
        val isGenerating: Boolean = false,
        val toastMessage: String? = null
    )

    private val _state = MutableStateFlow(PodcastUiState())
    val state: StateFlow<PodcastUiState> = _state.asStateFlow()
    private val isReconcilingGeneratingEntries = AtomicBoolean(false)

    /** 须在 [init] 之前初始化：init 里 [loadPodcasts] 会立刻读它。 */
    val playback = deps.playback
    val playbackController get() = playback

    /** 主题分类状态（Screen 只订本切片，不直读 DataStore）。 */
    val topicTagToTopic: StateFlow<Map<String, String>> =
        deps.topicClassification.tagToTopic
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val topicCustomTopics: StateFlow<Set<String>> =
        deps.topicClassification.customTopics
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val topicClassificationStatus: StateFlow<String> =
        deps.topicClassification.classificationStatus
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "idle")

    init {
        viewModelScope.launch {
            deps.awaitStartupReady()
            loadPodcasts()
        }
    }

    private fun loadPodcasts() {
        viewModelScope.launch {
            playback.allPodcasts().collect { entries ->
                reconcileStaleGeneratingEntries(entries)
                val sorted = withContext(Dispatchers.Default) {
                    entries.sortedByDescending { it.createdAt }
                }
                _state.update { s ->
                    s.copy(
                        allPodcasts = sorted,
                        podcasts = filterEntries(sorted, s.filterType, s.filterFavoritesOnly)
                    )
                }
            }
        }
    }

    /**
     * 播客卡仍显示生成中时，只按推理队列和同一套待重试快照收敛。
     * 快照已在，立刻改失败并沿用待重试原因；两边都没有时才用宽限期挡住刚入队的窗口。
     */
    private fun reconcileStaleGeneratingEntries(entries: List<PodcastEntry>) {
        if (!isReconcilingGeneratingEntries.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val queueState = deps.inferenceTasks.queueState.value
                val activeTaskIds = (queueState.runningTasks + queueState.queuedTasks).map { it.taskId }.toSet()
                val interruptedByTaskId = deps.interruptedTasks.getList().associateBy { it.taskId }
                val now = System.currentTimeMillis()
                entries.forEach { entry ->
                    val decision = PodcastGeneratingReconcilePolicy.decide(
                        entry = entry,
                        activeTaskIds = activeTaskIds,
                        interruptedByTaskId = interruptedByTaskId,
                        nowMs = now,
                    )
                    if (!decision.markFailed) return@forEach
                    playback.saveEntry(
                        entry.copy(
                            status = PodcastStatus.FAILED,
                            failureReason = entry.failureReason ?: decision.failureReason,
                        ),
                    )
                }
            } finally {
                isReconcilingGeneratingEntries.set(false)
            }
        }
    }

    /** 按 id 获取单条播客的实时数据流，全屏展示时用此保证字幕 script 与存储一致。 */
    fun getEntryById(id: String): Flow<PodcastEntry?> =
        playback.entryById(id)

    fun setFilter(type: PodcastType?, favoritesOnly: Boolean = false) {
        _state.update { s ->
            s.copy(
                filterType = type,
                filterFavoritesOnly = favoritesOnly,
                podcasts = filterEntries(s.allPodcasts, type, favoritesOnly)
            )
        }
    }

    private suspend fun toastIfPodcastCapabilityDisabled(): Boolean {
        val toast = PodcastCapabilityCreateGate.blockedCreateToast(
            deps.isPodcastCapabilityDisabled(),
        ) ?: return false
        _state.update { it.copy(toastMessage = toast) }
        return true
    }

    fun generatePodcast(entry: PodcastEntry) {
        viewModelScope.launch {
            if (toastIfPodcastCapabilityDisabled()) return@launch
            deps.interruptedTasks.removeByTaskId(entry.id)
            _state.update { it.copy(isGenerating = true) }
            try {
                deps.podcastService.generatePodcast(entry)
            } catch (_: Exception) {
                _state.update { it.copy(toastMessage = "播客生成失败") }
            } finally {
                _state.update { it.copy(isGenerating = false) }
            }
        }
    }

    /** 新建播客条目时的风格：与 [PodcastService.generatePodcast] 的 effectiveStyle 一致。 */
    private suspend fun effectiveStyleForNewEntry(): PodcastStyle {
        val choice = deps.onDeviceLlm.modelChoicePodcast.first()
        val useOnDeviceRewrite = choice == ModelChoice.ALWAYS_ON_DEVICE ||
            (choice == ModelChoice.ON_DEVICE_WHEN_OFFLINE && !deps.isNetworkAvailable())
        val isPureCloudVolcTts = !useOnDeviceRewrite && choice != ModelChoice.CLOUD_TEXT_SYSTEM_TTS
        return if (isPureCloudVolcTts) PodcastStyle.DUAL_DIALOGUE else PodcastStyle.SINGLE_NARRATE
    }

    fun addArticlePodcast(
        articleLink: String,
        articleTitle: String,
        articleSource: String? = null,
        articlePubDate: String? = null,
        articleImageUrl: String? = null,
        articleSourceIconUrl: String? = null
    ) {
        viewModelScope.launch {
            if (toastIfPodcastCapabilityDisabled()) return@launch
            val style = effectiveStyleForNewEntry()
            val t = System.currentTimeMillis()
            val entry = PodcastEntry(
                id = UUID.randomUUID().toString(),
                type = PodcastType.ARTICLE,
                style = style,
                title = articleTitle,
                articleLink = articleLink,
                articleTitle = articleTitle,
                articleSource = articleSource,
                articlePubDate = articlePubDate,
                articleImageUrl = articleImageUrl,
                articleSourceIconUrl = articleSourceIconUrl,
                status = PodcastStatus.GENERATING,
                createdAt = t,
                generationStartedAt = t,
            )
            playback.saveEntry(entry)
            generatePodcast(entry)
        }
    }

    fun addDailyPodcast(date: String) {
        viewModelScope.launch {
            if (toastIfPodcastCapabilityDisabled()) return@launch
            val style = effectiveStyleForNewEntry()
            val t = System.currentTimeMillis()
            val entry = PodcastEntry(
                id = UUID.randomUUID().toString(),
                type = PodcastType.DAILY,
                style = style,
                title = dailyPodcastDisplayTitle(date),
                dailyDate = date,
                status = PodcastStatus.GENERATING,
                createdAt = t,
                generationStartedAt = t,
            )
            playback.saveEntry(entry)
            generatePodcast(entry)
        }
    }

    fun addTopicPodcast(query: String, tags: List<String>) {
        viewModelScope.launch {
            if (toastIfPodcastCapabilityDisabled()) return@launch
            val style = effectiveStyleForNewEntry()
            val t = System.currentTimeMillis()
            val entry = PodcastEntry(
                id = UUID.randomUUID().toString(),
                type = PodcastType.TOPIC,
                style = style,
                title = "关于「$query」的话题播客",
                topicQuery = query,
                topicTags = tags,
                status = PodcastStatus.GENERATING,
                createdAt = t,
                generationStartedAt = t,
            )
            playback.saveEntry(entry)
            generatePodcast(entry)
        }
    }

    fun retryPodcast(entry: PodcastEntry) {
        generatePodcast(entry.copy(status = PodcastStatus.GENERATING))
    }

    fun deletePodcast(id: String) {
        viewModelScope.launch {
            // 先停掉播放器对该播客的播放/队列引用（停声 + 清系统通知），再删数据与音频文件，
            // 否则删除后音频仍在播、系统播放器仍显示。
            playback.deletePodcast(id)
        }
    }

    fun consumeToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    companion object {
        fun todayDate(): String = com.xmankevin.lightspot.util.time.todayDateYmd()
        /** 近七天日期（含今天），从今天到 6 天前，用于每日播客日期选择。 */
        fun last7DaysDates(): List<String> = com.xmankevin.lightspot.util.time.last7DaysDatesYmd()

        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val ctx = AppContainer.appContext
                    return PodcastViewModel(
                        PodcastViewModelDependencies(
                            playback = AppContainer.podcastPlaybackCoordinator,
                            inferenceTasks = AppContainer.inferenceTaskCoordinator,
                            podcastService = AppContainer.podcastService,
                            interruptedTasks = AppContainer.interruptedTaskDataStore,
                            isPodcastCapabilityDisabled = {
                                AppContainer.llmTaskRouter.isCapabilityDisabled(AiCapability.PODCAST)
                            },
                            onDeviceLlm = AppContainer.onDeviceLlmDataStore,
                            topicClassification = AppContainer.topicClassificationDataStore,
                            isNetworkAvailable = { isNetworkAvailable(ctx) },
                            awaitStartupReady = { AppContainer.startupGate.awaitReady() },
                        ),
                    ) as T
                }
            }

        private fun isNetworkAvailable(ctx: Context): Boolean {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    suspend fun currentPlaybackSpeed(): Float = playback.currentPlaybackSpeed()

    fun connectPlayback() {
        playback.connect()
    }

    fun toggleFavorite(
        entry: PodcastEntry,
        onLinkedArticleFavorited: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val newFav = playback.toggleFavorite(entry.id)
            val link = PodcastPlaybackCoordinator.articleLinkedFavoriteLink(entry, newFav)
            if (link != null) onLinkedArticleFavorited?.invoke(link)
        }
    }
}

private fun filterEntries(entries: List<PodcastEntry>, type: PodcastType?, favoritesOnly: Boolean): List<PodcastEntry> {
    val byFav = if (favoritesOnly) entries.filter { it.isFavorite || it.isFavoriteLinked } else entries
    return if (type == null) byFav else byFav.filter { it.type == type }
}
