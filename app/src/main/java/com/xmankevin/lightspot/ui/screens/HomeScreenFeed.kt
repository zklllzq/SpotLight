package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.AnimatedContent
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.cli.cliHitIf
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.AiResultsEnterTransition
import com.xmankevin.lightspot.ui.unified.AiResultsExitTransition
import com.xmankevin.lightspot.ui.unified.AiTipEnterTransition
import com.xmankevin.lightspot.ui.unified.AiTipExitTransition
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.UnifiedAnimateUnclippedContentHeight
import com.xmankevin.lightspot.ui.unified.fade.clipVerticalAllowHorizontalOverflow
import com.xmankevin.lightspot.ui.unified.UnifiedAnimatedVisibility
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowBlockHeightCompact
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowBlockHeightWithFilterGap
import com.xmankevin.lightspot.ui.unified.TopBarInnerBottomPadding
import com.xmankevin.lightspot.ui.unified.TopBarSecondaryRowContentHeight
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.shouldShowBackToTopForLazyList
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.components.UnifiedPanel
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.unified.rememberFocusAddButtonMorphLayout
import com.xmankevin.lightspot.ui.unified.UnifiedSearchField
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.business.SummarySectionState
import com.xmankevin.lightspot.ui.business.UnifiedSummarySection
import com.xmankevin.lightspot.ui.unified.UnifiedTip
import com.xmankevin.lightspot.ui.unified.UnifiedTipAppearance
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import com.xmankevin.lightspot.ui.unified.UnifiedContentSizeAnimationSpec
import com.xmankevin.lightspot.ui.unified.UnifiedTipTrailing
import com.xmankevin.lightspot.ui.unified.FilterDropdownColumnSpec
import com.xmankevin.lightspot.ui.unified.UnifiedFilterDropdownBar
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedHorizontalChipScrollRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.xmankevin.lightspot.ui.unified.LayeredBackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.util.search.KeywordParser
import coil3.compose.AsyncImage
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.buildFeedVisibleRefreshSignature
import com.xmankevin.lightspot.ui.screens.FilterMode
import com.xmankevin.lightspot.util.source.SourceLogos
import com.xmankevin.lightspot.util.time.formatPubDateDisplay
import com.xmankevin.lightspot.util.time.getDateLabelFromEpoch
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import com.xmankevin.lightspot.util.source.sortBySourceName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun isTranslationOrLanguageToast(msg: String): Boolean =
    msg == "正在翻译，请稍后" || msg == "已完成翻译" ||
        msg == "当前内容语言与系统语言一致" || msg == "翻译失败" ||
        msg == "请先在设置中部署翻译模型" ||
        msg.startsWith("翻译模型已部署但加载失败")

internal fun computeSections(
    searchState: SearchState,
    feedState: FeedState
): Pair<List<Pair<String, List<FeedItem>>>, List<String>> = computeHomeFeedSections(
    HomeSectionInputs.from(searchState, feedState)
)

internal fun computeSections(
    inputs: HomeSectionInputs,
): Pair<List<Pair<String, List<FeedItem>>>, List<String>> = computeHomeFeedSections(inputs)

internal data class HomeSectionInputs(
    val isSearchMode: Boolean,
    val searchResults: List<FeedItem>,
    val aiSearchResults: List<FeedItem>,
    val searchQuery: String,
    val aiSearchFallback: Boolean,
    val aiSearchResultMode: com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode?,
    val feedItems: List<FeedItem>,
    val selectedFilterModes: Set<FilterMode>,
    val filterMode: FilterMode,
    val readLinks: Set<String>,
    val favoriteLinks: Set<String>,
    val selectedSources: Set<String>,
    val selectedDateLabels: Set<String>,
    val selectedDateLabel: String?,
) {
    companion object {
        fun from(searchState: SearchState, feedState: FeedState): HomeSectionInputs =
            HomeSectionInputs(
                isSearchMode = searchState.isSearchMode,
                searchResults = searchState.searchResults,
                aiSearchResults = searchState.aiSearchResults,
                searchQuery = searchState.searchQuery.trim(),
                aiSearchFallback = searchState.aiSearchFallback,
                aiSearchResultMode = searchState.aiSearchResultMode,
                feedItems = feedState.items,
                selectedFilterModes = feedState.selectedFilterModes,
                filterMode = feedState.filterMode,
                readLinks = feedState.readLinks,
                favoriteLinks = feedState.favoriteLinks,
                selectedSources = feedState.selectedSources,
                selectedDateLabels = feedState.selectedDateLabels,
                selectedDateLabel = feedState.selectedDateLabel,
            )
    }
}

internal fun computeHomeFeedSections(
    inputs: HomeSectionInputs
): Pair<List<Pair<String, List<FeedItem>>>, List<String>> {
    val isSearch = inputs.isSearchMode
    val searchRes = inputs.searchResults
    val aiRes = inputs.aiSearchResults
    val searchQuery = inputs.searchQuery
    val aiFallback = inputs.aiSearchFallback
    val allItems = inputs.feedItems
    val modes = inputs.selectedFilterModes
    val mode = inputs.filterMode
    val rLinks = inputs.readLinks
    val fLinks = inputs.favoriteLinks
    val selSources = inputs.selectedSources
    val selDates = inputs.selectedDateLabels
    val selDate = inputs.selectedDateLabel

    fun List<FeedItem>.deduplicatePreferTitleHit(): List<FeedItem> {
        val byLink = groupBy { it.link }
        if (byLink.size == size) return this
        val chosen = byLink.mapValues { (_, group) ->
            if (searchQuery.isBlank()) group.first()
            else group.firstOrNull { it.title.contains(searchQuery, ignoreCase = true) } ?: group.first()
        }
        val seen = mutableSetOf<String>()
        return mapNotNull { item ->
            if (item.link in seen) null
            else {
                seen.add(item.link)
                chosen[item.link]
            }
        }
    }

    val items = if (isSearch) searchRes else allItems
    val pubDateEpochByLink = buildPubDateEpochMap(items)
    val effectiveModes = normalizedHomeFilterModes(modes, mode)
    val filteredByFilterMode = when {
        effectiveModes.isEmpty() -> items
        else -> items.filter { item ->
            (FilterMode.UNREAD in effectiveModes && item.link !in rLinks) ||
                (FilterMode.READ in effectiveModes && item.link in rLinks) ||
                (FilterMode.FAVORITES in effectiveModes && item.link in fLinks)
        }
    }
    val filteredBySource = if (selSources.isEmpty()) filteredByFilterMode
        else filteredByFilterMode.filter { it.source in selSources }
    val sortedByTime = filteredBySource.sortedByDescending { pubDateEpochByLink[it.link] ?: 0L }
    val sectionsByDate = groupFeedByDateWithEpoch(sortedByTime, pubDateEpochByLink)
    val dateLabels = sectionsByDate.map { it.first }
    val dateFilter = selDates.ifEmpty { selDate?.let { setOf(it) } ?: emptySet() }
    val (sections, filteredItems) = if (dateFilter.isNotEmpty()) {
        val secs = sectionsByDate.filter { it.first in dateFilter }
        val combined = secs.flatMap { it.second }
        if (secs.isNotEmpty()) secs to combined else sectionsByDate to filteredBySource
    } else {
        sectionsByDate to filteredBySource
    }
    val effective = if (isSearch) buildList {
        if (aiRes.isNotEmpty()) {
            val aiLabel = (inputs.aiSearchResultMode
                ?: if (aiFallback) com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode.KEYWORD
                else com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode.ON_DEVICE_SEMANTIC)
                .toSectionLabel()
            add(aiLabel to aiRes.deduplicatePreferTitleHit())
        }
        if (searchRes.isNotEmpty()) add("默认搜索结果" to searchRes.deduplicatePreferTitleHit())
    } else sections
    return effective to dateLabels
}

internal fun canReuseColdStartSectionsSeed(
    inputs: HomeSectionInputs,
    seedItemCount: Int,
    seedItemsSignature: String,
): Boolean {
    if (inputs.isSearchMode) return false
    if (inputs.feedItems.isEmpty()) return false
    if (inputs.feedItems.size != seedItemCount) return false
    // 同条数但标题/摘要/排序变了必须重算；禁止只比 size 导致列表不刷新
    if (buildFeedVisibleRefreshSignature(inputs.feedItems) != seedItemsSignature) return false
    if (inputs.selectedSources.isNotEmpty()) return false
    if (inputs.selectedDateLabels.isNotEmpty() || inputs.selectedDateLabel != null) return false
    return normalizedHomeFilterModes(inputs.selectedFilterModes, inputs.filterMode).isEmpty()
}

internal fun hasActiveHomeFeedFilter(inputs: HomeSectionInputs): Boolean {
    if (inputs.selectedSources.isNotEmpty()) return true
    if (inputs.selectedDateLabels.isNotEmpty() || inputs.selectedDateLabel != null) return true
    return normalizedHomeFilterModes(inputs.selectedFilterModes, inputs.filterMode).isNotEmpty()
}

internal fun feedItemPassesHomeListFilters(item: FeedItem, inputs: HomeSectionInputs): Boolean {
    val effectiveModes = normalizedHomeFilterModes(inputs.selectedFilterModes, inputs.filterMode)
    if (effectiveModes.isNotEmpty()) {
        val passMode =
            (FilterMode.UNREAD in effectiveModes && item.link !in inputs.readLinks) ||
                (FilterMode.READ in effectiveModes && item.link in inputs.readLinks) ||
                (FilterMode.FAVORITES in effectiveModes && item.link in inputs.favoriteLinks)
        if (!passMode) return false
    }
    if (inputs.selectedSources.isNotEmpty() && item.source !in inputs.selectedSources) return false
    val dateFilter = inputs.selectedDateLabels.ifEmpty {
        inputs.selectedDateLabel?.let { setOf(it) } ?: emptySet()
    }
    if (dateFilter.isNotEmpty()) {
        val epoch = parsePubDateForLabel(item.pubDate)
        val label = getDateLabelFromEpoch(epoch)
        if (label !in dateFilter) return false
    }
    return true
}

internal fun shouldUpdateHomeSectionsCache(inputs: HomeSectionInputs): Boolean =
    !inputs.isSearchMode && !hasActiveHomeFeedFilter(inputs)

internal fun normalizedHomeFilterModes(
    selectedFilterModes: Set<FilterMode>,
    fallbackFilterMode: FilterMode,
): Set<FilterMode> {
    val explicitModes = selectedFilterModes - FilterMode.ALL
    if (explicitModes.isNotEmpty()) return explicitModes
    if (FilterMode.ALL in selectedFilterModes) return emptySet()
    return if (fallbackFilterMode == FilterMode.ALL) emptySet() else setOf(fallbackFilterMode)
}

internal fun buildPubDateEpochMap(items: List<FeedItem>): Map<String, Long> {
    if (items.isEmpty()) return emptyMap()
    return buildMap(capacity = items.size) {
        items.forEach { item ->
            put(item.link, parsePubDateForLabel(item.pubDate))
        }
    }
}

private fun groupFeedByDateWithEpoch(
    items: List<FeedItem>,
    pubDateEpochByLink: Map<String, Long>
): List<Pair<String, List<FeedItem>>> {
    if (items.isEmpty()) return emptyList()
    val grouped = linkedMapOf<String, MutableList<FeedItem>>()
    items.forEach { item ->
        val epoch = pubDateEpochByLink[item.link] ?: 0L
        val label = getDateLabelFromEpoch(epoch)
        grouped.getOrPut(label) { mutableListOf() }.add(item)
    }
    return grouped.map { (label, feeds) -> label to feeds }
}

/** 摘要区被顶部统一组件完全遮盖，或已滚出视口上方时返回 true。 */
internal fun isSummaryFullyCoveredByTopBar(
    layoutInfo: LazyListLayoutInfo,
    topBarCoverPx: Int,
): Boolean {
    val summary = layoutInfo.visibleItemsInfo.find { it.key == "summary_section" }
    if (summary != null) {
        val topInViewport = summary.offset - layoutInfo.viewportStartOffset
        val bottomInViewport = topInViewport + summary.size
        return bottomInViewport <= topBarCoverPx
    }
    val first = layoutInfo.visibleItemsInfo.firstOrNull() ?: return false
    if (first.key == "summary_section") return false
    return layoutInfo.viewportStartOffset > 0
}

@OptIn(ExperimentalMaterial3Api::class)

@Composable
internal fun HomeFeedFilterDropdownBar(
    selectedDateLabels: Set<String>,
    selectedSources: Set<String>,
    selectedFilterModes: Set<FilterMode>,
    allSources: List<String>,
    dateLabels: List<String>,
    onDateToggle: (String?) -> Unit,
    onSourceToggle: (String?) -> Unit,
    onFilterModeToggle: (FilterMode) -> Unit,
    showAiMode: Boolean,
    aiMode: Boolean,
    onAiModeClick: () -> Unit,
) {
    val dateButtonText = when (selectedDateLabels.size) {
        0 -> "全部日期"
        1 -> selectedDateLabels.single()
        else -> "${selectedDateLabels.size} 个日期"
    }
    val sourceButtonText = when (selectedSources.size) {
        0 -> "全部来源"
        1 -> selectedSources.single()
        else -> "${selectedSources.size} 个来源"
    }
    val statusButtonText = when (selectedFilterModes.size) {
        0 -> "全部状态"
        1 -> HomeFilterModeItems.find { it.first == selectedFilterModes.single() }?.second?.second ?: "全部状态"
        else -> "${selectedFilterModes.size} 个状态"
    }
    val statusButtonIcon = when (selectedFilterModes.size) {
        0, 1 -> HomeFilterModeItems.find { it.first == (selectedFilterModes.singleOrNull() ?: FilterMode.ALL) }?.second?.first
            ?: HomeFilterModeItems[0].second.first
        else -> Icons.AutoMirrored.Filled.FormatListBulleted
    }
    UnifiedFilterDropdownBar(
        columns = listOf(
            FilterDropdownColumnSpec(
                icon = Icons.Default.CalendarMonth,
                buttonText = dateButtonText,
                cliId = "home.filter.date",
            ) { dismiss ->
                UnifiedMenuItem(
                    text = { DisplayText("全部日期", kind = DisplayTextKind.Description) },
                    selected = selectedDateLabels.isEmpty(),
                    useMultiSelectIcon = false,
                    cliId = "home.filter.date.option.all",
                    onClick = { onDateToggle(null); dismiss() },
                )
                dateLabels.forEach { label ->
                    UnifiedMenuItem(
                        text = { DisplayText(label, kind = DisplayTextKind.Description) },
                        selected = selectedDateLabels.contains(label),
                        useMultiSelectIcon = true,
                        cliId = "home.filter.date.option.$label",
                        onClick = { onDateToggle(label) },
                    )
                }
            },
            FilterDropdownColumnSpec(
                icon = Icons.Default.FilterList,
                buttonText = sourceButtonText,
                cliId = "home.filter.source",
            ) { dismiss ->
                UnifiedMenuItem(
                    text = { DisplayText("全部来源", kind = DisplayTextKind.Description) },
                    selected = selectedSources.isEmpty(),
                    useMultiSelectIcon = false,
                    cliId = "home.filter.source.option.all",
                    onClick = { onSourceToggle(null); dismiss() },
                )
                allSources.forEach { source ->
                    UnifiedMenuItem(
                        text = { DisplayText(source, kind = DisplayTextKind.Description) },
                        selected = selectedSources.contains(source),
                        useMultiSelectIcon = true,
                        cliId = "home.filter.source.option.$source",
                        onClick = { onSourceToggle(source) },
                    )
                }
            },
            FilterDropdownColumnSpec(
                icon = statusButtonIcon,
                buttonText = statusButtonText,
                buttonIcon = statusButtonIcon,
                cliId = "home.filter.mode",
            ) { dismiss ->
                HomeFilterModeItems.forEach { (mode, pair) ->
                    val label = pair.second
                    val selected = mode == FilterMode.ALL && selectedFilterModes.isEmpty() || mode in selectedFilterModes
                    UnifiedMenuItem(
                        text = { DisplayText(label, kind = DisplayTextKind.Description) },
                        selected = selected,
                        useMultiSelectIcon = mode != FilterMode.ALL,
                        cliId = "home.filter.mode.option.$mode",
                        onClick = {
                            onFilterModeToggle(mode)
                            if (mode == FilterMode.ALL) dismiss()
                        },
                    )
                }
            },
        ),
        leading = if (showAiMode) {
            {
                UnifiedCircleButton(
                    onClick = onAiModeClick,
                    icon = if (aiMode) {
                        Icons.AutoMirrored.Filled.FormatListBulleted
                    } else {
                        Icons.InboxTriage
                    },
                    contentDescription = if (aiMode) "普通列表" else "AI 分流",
                    cliId = "home.feed.mode",
                )
            }
        } else {
            null
        },
    )
}

/**
 * 单条资讯卡片的 AI 速览三字段（per-link 订阅）：
 * 他 link 写入速览时本卡不重组（mem-035 per-task flow 同范式）。
 * Flow 由本页 [HomeViewModel.observeArticleInsightCardFields] 提供，Screen 禁止直读 DataStore。
 */
@Composable
internal fun rememberArticleInsightCardFields(
    link: String,
    observe: (String) -> Flow<ArticleInsightCardFields?>,
): ArticleInsightCardFields? {
    val fields by remember(link) {
        observe(link)
    }.collectAsStateWithLifecycle(initialValue = null)
    return fields
}

@Composable
internal fun HomeFeedListItem(
    feedItem: FeedItem,
    index: Int,
    isFavorited: Boolean,
    isRead: Boolean,
    isHasPodcast: Boolean = false,
    modifier: Modifier,
    isSearchMode: Boolean,
    searchQuery: String,
    isFavoritesOnly: Boolean,
    translatedTitle: String?,
    showOriginalTitleInList: Boolean?,
    formattedTitle: String? = null,
    formattedDescSnippet: String? = null,
    collapseEpoch: () -> Int,
    expandedSwipeKey: () -> String?,
    onFavorite: () -> Unit,
    onUnfavorite: () -> Unit,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    isDark: Boolean,
    onSwipeExpandStable: (String?, Boolean) -> Unit,
    observeArticleInsight: (String) -> Flow<ArticleInsightCardFields?>,
    lowRelevanceHint: Boolean = false,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    isSelected: Boolean = false,
    extraCliId: String? = null,
    inboxTriageBucket: String? = null,
    leadingSwipeAction: com.xmankevin.lightspot.ui.business.feed.SwipeActionConfig? = null,
) {
    if (index > 0) Spacer(Modifier.height(12.dp))
    val insightFields = rememberArticleInsightCardFields(feedItem.link, observeArticleInsight)
    val latestOpenArticle by androidx.compose.runtime.rememberUpdatedState(onOpenArticle)
    val onClickStable = remember(feedItem.link, isDark) { { latestOpenArticle(feedItem, isDark) } }
    SwipeActionCard(
        modifier = modifier
            .fillMaxWidth()
            .cliHit("article.card.${feedItem.link}")
            .cliHitIf(extraCliId),
        item = feedItem,
        isFavoritesOnly = isFavoritesOnly,
        isFavorited = isFavorited,
        isRead = isRead,
        isHasPodcast = isHasPodcast,
        searchKeyword = if (isSearchMode) searchQuery else null,
        translatedTitle = translatedTitle,
        showOriginalTitleInList = showOriginalTitleInList,
        formattedTitle = formattedTitle,
        formattedDescSnippet = formattedDescSnippet,
        onFavorite = onFavorite,
        onUnfavorite = onUnfavorite,
        collapseEpoch = collapseEpoch,
        expandedSwipeKey = expandedSwipeKey,
        onSwipeExpand = onSwipeExpandStable,
        onClick = onClickStable,
        lowRelevanceHint = lowRelevanceHint,
        quickReadSummary = insightFields?.quickReadSummary,
        relevanceReason = insightFields?.relevanceReason,
        changeSummary = insightFields?.changeSummary,
        relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
        relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
        isSelected = isSelected,
        inboxTriageBucket = inboxTriageBucket,
        leadingSwipeAction = leadingSwipeAction,
    )
}
