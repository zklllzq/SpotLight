package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.favorite.FavoriteMutationService
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.foregroundWorkSlotForTaskType
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRegistry
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkRunPendingStore
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.llm.queue.InterruptedTaskPendingRemovalStore
import com.xmankevin.lightspot.data.llm.translate.TranslationNotifyHost
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskListFilterDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskListFilterPrefs
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InferenceTaskListViewModelDependencies(
    val history: InferenceTaskHistoryDataStore,
    val filters: InferenceTaskListFilterDataStore,
    val coordinator: InferenceTaskCoordinator,
    val interrupted: InterruptedTaskDataStore,
    val playback: PodcastPlaybackCoordinator,
    val translationNotify: TranslationNotifyHost,
    val feedRepository: FeedRepository,
    val showOriginalTitleInList: ShowOriginalTitleInListDataStore,
    val onDeviceLlm: OnDeviceLlmDataStore,
    val isInboxTriageDisabledNow: () -> Boolean,
    val cancelCloudTask: (String) -> Unit,
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val preVecScheduler: PreVecScheduler,
    val topicClassification: TopicClassificationDataStore,
    val favoriteMutations: FavoriteMutationService,
)

/**
 * 推理任务列表页 ViewModel：维护排序后的历史记录与 displayTitlesByLink 缓存（防抖计算），
 * Screen 只订本 VM，依赖从 Factory 注入，身体不读总容器。播客读写走 [PodcastPlaybackCoordinator]。
 */
class InferenceTaskListViewModel(
    private val deps: InferenceTaskListViewModelDependencies,
) : ViewModel() {

    private val _historyRecords = MutableStateFlow<List<InferenceTaskRecord>>(emptyList())
    val historyRecords: StateFlow<List<InferenceTaskRecord>> = _historyRecords.asStateFlow()

    private val _displayTitlesByLink = MutableStateFlow<Map<String, String>>(emptyMap())
    val displayTitlesByLink: StateFlow<Map<String, String>> = _displayTitlesByLink.asStateFlow()

    private val _filterPrefs = MutableStateFlow(InferenceTaskListFilterPrefs())
    val filterPrefs: StateFlow<InferenceTaskListFilterPrefs> = _filterPrefs.asStateFlow()

    /** 正在落盘移除的中断卡。列表和运行中集合同一帧读它，出队时不露出待重试。 */
    val interruptedPendingRemovalIds: StateFlow<Set<String>> = InterruptedTaskPendingRemovalStore.pendingIds

    /** 已中断卡：扣掉正在落盘移除的（完成/取消后不闪回红色原因卡）。 */
    val interruptedTasks: StateFlow<List<InterruptedTaskDescriptor>> =
        combine(
            deps.interrupted.flow().onEach { list ->
                InterruptedTaskPendingRemovalStore.acknowledgeAbsent(list.map { it.taskId }.toSet())
            },
            InterruptedTaskPendingRemovalStore.pendingIds,
        ) { list, pending ->
            if (pending.isEmpty()) list else list.filterNot { it.taskId in pending }
        }
            .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), emptyList())

    /** 当前仍存在的播客 entry id 集合（播客删除后从播放门面移除），供历史卡片判断是否展示「前往」按钮。 */
    val existingPodcastEntryIds: StateFlow<Set<String>> = deps.playback.allPodcasts()
        .map { list -> list.map { it.id }.toSet() }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), emptySet())

    val inboxTriageCapabilityEnabled: StateFlow<Boolean> =
        deps.onDeviceLlm.modelChoiceForCapability(AiCapability.HOME_INBOX_TRIAGE)
            .map { it != ModelChoice.DISABLED }
            .stateIn(
                viewModelScope,
                kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
                !deps.isInboxTriageDisabledNow(),
            )

    /** 每日播客 taskId → dailyDate（yyyy-MM-dd），供列表副标题展示资讯来源日期。 */
    val podcastDailyDateByTaskId: StateFlow<Map<String, String>> = deps.playback.allPodcasts()
        .map { list ->
            list.mapNotNull { entry ->
                entry.dailyDate?.takeIf { it.isNotBlank() }?.let { entry.id to it }
            }.toMap()
        }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), emptyMap())

    private var titlesJob: Job? = null

    init {
        viewModelScope.launch {
            deps.filters.filterPrefs.collect { prefs ->
                _filterPrefs.value = prefs
            }
        }
        viewModelScope.launch {
            combine(
                deps.history.recordsFlow(),
                deps.coordinator.batchHistoryPreviewTick,
            ) { stored, _ ->
                val previews = deps.coordinator.snapshotBatchHistoryPreviews()
                val storedIds = stored.map { it.taskId }.toSet()
                previews.values.filter { it.taskId !in storedIds } + stored
            }.catch { e ->
                android.util.Log.e("InferenceTaskListVM", "history combine failed", e)
            }.collect { merged ->
                val storedIds = merged.map { it.taskId }.toSet()
                deps.coordinator.snapshotBatchHistoryPreviews().keys
                    .filter { it in storedIds }
                    .forEach { deps.coordinator.clearBatchHistoryPreview(it) }
                val sorted = withContext(Dispatchers.Default) {
                    merged.sortedByDescending { it.completedAt }
                }
                _historyRecords.value = sorted
                titlesJob?.cancel()
                titlesJob = viewModelScope.launch {
                    delay(200)
                    computeDisplayTitles(sorted)
                }
            }
        }
        // S3: 翻译完成后（缓存已落盘）触发刷新列表标题
        viewModelScope.launch {
            deps.translationNotify.translationCompletedForListRefresh.collect {
                notifyRunningCountDecreased()
            }
        }
    }

    fun toggleDateLabel(label: String?) {
        val current = _filterPrefs.value
        val nextLabels = if (label == null) {
            emptySet()
        } else if (label in current.selectedDateLabels) {
            current.selectedDateLabels - label
        } else {
            current.selectedDateLabels + label
        }
        persistFilter(current.copy(selectedDateLabels = nextLabels))
    }

    fun toggleCapability(capability: AiCapability?) {
        val current = _filterPrefs.value
        val nextKeys = if (capability == null) {
            emptySet()
        } else if (capability.key in current.selectedCapabilityKeys) {
            current.selectedCapabilityKeys - capability.key
        } else {
            current.selectedCapabilityKeys + capability.key
        }
        persistFilter(current.copy(selectedCapabilityKeys = nextKeys))
    }

    fun setStatusFilter(status: InferenceTaskListStatusFilter) {
        persistFilter(_filterPrefs.value.copy(selectedStatus = status))
    }

    private fun persistFilter(prefs: InferenceTaskListFilterPrefs) {
        _filterPrefs.value = prefs
        viewModelScope.launch(Dispatchers.IO) {
            deps.filters.saveFilterPrefs(prefs)
        }
    }

    private suspend fun computeDisplayTitles(records: List<InferenceTaskRecord>) {
        val links = records.mapNotNull { it.articleLink }.distinct()
        if (links.isEmpty()) {
            _displayTitlesByLink.update { emptyMap() }
            return
        }
        val result = withContext(Dispatchers.IO) {
            val transMap = deps.feedRepository.getTranslationMap()
            val byLink = records.filter { it.articleLink != null }.associateBy { it.articleLink!! }
            links.associateWith { link ->
                val rec = byLink[link]
                val orig = rec?.articleTitle ?: ""
                val trans = transMap[link]
                val showOrig = deps.showOriginalTitleInList.getShowOriginalTitleInList(link)
                if (showOrig == false && trans != null && trans.translatedTitle.isNotBlank()) trans.translatedTitle else orig
            }
        }
        _displayTitlesByLink.update { current ->
            if (current == result) current else result
        }
    }

    /** 队列任务数减少时由 Screen 调用，触发一次 displayTitles 刷新（与原有 refreshTrigger 行为一致）。 */
    fun notifyRunningCountDecreased() {
        titlesJob?.cancel()
        titlesJob = viewModelScope.launch {
            delay(200)
            computeDisplayTitles(_historyRecords.value)
        }
    }

    /** 推理历史「AI 分流」卡：用户手动重新分流，写入走首页 VM 同一入口。 */
    fun forceInboxTriageFromUser() {
        if (deps.isInboxTriageDisabledNow()) {
            return
        }
        InboxTriageResumeGate.requestResume(InboxTriageResumeGate.REASON_USER_FORCE)
    }

    /** 推理列表内失败后台任务卡片「重试」：仅续跑未完成条目。 */
    fun retryFailedBackgroundTask(lane: BackgroundPreVecLane) {
        deps.preVecScheduler.retryFailedBackgroundLane(lane)
    }

    fun recordKey(record: InferenceTaskRecord): String =
        deps.history.recordKey(record)

    fun snapshotForegroundQueue(): Pair<List<InferenceTaskState>, List<InferenceTaskState>> {
        val snap = deps.coordinator.queueState.value
        return snap.runningTasks.filter { !it.isBackgroundBatch } to snap.queuedTasks
    }

    fun removeInterrupted(taskId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { deps.interrupted.removeByTaskId(taskId) }
        }
    }

    suspend fun removeHistoryAndInterrupted(historyKeys: Set<String>, interruptedIds: Set<String>) {
        withContext(Dispatchers.IO) {
            if (historyKeys.isNotEmpty()) {
                deps.history.removeRecordsByRecordKeys(historyKeys)
            }
            if (interruptedIds.isNotEmpty()) {
                deps.interrupted.removeByTaskIds(interruptedIds)
            }
        }
    }

    /** 取消前台推理任务；batch 卡经 [ForegroundWorkResumeRegistry] 统一终态，禁止裸 taskCancelled。 */
    fun cancelForegroundTask(task: InferenceTaskState) {
        val slot = foregroundWorkSlotForTaskType(task.taskType)
        if (slot != null) {
            deps.coordinator.markForegroundTaskCancelling(task.taskId)
            val isCloudLike = InferenceBackendLabels.isCloudLikeBackend(task.backend)
            if (slot == ForegroundWorkSlot.HomeInboxTriage) {
                viewModelScope.launch(Dispatchers.IO) {
                    ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeInboxTriage)
                    if (isCloudLike) {
                        deps.cancelCloudTask(task.taskId)
                    } else {
                        deps.onDeviceTaskQueue.cancelTask(task.taskId)
                    }
                    ForegroundWorkResumeRegistry.cancelForegroundWork(task.taskId, task.taskType)
                }
                return
            }
            if (isCloudLike) {
                deps.cancelCloudTask(task.taskId)
            } else {
                deps.onDeviceTaskQueue.cancelTask(task.taskId)
            }
            viewModelScope.launch(Dispatchers.IO) {
                ForegroundWorkResumeRegistry.cancelForegroundWork(task.taskId, task.taskType)
            }
            return
        }
        val favoriteLink = task.articleLink?.takeIf { InferenceTaskCoordinator.isFavoriteSummaryTaskType(task.taskType) }
        if (favoriteLink != null) {
            deps.favoriteMutations.undoFavoriteForCancelledSummary(favoriteLink)
            return
        }
        val isCloudLike = InferenceBackendLabels.isCloudLikeBackend(task.backend)
        if (task.taskType == "主题分类") {
            viewModelScope.launch(Dispatchers.IO) {
                if (isCloudLike) {
                    deps.cancelCloudTask(task.taskId)
                    deps.coordinator.taskCancelled(task.taskId)
                } else {
                    deps.onDeviceTaskQueue.cancelTask(task.taskId)
                }
                TopicClassificationRunGuard.cancelRun(deps.topicClassification)
            }
            return
        }
        val isPodcast = task.taskType in listOf("文章播客", "每日播客", "话题播客")
        if (isCloudLike) deps.cancelCloudTask(task.taskId) else deps.onDeviceTaskQueue.cancelTask(task.taskId)
        // 播客卡由 PodcastService 登记，端侧队列不代它出队。
        if (isCloudLike || isPodcast) deps.coordinator.requestTaskCancelled(task.taskId)
        if (isPodcast) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { deps.playback.deletePodcast(task.taskId) }
            }
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
                    InferenceTaskListViewModel(
                        deps = InferenceTaskListViewModelDependencies(
                            history = AppContainer.inferenceTaskHistoryDataStore,
                            filters = AppContainer.inferenceTaskListFilterDataStore,
                            coordinator = AppContainer.inferenceTaskCoordinator,
                            interrupted = AppContainer.interruptedTaskDataStore,
                            playback = AppContainer.podcastPlaybackCoordinator,
                            translationNotify = AppContainer.translationNotify,
                            feedRepository = AppContainer.feedRepository,
                            showOriginalTitleInList = AppContainer.showOriginalTitleInListDataStore,
                            onDeviceLlm = AppContainer.onDeviceLlmDataStore,
                            isInboxTriageDisabledNow = {
                                AppContainer.llmTaskRouter.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE)
                            },
                            cancelCloudTask = { AppContainer.llmTaskRouter.cancelCloudTask(it) },
                            onDeviceTaskQueue = AppContainer.onDeviceTaskQueue,
                            preVecScheduler = AppContainer.preVecScheduler,
                            topicClassification = AppContainer.topicClassificationDataStore,
                            favoriteMutations = FavoriteMutationService(
                                appScope = AppContainer.appScope,
                                favoritesDataStore = AppContainer.favoritesDataStore,
                                favoriteAutoSummaryDataStore = AppContainer.favoriteAutoSummaryDataStore,
                                topicClassificationDataStore = AppContainer.topicClassificationDataStore,
                                interruptedTaskDataStore = AppContainer.interruptedTaskDataStore,
                                inferenceTaskCoordinator = AppContainer.inferenceTaskCoordinator,
                                llmTaskRouter = AppContainer.llmTaskRouter,
                                onDeviceTaskQueue = AppContainer.onDeviceTaskQueue,
                                // 任务列表无 Home FavoriteSummaryCoordinator：被取消的摘要协程由队列取消后自行收尾；
                                // 本页只撤销收藏，不加藏、不入队摘要。
                                cancelFavoriteSummaryJob = {},
                                enqueueFavoriteSummaryAfterUserAction = {},
                                runMigrationBatchIfNeeded = {},
                                isAiProfileSchedulerInitialized = AppContainer::isAiProfileSchedulerInitialized,
                                aiProfileScheduler = AppContainer.aiProfileScheduler,
                            ),
                        ),
                    ) as T
            }
    }
}
