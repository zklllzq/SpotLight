package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
/**
 * 关注主题页 + 「选择主题或标签」面板共用的标签/资讯缓存仓库。
 * 主题页 ViewModel 与面板预热都从本仓库取，避免两份各自碰进程容器的缓存互相覆盖。
 */
object TopicTagSelectionRepository {
    private val rt get() = InsightStoreGraph.require()


    /** 关注主题页进程内缓存：避免每次进入页面都重新做一次全量 IO 读取。 */
    var summaryTagsByLink: Map<String, List<String>> = emptyMap()
        internal set
    var cachedFeedByLink: Map<String, FeedItem> = emptyMap()
        internal set

    /** 上次计算出的资讯卡片列表：旋转重挂时 items 初值用它，避免空列表导致 LazyColumn snap 回顶。 */
    var lastItems: List<FeedItem> = emptyList()

    /** 上次增量分类请求签名（内存回退；权威在 [TopicClassificationDataStore]）。 */
    var lastIncrementalRequestSignature: String? = null

    /** 重挂首帧避免 status/tagToTopic 空初值闪空门控。 */
    var lastStatus: String = "idle"
    var lastTagToTopic: Map<String, String> = emptyMap()
    var lastCustomTopics: Set<String> = emptySet()

    /** 「选择主题或标签」面板 mention/hidden 预热缓存。 */
    @Volatile
    private var panelMention: Map<String, Int> = emptyMap()

    @Volatile
    private var panelHiddenTags: Set<String> = emptySet()

    @Volatile
    private var panelReady: Boolean = false

    fun panelSnapshot(): Pair<Map<String, Int>, Set<String>>? =
        if (panelReady) panelMention to panelHiddenTags else null

    /** 从收藏摘要 DataStore 刷新进程内缓存，供标签选择面板与关注主题页共用。 */
    suspend fun refreshSummaryCache(
        favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
        feedRepository: FeedRepository,
    ): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val allEntries = favoriteAutoSummaryDataStore.getAll()
        val tagsMap = allEntries.mapValues { (_, entry) ->
            entry.tags.filter { it.isNotBlank() }
        }
        val baseFeedMap = feedRepository.getCachedOnly().associateBy { it.link }
        val feedMap = buildFeedMapWithFallback(baseFeedMap, allEntries)
        summaryTagsByLink = tagsMap
        cachedFeedByLink = feedMap
        tagsMap
    }

    /** 打开「选择主题或标签」面板前拉取最新 mention 与 hidden 口径，并写入面板缓存。 */
    suspend fun resolveTagSelectionFollowInputs(
        favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
        feedRepository: FeedRepository,
        favoritesDataStore: FavoritesDataStore,
        topicClassificationDataStore: TopicClassificationDataStore,
    ): Pair<Map<String, Int>, Set<String>> = withContext(Dispatchers.IO) {
        val summaryTags = refreshSummaryCache(favoriteAutoSummaryDataStore, feedRepository)
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val hiddenTags = topicClassificationDataStore.getHiddenTags()
        val mention = tagMentionCountsForFollowUi(
            summaryTagsByLink = summaryTags,
            favoriteLinks = favoriteLinks,
            hiddenTags = hiddenTags,
        )
        panelMention = mention
        panelHiddenTags = hiddenTags
        panelReady = true
        mention to hiddenTags
    }

    /**
     * 打开面板用：有缓存则立刻返回（后台静默刷新）；无缓存才挂起等 IO。
     * 消除「点添加 → 等 IO → 再弹面板」的体感卡顿。
     */
    suspend fun resolveTagSelectionFollowInputsForOpen(
        refreshScope: CoroutineScope? = null,
    ): Pair<Map<String, Int>, Set<String>> {
        val cached = panelSnapshot()
        if (cached != null) {
            refreshScope?.launch(Dispatchers.IO) {
                runCatching {
                    resolveTagSelectionFollowInputs(
                        rt.favoriteAutoSummaryDataStore,
                        rt.feedRepository,
                        rt.favoritesDataStore,
                        rt.topicClassificationDataStore,
                    )
                }
            }
            return cached
        }
        return resolveTagSelectionFollowInputs(
            rt.favoriteAutoSummaryDataStore,
            rt.feedRepository,
            rt.favoritesDataStore,
            rt.topicClassificationDataStore,
        )
    }

    /** 与关注主题页一致的标签提及数（仅收藏、排除隐藏标签）。 */
    fun tagMentionCountsForFollowUi(
        summaryTagsByLink: Map<String, List<String>>,
        favoriteLinks: Set<String>,
        hiddenTags: Set<String>,
    ): Map<String, Int> {
        val tagMentionCounts = mutableMapOf<String, Int>()
        for ((link, tags) in summaryTagsByLink) {
            if (link !in favoriteLinks) continue
            for (tag in tags) {
                if (tag in hiddenTags) continue
                tagMentionCounts[tag] = (tagMentionCounts[tag] ?: 0) + 1
            }
        }
        return tagMentionCounts
    }

    fun buildFeedMapWithFallback(
        baseFeedMap: Map<String, FeedItem>,
        summaryEntries: Map<String, FavoriteAutoSummaryEntry>,
    ): Map<String, FeedItem> {
        val result = baseFeedMap.toMutableMap()
        for ((link, entry) in summaryEntries) {
            if (link !in result) {
                val fallbackPubDate = if (entry.generatedAt > 0L) {
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                        .format(java.util.Date(entry.generatedAt))
                } else {
                    ""
                }
                result[link] = FeedItem(
                    title = entry.oneLineSummary.take(80),
                    link = link,
                    description = entry.oneLineSummary,
                    pubDate = fallbackPubDate,
                    source = "",
                )
            }
        }
        return result
    }
}
