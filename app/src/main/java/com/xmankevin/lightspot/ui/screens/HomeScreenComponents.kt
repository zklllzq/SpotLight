package com.xmankevin.lightspot.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.business.feed.FeedCard as BusinessFeedCard
import com.xmankevin.lightspot.ui.business.feed.FeedCardMetaPreview as BusinessFeedCardMetaPreview
import com.xmankevin.lightspot.ui.business.feed.LocalFeedDisplayCopy as FeedLocalFeedDisplayCopy
import com.xmankevin.lightspot.ui.business.feed.FeedDisplayCopySource
import com.xmankevin.lightspot.ui.business.feed.LocalSummaryOnlyFailedLinks as FeedLocalSummaryOnlyFailedLinks
import com.xmankevin.lightspot.ui.business.feed.SwipeActionConfig as BusinessSwipeActionConfig
import com.xmankevin.lightspot.ui.business.feed.SwipeActionCard as BusinessSwipeActionCard
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy as businessRememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * Feed 卡实现已下沉 [com.xmankevin.lightspot.ui.business.feed]。
 * 本文件只保留同包入口，避免 HomeScreen 等调用点改包。
 */
val LocalFeedDisplayCopy = FeedLocalFeedDisplayCopy
val LocalSummaryOnlyFailedLinks = FeedLocalSummaryOnlyFailedLinks

internal typealias FeedCardMetaPreview = BusinessFeedCardMetaPreview
internal typealias SwipeActionConfig = BusinessSwipeActionConfig

@Composable
internal fun FeedCard(
    item: FeedItem,
    modifier: Modifier = Modifier,
    isRead: Boolean = false,
    isFavorited: Boolean = false,
    isHasPodcast: Boolean = false,
    searchKeyword: String? = null,
    translatedTitle: String? = null,
    showOriginalTitleInList: Boolean? = null,
    formattedTitle: String? = null,
    formattedDescSnippet: String? = null,
    lowRelevanceHint: Boolean = false,
    displayTags: List<String>? = null,
    cardMetaPreview: FeedCardMetaPreview? = null,
    quickReadSummary: String? = null,
    relevanceReason: String? = null,
    changeSummary: String? = null,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    isSelected: Boolean = false,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    cardContainerColor: Color? = null,
    inboxTriageBucket: String? = null,
    onClick: () -> Unit,
) = BusinessFeedCard(
    item = item,
    modifier = modifier,
    isRead = isRead,
    isFavorited = isFavorited,
    isHasPodcast = isHasPodcast,
    searchKeyword = searchKeyword,
    translatedTitle = translatedTitle,
    showOriginalTitleInList = showOriginalTitleInList,
    formattedTitle = formattedTitle,
    formattedDescSnippet = formattedDescSnippet,
    lowRelevanceHint = lowRelevanceHint,
    displayTags = displayTags,
    cardMetaPreview = cardMetaPreview,
    quickReadSummary = quickReadSummary,
    relevanceReason = relevanceReason,
    changeSummary = changeSummary,
    relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
    relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
    isSelected = isSelected,
    groupPosition = groupPosition,
    cardContainerColor = cardContainerColor,
    inboxTriageBucket = inboxTriageBucket,
    onClick = onClick,
)

@Composable
internal fun SwipeActionCard(
    item: FeedItem,
    modifier: Modifier = Modifier,
    isFavoritesOnly: Boolean,
    isFavorited: Boolean,
    isRead: Boolean = false,
    isHasPodcast: Boolean = false,
    searchKeyword: String? = null,
    translatedTitle: String? = null,
    showOriginalTitleInList: Boolean? = null,
    formattedTitle: String? = null,
    formattedDescSnippet: String? = null,
    onFavorite: () -> Unit,
    onUnfavorite: () -> Unit,
    onClick: () -> Unit,
    collapseEpoch: () -> Int,
    expandedSwipeKey: () -> String?,
    onSwipeExpand: (link: String?, expanded: Boolean) -> Unit,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    lowRelevanceHint: Boolean = false,
    cardMetaPreview: FeedCardMetaPreview? = null,
    quickReadSummary: String? = null,
    relevanceReason: String? = null,
    changeSummary: String? = null,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    isSelected: Boolean = false,
    swipeActionOverride: SwipeActionConfig? = null,
    leadingSwipeAction: SwipeActionConfig? = null,
    swipeHitId: String? = null,
    inboxTriageBucket: String? = null,
    content: (@Composable () -> Unit)? = null,
) = BusinessSwipeActionCard(
    item = item,
    modifier = modifier,
    isFavoritesOnly = isFavoritesOnly,
    isFavorited = isFavorited,
    isRead = isRead,
    isHasPodcast = isHasPodcast,
    searchKeyword = searchKeyword,
    translatedTitle = translatedTitle,
    showOriginalTitleInList = showOriginalTitleInList,
    formattedTitle = formattedTitle,
    formattedDescSnippet = formattedDescSnippet,
    onFavorite = onFavorite,
    onUnfavorite = onUnfavorite,
    onClick = onClick,
    collapseEpoch = collapseEpoch,
    expandedSwipeKey = expandedSwipeKey,
    onSwipeExpand = onSwipeExpand,
    groupPosition = groupPosition,
    lowRelevanceHint = lowRelevanceHint,
    cardMetaPreview = cardMetaPreview,
    quickReadSummary = quickReadSummary,
    relevanceReason = relevanceReason,
    changeSummary = changeSummary,
    relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
    relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
    isSelected = isSelected,
    swipeActionOverride = swipeActionOverride,
    leadingSwipeAction = leadingSwipeAction,
    swipeHitId = swipeHitId,
    inboxTriageBucket = inboxTriageBucket,
    content = content,
)

@Composable
internal fun rememberFeedSidecarDisplayCopy(
    items: List<FeedItem>,
    translations: Map<String, TranslationCacheEntry> = emptyMap(),
    perItemShowOriginal: Map<String, Boolean> = emptyMap(),
    searchQuery: String = "",
): FeedDisplayCopySource = businessRememberFeedSidecarDisplayCopy(
    items = items,
    translations = translations,
    perItemShowOriginal = perItemShowOriginal,
    searchQuery = searchQuery,
)
