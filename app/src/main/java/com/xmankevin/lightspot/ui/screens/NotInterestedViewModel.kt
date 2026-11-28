package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「不感兴趣」列表 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。
 * Activity 级作用域（横竖屏切换子页不丢状态）。
 */
class NotInterestedViewModel(
    private val notInterestedDataStore: NotInterestedDataStore,
    private val readLinksDataStore: ReadLinksDataStore,
    private val favoritesDataStore: FavoritesDataStore,
    private val feedRepository: FeedRepository,
    private val snapshotStore: NotInterestedFeedItemSnapshotStore,
    private val playback: PodcastPlaybackCoordinator,
    initialCachedFeedItems: List<FeedItem>,
) : ViewModel() {

    val notInterestedLinksFlow: Flow<Set<String>> = notInterestedDataStore.notInterestedLinksFlow

    val entries: StateFlow<Map<String, NotInterestedEntry>> =
        notInterestedDataStore.entriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val readLinks: StateFlow<Set<String>> = readLinksDataStore.readLinks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val favoriteLinks: StateFlow<Set<String>> = favoritesDataStore.favoriteLinks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _articlePodcastLinks = MutableStateFlow<Set<String>>(emptySet())
    val articlePodcastLinks: StateFlow<Set<String>> = _articlePodcastLinks.asStateFlow()

    private val _cachedFeedItems = MutableStateFlow(initialCachedFeedItems)
    val cachedFeedItems: StateFlow<List<FeedItem>> = _cachedFeedItems.asStateFlow()

    private val _snapshots = MutableStateFlow<Map<String, FeedItem>>(emptyMap())
    val snapshots: StateFlow<Map<String, FeedItem>> = _snapshots.asStateFlow()

    private val _timestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val timestamps: StateFlow<Map<String, Long>> = _timestamps.asStateFlow()

    /**
     * v14810 QA bug6：占位（link-only）快照回填——从 feed 缓存/详情快照找真实元数据写回，
     * 使列表不再显示 1970 年/URL 片段标题。幂等，找到才写。
     */
    fun rehydratePlaceholderSnapshots() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val snaps = snapshotStore.getAll()
            val placeholders = snaps.values.filter {
                com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it)
            }
            if (placeholders.isEmpty()) return@launch
            var changed = false
            for (stub in placeholders) {
                val real = feedRepository.getCachedItemByLink(stub.link)
                    ?: continue
                if (com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery.isPlaceholderFeedItem(real)) {
                    continue
                }
                snapshotStore.save(stub.link, real)
                changed = true
            }
            if (changed) {
                _snapshots.value = snapshotStore.getAll()
            }
        }
    }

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
            notInterestedDataStore.notInterestedLinksFlow.collect {
                _snapshots.value = withContext(Dispatchers.IO) { snapshotStore.getAll() }
                _timestamps.value = withContext(Dispatchers.IO) {
                    notInterestedDataStore.getAllWithTimestamps()
                }
            }
        }
    }

    /** 移出不感兴趣：DataStore → 向量/快照 → NI 整理。 */
    fun remove(link: String) {
        viewModelScope.launch(Dispatchers.IO) {
            NotInterestedVectorRepository.completeNotInterestedRemoval(link)
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    NotInterestedViewModel(
                        notInterestedDataStore = AppContainer.notInterestedDataStore,
                        readLinksDataStore = AppContainer.readLinksDataStore,
                        favoritesDataStore = AppContainer.favoritesDataStore,
                        feedRepository = AppContainer.feedRepository,
                        snapshotStore = AppContainer.notInterestedFeedItemSnapshotStore,
                        playback = AppContainer.podcastPlaybackCoordinator,
                        initialCachedFeedItems = AppContainer.coldStartFeed.peekColdStartFeedItemsForFactory(),
                    ) as T
            }
    }
}
