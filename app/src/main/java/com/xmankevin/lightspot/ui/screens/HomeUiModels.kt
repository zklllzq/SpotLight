package com.xmankevin.lightspot.ui.screens

import androidx.compose.runtime.Immutable
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

enum class FilterMode { ALL, UNREAD, READ, FAVORITES }

@Immutable
data class DisplayCopyState(
    val formattedTitles: Map<String, String> = emptyMap(),
    val formattedDescSnippets: Map<String, String> = emptyMap(),
)

@Immutable
data class FeedState(
    val items: List<FeedItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshJustCancelled: Boolean = false,
    /** 1 分钟冷却拦住了这次刷新。胶囊收完之前保持为真，不跟 Toast 一起被清掉。 */
    val refreshBlockedByCooldown: Boolean = false,
    /** 这次资讯刷新失败。胶囊按成功的方式收完之前保持为真。 */
    val refreshFailed: Boolean = false,
    /** 这次资讯刷新只有部分源成功。胶囊按成功的方式收完之前保持为真。 */
    val refreshPartialSuccess: Boolean = false,
    /** 本次刷新结束且 link 集合未变；HomeScreen 据此跳过「刷新完成」Toast。 */
    val refreshCompletedWithoutItemChanges: Boolean = false,
    val error: String? = null,
    val readLinks: Set<String> = emptySet(),
    val selectedSources: Set<String> = emptySet(),
    val selectedDateLabel: String? = null,
    val selectedDateLabels: Set<String> = emptySet(),
    val selectedFilterModes: Set<FilterMode> = emptySet(),
    val filterMode: FilterMode = FilterMode.ALL,
    val favoriteLinks: Set<String> = emptySet(),
    val aggregatedFavoriteTags: List<String> = emptyList(),
    /** 用户标记为「不感兴趣」的资讯 link 集合 */
    val notInterestedLinks: Set<String> = emptySet(),
)

typealias ArticleState = com.xmankevin.lightspot.data.article.ArticleState

typealias SearchState = com.xmankevin.lightspot.data.llm.aisearch.SearchState

typealias SummaryState = com.xmankevin.lightspot.data.llm.summary.SummaryState

typealias NotInterestedEntrySource = com.xmankevin.lightspot.data.insight.favorite.NotInterestedEntrySource
typealias PendingNotInterestedRequest = com.xmankevin.lightspot.data.insight.favorite.PendingNotInterestedRequest

typealias TranslationState = com.xmankevin.lightspot.data.article.TranslationState
typealias ArticleSessionUiState = com.xmankevin.lightspot.data.article.ArticleSessionUiState

data class HomeUiState(
    val feed: FeedState = FeedState(),
    val displayCopy: DisplayCopyState = DisplayCopyState(),
    val favoriteToastMessage: String? = null,
    val toastMessage: String? = null,
    val favoriteAutoSummaryGenerating: Boolean = false,
    val favoriteAutoSummarySkipReason: String? = null,
)

/** 全局 Toast 相关字段，用于按需订阅以减少重组 */
@Immutable
data class ToastFields(
    val favoriteToastMessage: String? = null,
    val toastMessage: String? = null,
    val favoriteAutoSummaryGenerating: Boolean = false,
    val favoriteAutoSummarySkipReason: String? = null,
)

internal fun buildAutoCacheItemsSignature(items: List<FeedItem>): String {
    if (items.isEmpty()) return "0"
    val sizePart = items.size.toString()
    val head = items.take(8).joinToString("|") { "${it.link}#${it.pubDate}" }
    val tail = items.takeLast(2).joinToString("|") { "${it.link}#${it.pubDate}" }
    return "$sizePart:$head:$tail"
}

internal const val INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE = "待 AI 画像任务生成后决定"

internal fun shouldDeferAiInsightWorkerForActiveTriage(
    triageRunning: Boolean,
    triageInForegroundQueue: Boolean,
    triageRunPending: Boolean,
): Boolean = HomeForegroundPipeline.shouldDeferInsightWorkerForActiveTriage(
    triageRunning = triageRunning,
    triageInForegroundQueue = triageInForegroundQueue,
    triageRunPending = triageRunPending,
)

internal fun buildInitialDisplayCopyForFeed(
    formattedTitles: Map<String, String>,
    formattedDescSnippets: Map<String, String> = emptyMap(),
): DisplayCopyState {
    if (formattedTitles.isEmpty() && formattedDescSnippets.isEmpty()) return DisplayCopyState()
    return DisplayCopyState(
        formattedTitles = formattedTitles,
        formattedDescSnippets = formattedDescSnippets,
    )
}

internal fun mergeDisplayCopyState(
    current: DisplayCopyState,
    maps: FeedDisplayCopySidecarSync.DisplayMaps,
): DisplayCopyState = DisplayCopyState(
    formattedTitles = current.formattedTitles + maps.formattedTitles,
    formattedDescSnippets = current.formattedDescSnippets + maps.formattedDescSnippets,
)

/** 搜索态 displayCopy 须含 AI 结果（在前），否则语义命中不在关键词列表里时标题/副标题空。 */
internal fun feedItemsForDisplayCopyRefresh(
    isSearchMode: Boolean,
    searchQuery: String,
    searchResults: List<FeedItem>,
    aiSearchResults: List<FeedItem>,
    feedItems: List<FeedItem>,
): List<FeedItem> {
    if (!isSearchMode || searchQuery.isBlank()) return feedItems
    if (aiSearchResults.isEmpty()) return searchResults
    val seen = HashSet<String>(aiSearchResults.size + searchResults.size)
    val out = ArrayList<FeedItem>(aiSearchResults.size + searchResults.size)
    for (item in aiSearchResults) {
        if (seen.add(item.link)) out.add(item)
    }
    for (item in searchResults) {
        if (seen.add(item.link)) out.add(item)
    }
    return out
}

internal data class DisplayCopyRefreshInputs(
    val itemLinks: List<String>,
    val items: List<FeedItem>,
    val heapItems: List<FeedItem> = emptyList(),
    val searchQuery: String,
    val translations: Map<String, TranslationCacheEntry>,
    val perItemShowOriginal: Map<String, Boolean>,
    /** 完整资讯表已到手。之前列表与组成员都是剥了摘要的首屏快照，展示副本只读不写。 */
    val completeReady: Boolean = true,
)

internal fun extrasOutsideFirstScreen(
    first: List<FeedItem>,
    extras: List<FeedItem>,
): List<FeedItem> {
    if (extras.isEmpty()) return emptyList()
    val seen = HashSet<String>(first.size + extras.size)
    for (item in first) {
        if (item.link.isNotBlank()) seen.add(item.link)
    }
    val out = ArrayList<FeedItem>(extras.size)
    for (item in extras) {
        val link = item.link
        if (link.isBlank() || !seen.add(link)) continue
        out.add(item)
    }
    return out
}

/**
 * 组成员可能来自冷启动首屏快照，摘要与正文已在落盘时剥掉；同 link 在列表里有完整条目时必须用列表那份，
 * 否则展示副本按空摘要重写，随后列表那份又写回，每轮整份重写列表索引。
 */
internal fun heapItemsForDisplayCopy(
    visibleHeaps: List<HomeTopicVisibleHeap>,
    coldStartMembers: List<FeedItem>,
    feedItems: List<FeedItem>,
): List<FeedItem> {
    val full = HashMap<String, FeedItem>(feedItems.size * 2)
    for (item in feedItems) {
        if (item.link.isNotBlank()) full.putIfAbsent(item.link, item)
    }
    val out = ArrayList<FeedItem>(visibleHeaps.size * 4 + coldStartMembers.size)
    val seen = HashSet<String>()
    for (heap in visibleHeaps) {
        for (article in heap.articles) {
            val item = article.item
            if (item.link.isNotBlank() && seen.add(item.link)) out.add(full[item.link] ?: item)
        }
    }
    for (item in coldStartMembers) {
        if (item.link.isNotBlank() && seen.add(item.link)) out.add(full[item.link] ?: item)
    }
    return out
}

internal fun buildDisplayCopyItemLinks(
    feedItems: List<FeedItem>,
    heapItems: List<FeedItem>,
): List<String> {
    if (heapItems.isEmpty()) return feedItems.map { it.link }
    val out = ArrayList<String>(feedItems.size + heapItems.size)
    val seen = HashSet<String>(feedItems.size + heapItems.size)
    for (item in feedItems) {
        if (item.link.isNotBlank() && seen.add(item.link)) out.add(item.link)
    }
    for (item in heapItems) {
        if (item.link.isNotBlank() && seen.add(item.link)) out.add(item.link)
    }
    return out
}

/** 同 link 序列打字不得重刷 display-copy；query 只在 itemLinks 变化时参与现算。 */
internal fun displayCopyRefreshInputsEquivalent(
    a: DisplayCopyRefreshInputs,
    b: DisplayCopyRefreshInputs,
): Boolean =
    a.itemLinks == b.itemLinks &&
        a.completeReady == b.completeReady &&
        a.perItemShowOriginal == b.perItemShowOriginal &&
        a.translations == b.translations

/** 资讯卡速览三字段；per-link 切片，禁止 Screen 订整表。 */
internal data class ArticleInsightCardFields(
    val quickReadSummary: String?,
    val relevanceReason: String?,
    val changeSummary: String?,
)
