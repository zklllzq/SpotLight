package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.favorite.FavoriteMutationService
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageRunner
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ReadLaterOrganizeOutcome {
    data object Success : ReadLaterOrganizeOutcome()
    data object Empty : ReadLaterOrganizeOutcome()
    data object Duplicate : ReadLaterOrganizeOutcome()
    data object CapabilityDisabled : ReadLaterOrganizeOutcome()
    data class Failed(val message: String) : ReadLaterOrganizeOutcome()
}

/**
 * 稍后读列表 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。
 * Activity 级作用域（横竖屏切换子页不丢状态）。
 * 收藏写路径经 [FavoriteMutationService]（与 Home 共用资讯域定义）。
 */
class ReadLaterViewModel(
    private val readLaterDataStore: ReadLaterDataStore,
    favoritesDataStore: FavoritesDataStore,
    private val favoriteMutations: FavoriteMutationService,
    private val feedRepository: FeedRepository,
    private val inboxTriage: InboxTriageRunner,
    articleInsightDataStore: ArticleInsightDataStore,
    private val playback: PodcastPlaybackCoordinator,
    initialCachedFeedItems: List<FeedItem>,
) : ViewModel() {

    val allEntriesFlow: Flow<Map<String, ReadLaterEntry>> = readLaterDataStore.allEntriesFlow

    val lastOrganizeAt: StateFlow<Long> = readLaterDataStore.lastOrganizeAtFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val favoriteLinksFlow: Flow<Set<String>> = favoritesDataStore.favoriteLinks

    val articleInsights: StateFlow<Map<String, ArticleInsight>> =
        articleInsightDataStore.allEntriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _articlePodcastLinks = MutableStateFlow<Set<String>>(emptySet())
    val articlePodcastLinks: StateFlow<Set<String>> = _articlePodcastLinks.asStateFlow()

    private val _cachedFeedItems = MutableStateFlow(initialCachedFeedItems)
    val cachedFeedItems: StateFlow<List<FeedItem>> = _cachedFeedItems.asStateFlow()

    private val regroupTick = MutableStateFlow(0)
    private val _followSlice = MutableStateFlow<FollowMatchSlice?>(ReadLaterFollowSliceBootstrap.lastValue)
    val followSlice: StateFlow<FollowMatchSlice?> = _followSlice.asStateFlow()

    init {
        viewModelScope.launch {
            feedRepository.cachedItemsFlow().collect { items ->
                _cachedFeedItems.value = items
            }
        }
        viewModelScope.launch {
            playback.allPodcasts().collect { entries ->
                _articlePodcastLinks.value = entries
                    .filter { it.type == PodcastType.ARTICLE && it.status == PodcastStatus.SUCCESS }
                    .mapNotNull { it.articleLink }
                    .toSet()
            }
        }
        viewModelScope.launch {
            combine(_cachedFeedItems, regroupTick) { _, _ -> }
                .collect {
                    val resolved = withContext(Dispatchers.IO) {
                        AiUserProfileConsumer.resolveFollowMatchSliceForReadLaterGrouping()
                    }
                    _followSlice.value = resolved
                    ReadLaterFollowSliceBootstrap.lastValue = resolved
                }
        }
    }

    fun requestRegroup() {
        regroupTick.update { it + 1 }
    }

    fun toggleFavorite(link: String, add: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            favoriteMutations.setFavorite(link, favorite = add)
        }
    }

    suspend fun organize(displayEntries: List<ReadLaterEntry>): ReadLaterOrganizeOutcome {
        if (displayEntries.isEmpty()) return ReadLaterOrganizeOutcome.Empty
        val cachedByLink = _cachedFeedItems.value.associateBy { it.link }
        val feedItems = displayEntries.map { readLaterEntryToFeedItem(it, cachedByLink[it.link]) }
        val organizeResult = withContext(Dispatchers.IO) {
            inboxTriage.organizeReadLaterQueue(feedItems, reportToInferenceTaskList = true)
        }
        if (organizeResult.isFailure) {
            return when (organizeResult.exceptionOrNull()) {
                is InboxTriageDuplicateException -> ReadLaterOrganizeOutcome.Duplicate
                is AiCapabilityDisabledException -> ReadLaterOrganizeOutcome.CapabilityDisabled
                else -> ReadLaterOrganizeOutcome.Failed(
                    organizeResult.exceptionOrNull()?.message ?: "未知错误",
                )
            }
        }
        val ordered = organizeResult.getOrNull().orEmpty()
        if (ordered.isEmpty()) return ReadLaterOrganizeOutcome.Empty
        withContext(Dispatchers.IO) {
            val activeByLink = readLaterDataStore.getAll().filterValues { !it.archived }
            val mergedLinks = mergeReadLaterOrganizeLinks(
                existingOrderedLinks = emptyList(),
                activeByLink = activeByLink,
                pendingAiOrderedLinks = ordered.map { it.link },
            )
            readLaterDataStore.applyOrganizeResult(
                mergedLinks,
                System.currentTimeMillis(),
                linksOrganizedThisRun = activeByLink.keys,
            )
            AiUserProfileConsumer.resolveFollowMatchSliceForReadLaterGrouping()
        }
        requestRegroup()
        return ReadLaterOrganizeOutcome.Success
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ReadLaterViewModel(
                        readLaterDataStore = AppContainer.readLaterDataStore,
                        favoritesDataStore = AppContainer.favoritesDataStore,
                        favoriteMutations = FavoriteMutationService(
                            appScope = AppContainer.appScope,
                            favoritesDataStore = AppContainer.favoritesDataStore,
                            favoriteAutoSummaryDataStore = AppContainer.favoriteAutoSummaryDataStore,
                            topicClassificationDataStore = AppContainer.topicClassificationDataStore,
                            interruptedTaskDataStore = AppContainer.interruptedTaskDataStore,
                            inferenceTaskCoordinator = AppContainer.inferenceTaskCoordinator,
                            llmTaskRouter = AppContainer.llmTaskRouter,
                            onDeviceTaskQueue = AppContainer.onDeviceTaskQueue,
                            // 稍后读页无 Home FavoriteSummaryCoordinator；取消仍走队列/中断任务清理。
                            // 静默摘要入队由 Home 路径覆盖；此处加藏仍写 DataStore + 主题同步。
                            cancelFavoriteSummaryJob = {},
                            enqueueFavoriteSummaryAfterUserAction = {},
                            runMigrationBatchIfNeeded = {},
                            isAiProfileSchedulerInitialized = AppContainer::isAiProfileSchedulerInitialized,
                            aiProfileScheduler = AppContainer.aiProfileScheduler,
                            onBecameFavorite = { link ->
                                val entry = AppContainer.readLaterDataStore.getAll()[link]
                                com.xmankevin.lightspot.data.insight.triage.SkipToNowPolicy.apply(
                                    inbox = AppContainer.inboxTriageDataStore,
                                    writer = AppContainer.aiProfileReadingFactsWriter,
                                    link = link,
                                    title = entry?.title.orEmpty(),
                                    source = entry?.source.orEmpty(),
                                )
                            },
                        ),
                        feedRepository = AppContainer.feedRepository,
                        inboxTriage = AppContainer.aiRunners.inboxTriage,
                        articleInsightDataStore = AppContainer.articleInsightDataStore,
                        playback = AppContainer.podcastPlaybackCoordinator,
                        initialCachedFeedItems = AppContainer.coldStartFeed.peekColdStartFeedItemsForFactory(),
                    ) as T
            }
    }
}
