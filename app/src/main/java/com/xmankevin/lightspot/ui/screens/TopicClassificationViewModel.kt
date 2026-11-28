package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.topic.TopicCoordinator
import com.xmankevin.lightspot.data.insight.store.BriefDraftEntry
import com.xmankevin.lightspot.data.insight.store.TopicInsight
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.data.insight.store.WatchlistEntry
import com.xmankevin.lightspot.data.llm.orchestration.InsightCapabilityCoordinator
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.BriefBuilderDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.prefs.TopicInsightDataStore
import com.xmankevin.lightspot.data.prefs.WatchlistDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 关注主题页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。
 * Activity 级作用域（横竖屏切换子页不丢状态）。
 */
class TopicClassificationViewModel(
    private val topicClassificationDataStore: TopicClassificationDataStore,
    private val favoritesDataStore: FavoritesDataStore,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val feedRepository: FeedRepository,
    private val topicInsightDataStore: TopicInsightDataStore,
    private val topicActions: TopicCoordinator,
    articleInsightDataStore: ArticleInsightDataStore,
    private val playback: PodcastPlaybackCoordinator,
    private val insightCapability: InsightCapabilityCoordinator,
    private val watchlist: WatchlistDataStore,
    private val briefBuilder: BriefBuilderDataStore,
) : ViewModel() {
    private val exceptionHandler = CoroutineExceptionHandler { _, t -> Log.e(TAG, "Unhandled", t) }
    private val _actionToast = MutableStateFlow<String?>(null)
    val actionToast: StateFlow<String?> = _actionToast.asStateFlow()

    init {
        viewModelScope.launch { topicActions.toasts.collect { _actionToast.value = it } }
    }

    fun retryTopicClassification() = topicActions.retryTopicClassification()
    fun runIncrementalTopicClassification(tags: List<String>) =
        topicActions.runIncrementalTopicClassification(tags)
    fun reclassifyAllWithCustomTopics() = topicActions.reclassifyAllWithCustomTopics()
    fun renameFavoriteTag(oldTag: String, newTag: String) = topicActions.renameFavoriteTag(oldTag, newTag)
    fun consumeActionToast() { _actionToast.value = null }

    val classificationStatus: StateFlow<String> =
        topicClassificationDataStore.classificationStatus
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                TopicTagSelectionRepository.lastStatus,
            )

    val tagToTopic: StateFlow<Map<String, String>> =
        topicClassificationDataStore.tagToTopic
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                TopicTagSelectionRepository.lastTagToTopic,
            )

    val customTopics: StateFlow<Set<String>> =
        topicClassificationDataStore.customTopics
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                TopicTagSelectionRepository.lastCustomTopics,
            )

    val hiddenTagsFlow: Flow<Set<String>> = topicClassificationDataStore.hiddenTags

    val favoriteLinksFlow: Flow<Set<String>> = favoritesDataStore.favoriteLinks

    val articleInsights: StateFlow<Map<String, ArticleInsight>> =
        articleInsightDataStore.allEntriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _articlePodcastLinks = MutableStateFlow<Set<String>>(emptySet())
    val articlePodcastLinks: StateFlow<Set<String>> = _articlePodcastLinks.asStateFlow()

    private val selectedTopicKey = MutableStateFlow("全部")

    @OptIn(ExperimentalCoroutinesApi::class)
    val topicInsight: StateFlow<TopicInsight?> = selectedTopicKey
        .flatMapLatest { topicInsightDataStore.observe(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _summaryTagsByLink = MutableStateFlow(TopicTagSelectionRepository.summaryTagsByLink)
    val summaryTagsByLink: StateFlow<Map<String, List<String>>> = _summaryTagsByLink.asStateFlow()

    private val _cachedFeedByLink = MutableStateFlow(TopicTagSelectionRepository.cachedFeedByLink)
    val cachedFeedByLink: StateFlow<Map<String, FeedItem>> = _cachedFeedByLink.asStateFlow()

    /** 标签快照（Screen 不重复算）。 */
    internal val tagSnapshot: StateFlow<TopicClassificationTagSnapshot> =
        kotlinx.coroutines.flow.combine(
            _summaryTagsByLink,
            favoritesDataStore.favoriteLinks,
            topicClassificationDataStore.hiddenTags,
        ) { tags, favorites, hidden ->
            buildTopicClassificationTagSnapshot(tags, favorites, hidden)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            buildTopicClassificationTagSnapshot(
                TopicTagSelectionRepository.summaryTagsByLink,
                emptySet(),
                emptySet(),
            ),
        )

    private val selectedTopic = MutableStateFlow<String?>(null)
    private val selectedTags = MutableStateFlow<Set<String>>(emptySet())

    /** 主题列表（Screen 不重复算）。 */
    internal val topics: StateFlow<List<String>> =
        kotlinx.coroutines.flow.combine(
            tagToTopic,
            customTopics,
            tagSnapshot,
            topicClassificationDataStore.hiddenTags,
        ) { tagToTopic, customTopics, snapshot, hiddenTags ->
            buildFollowTopicsOrdered(
                tagToTopic = tagToTopic,
                customTopics = customTopics,
                hiddenTags = hiddenTags,
                tagMentionCounts = snapshot.tagMentionCounts,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf("全部"))

    /** 主题显示提及数（Screen 不重复算）。 */
    internal val topicToCount: StateFlow<Map<String, Int>> =
        kotlinx.coroutines.flow.combine(
            tagToTopic,
            customTopics,
            tagSnapshot,
            topicClassificationDataStore.hiddenTags,
        ) { tagToTopic, customTopics, snapshot, hiddenTags ->
            buildFollowTopicDisplayCounts(
                topics = topics.value,
                tagToTopic = tagToTopic,
                customTopics = customTopics,
                hiddenTags = hiddenTags,
                tagMentionCounts = snapshot.tagMentionCounts,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** 当前主题下的标签列表（Screen 不重复算）。 */
    internal val tagsForTopic: StateFlow<List<String>> =
        kotlinx.coroutines.flow.combine(
            tagToTopic,
            selectedTopic,
            customTopics,
            tagSnapshot,
            topicClassificationDataStore.hiddenTags,
        ) { tagToTopic, selectedTopic, customTopics, snapshot, hiddenTags ->
            buildTagsForFollowTopic(
                tagToTopic = tagToTopic,
                selectedTopic = selectedTopic ?: "全部",
                customTopics = customTopics,
                hiddenTags = hiddenTags,
                tagMentionCounts = snapshot.tagMentionCounts,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 当前主题/标签下的资讯列表（Screen 不重复算）。 */
    internal val items: StateFlow<List<FeedItem>> =
        kotlinx.coroutines.flow.combine(
            tagSnapshot,
            tagToTopic,
            selectedTopic,
            selectedTags,
            topicClassificationDataStore.hiddenTags,
            customTopics,
            _cachedFeedByLink,
        ) { values: Array<Any?> ->
            @Suppress("UNCHECKED_CAST")
            val snapshot = values[0] as TopicClassificationTagSnapshot
            @Suppress("UNCHECKED_CAST")
            val tagToTopic = values[1] as Map<String, String>
            val selectedTopic = values[2] as String?
            @Suppress("UNCHECKED_CAST")
            val selectedTags = values[3] as Set<String>
            @Suppress("UNCHECKED_CAST")
            val hiddenTags = values[4] as Set<String>
            @Suppress("UNCHECKED_CAST")
            val customTopics = values[5] as Set<String>
            @Suppress("UNCHECKED_CAST")
            val cachedFeedByLink = values[6] as Map<String, FeedItem>
            if (snapshot.tagToLinks.isEmpty() || cachedFeedByLink.isEmpty()) {
                emptyList()
            } else {
                val linkSet = resolveTopicClassificationLinkSet(
                    snapshot = snapshot,
                    tagToTopic = tagToTopic,
                    customTopics = customTopics,
                    selectedTopic = selectedTopic,
                    selectedTags = selectedTags,
                    hiddenTags = hiddenTags,
                )
                linkSet.mapNotNull { cachedFeedByLink[it] }
                    .sortedByDescending { com.xmankevin.lightspot.util.time.parsePubDateForLabel(it.pubDate) }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TopicTagSelectionRepository.lastItems)

    fun setSelectedTopic(topic: String?) {
        selectedTopic.value = topic
    }

    fun setSelectedTags(tags: Set<String>) {
        selectedTags.value = tags
    }

    init {
        viewModelScope.launch {
            playback.allPodcasts().collect { entries ->
                _articlePodcastLinks.value = entries
                    .filter { it.type == PodcastType.ARTICLE && it.status == PodcastStatus.SUCCESS }
                    .mapNotNull { it.articleLink }
                    .toSet()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            sanitizeUrlKeysAndStatus()
            if (_summaryTagsByLink.value.isNotEmpty() && _cachedFeedByLink.value.isNotEmpty()) return@launch
            refreshSummariesAndFeed()
        }
    }

    /** 进页首帧后调用：订阅收藏摘要流，后续变化才重算。 */
    fun startSummarySubscription() {
        viewModelScope.launch {
            favoriteAutoSummaryDataStore.allEntriesFlow.collect { allEntries ->
                val tagsMap = allEntries.mapValues { (_, entry) ->
                    entry.tags.filter { it.isNotBlank() }
                }
                if (tagsMap != _summaryTagsByLink.value) {
                    val feedMap = withContext(Dispatchers.IO) {
                        val baseFeedMap = feedRepository.getCachedOnly().associateBy { it.link }
                        TopicTagSelectionRepository.buildFeedMapWithFallback(baseFeedMap, allEntries)
                    }
                    applySummaryCache(tagsMap, feedMap)
                }
            }
        }
    }

    fun setSelectedTopicKey(key: String) {
        selectedTopicKey.value = key
        if (key.isBlank() || key == "全部") return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                insightCapability.refreshTopicInsight(key, items.value)
            }.onFailure { e -> android.util.Log.w(TAG, "refresh topic insight failed", e) }
        }
    }

    fun addHiddenTag(tag: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { topicClassificationDataStore.addHiddenTag(tag) }
                .onFailure { e -> android.util.Log.e(TAG, "隐藏标签失败", e) }
        }
    }

    fun addCustomTopic(topic: String, mergeTag: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                topicClassificationDataStore.addCustomTopic(topic)
                if (mergeTag != null) {
                    topicClassificationDataStore.mergeTagToTopic(mapOf(mergeTag to topic))
                }
            }.onFailure { e -> android.util.Log.e(TAG, "添加主题/合并标签失败", e) }
        }
    }

    fun removeCustomTopic(topic: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { topicClassificationDataStore.removeCustomTopic(topic) }
                .onFailure { e -> android.util.Log.e(TAG, "移除主题失败", e) }
        }
    }

    fun mergeTagToTopic(tag: String, topic: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { topicClassificationDataStore.mergeTagToTopic(mapOf(tag to topic)) }
                .onFailure { e -> android.util.Log.e(TAG, "修改归属主题失败", e) }
        }
    }

    fun addToWatchlist(topicName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            watchlist.upsert(
                WatchlistEntry(
                    id = UUID.randomUUID().toString(),
                    name = topicName,
                    type = "主题",
                ),
            )
        }
    }

    fun addBriefDraft(topicName: String, insight: TopicInsight?) {
        viewModelScope.launch(Dispatchers.IO) {
            val generated = runCatching {
                insightCapability.generateBrief(topicName, items.value)
            }.getOrNull()
            if (generated != null) return@launch
            briefBuilder.upsert(
                BriefDraftEntry(
                    id = UUID.randomUUID().toString(),
                    title = "$topicName 研究简报",
                    topic = topicName,
                    keyFindings = insight?.consensus ?: emptyList(),
                    disagreements = insight?.disagreements ?: emptyList(),
                    unknowns = insight?.missingPerspectives ?: emptyList(),
                ),
            )
        }
    }

    suspend fun lastIncrementalSignature(): String? =
        withContext(Dispatchers.IO) { topicClassificationDataStore.getLastIncrementalSignature() }

    suspend fun setLastIncrementalSignature(signature: String?) {
        withContext(Dispatchers.IO) {
            topicClassificationDataStore.setLastIncrementalSignature(signature)
        }
    }

    private suspend fun sanitizeUrlKeysAndStatus() {
        val storedStatus = topicClassificationDataStore.classificationStatus.first()
        val current = topicClassificationDataStore.getTagToTopic()
        val urlCount = current.keys.count { it.startsWith("http://") || it.startsWith("https://") }
        if (urlCount > 0) {
            val cleaned = current.filterKeys { key ->
                !key.startsWith("http://") && !key.startsWith("https://")
            }
            if (cleaned.isNotEmpty()) {
                topicClassificationDataStore.setTagToTopic(cleaned)
            }
        }
        val effectiveData = if (urlCount > 0) {
            current.filterKeys { !it.startsWith("http://") && !it.startsWith("https://") }
        } else {
            current
        }
        if (storedStatus != TOPIC_STATUS_COMPLETED && effectiveData.isNotEmpty()) {
            topicClassificationDataStore.setClassificationStatus(TOPIC_STATUS_COMPLETED)
        }
    }

    private suspend fun refreshSummariesAndFeed() {
        val allEntries = favoriteAutoSummaryDataStore.getAll()
        val tagsMap = allEntries.mapValues { (_, entry) ->
            entry.tags.filter { it.isNotBlank() }
        }
        val baseFeedMap = feedRepository.getCachedOnly().associateBy { it.link }
        val feedMap = TopicTagSelectionRepository.buildFeedMapWithFallback(baseFeedMap, allEntries)
        applySummaryCache(tagsMap, feedMap)
    }

    private fun applySummaryCache(
        tagsMap: Map<String, List<String>>,
        feedMap: Map<String, FeedItem>,
    ) {
        _summaryTagsByLink.value = tagsMap
        _cachedFeedByLink.value = feedMap
        TopicTagSelectionRepository.summaryTagsByLink = tagsMap
        TopicTagSelectionRepository.cachedFeedByLink = feedMap
    }

    companion object {
        private const val TAG = "TopicClassification"

        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TopicClassificationViewModel(
                        topicClassificationDataStore = AppContainer.topicClassificationDataStore,
                        favoritesDataStore = AppContainer.favoritesDataStore,
                        favoriteAutoSummaryDataStore = AppContainer.favoriteAutoSummaryDataStore,
                        feedRepository = AppContainer.feedRepository,
                        topicInsightDataStore = AppContainer.topicInsightDataStore,
                        topicActions = AppContainer.topicCoordinator,
                        articleInsightDataStore = AppContainer.articleInsightDataStore,
                        playback = AppContainer.podcastPlaybackCoordinator,
                        insightCapability = AppContainer.insightCapabilityCoordinator,
                        watchlist = AppContainer.watchlistDataStore,
                        briefBuilder = AppContainer.briefBuilderDataStore,
                    ) as T
            }
    }
}
