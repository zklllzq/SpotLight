package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.home.BackToTopNearTopLiteWarmup
import com.xmankevin.lightspot.ui.screens.home.HomeSearchListScenePolicy
import com.xmankevin.lightspot.ui.screens.home.NewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForHeaps
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetch
import com.xmankevin.lightspot.ui.screens.home.topFeedLiteWarmupItems
import com.xmankevin.lightspot.ui.screens.home.topHeapLiteWarmupItems
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedHorizontalChipScrollRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.shouldShowBackToTopForLazyList
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor

@Composable
internal fun HomeScreenFilterOrHistory(
    searchFocused: Boolean,
    searchState: SearchState,
    feedState: FeedState,
    inboxCapabilityEnabled: Boolean,
    aiListActive: Boolean,
    allSources: List<String>,
    dateLabels: List<String>,
    homeSearch: HomeSearchViewModel,
    viewModel: HomeViewModel,
    onApplyHistory: (String) -> Unit,
    queryShown: Boolean,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
) {
    val filterHistoryTransitionMs = 280
    val filterHistoryEasing = FastOutSlowInEasing
    val fadeTransition = fadeIn(animationSpec = tween(filterHistoryTransitionMs, easing = filterHistoryEasing)) togetherWith fadeOut(animationSpec = tween(filterHistoryTransitionMs, easing = filterHistoryEasing))
    AnimatedContent(
        targetState = HomeSearchListScenePolicy.shouldShowSearchHistoryChrome(
            searchFocused = searchFocused,
            isSearchMode = searchState.isSearchMode,
            queryShown = queryShown,
        ),
        transitionSpec = { fadeTransition },
        label = "filterHistoryMorph"
    ) { showHistory ->
        if (showHistory) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .graphicsLayer { clip = false },
            ) {
                val hasHistory = searchState.searchHistory.isNotEmpty()
                AnimatedContent(
                    targetState = hasHistory,
                    transitionSpec = { fadeTransition },
                    label = "searchHistoryListMorph"
                ) { visible ->
                    if (visible) {
                        val historyRowState = rememberLazyListState()
                        val historyList = searchState.searchHistory
                        LaunchedEffect(historyList.size) {
                            if (historyList.isNotEmpty()) {
                                historyRowState.animateScrollToItem(0)
                            }
                        }
                        UnifiedHorizontalChipScrollRow(
                            listState = historyRowState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                        ) {
                            items(items = historyList, key = { it }) { kw ->
                                UnifiedInteractiveChromeElevateHost {
                                    UnifiedTag(
                                        text = kw,
                                        size = com.xmankevin.lightspot.ui.unified.UnifiedTagSize.Large,
                                        trailingIcon = Icons.Default.Delete,
                                        trailingIconTint = unifiedDestructiveActionColor(),
                                        trailingIconSize = 14.dp,
                                        cliId = "home.search.history.apply.$kw",
                                        trailingCliId = "home.search.history.remove.$kw",
                                        onTrailingClick = { homeSearch.removeSearchHistory(kw) },
                                        onClick = {
                                            onApplyHistory(kw)
                                            homeSearch.applySearchHistoryKeyword(kw)
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        },
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            HomeFeedFilterDropdownBar(
                selectedDateLabels = feedState.selectedDateLabels.ifEmpty { feedState.selectedDateLabel?.let { setOf(it) } ?: emptySet() },
                selectedSources = feedState.selectedSources,
                selectedFilterModes = feedState.selectedFilterModes.ifEmpty { setOf(feedState.filterMode) },
                allSources = allSources,
                dateLabels = dateLabels,
                onDateToggle = { viewModel.toggleDateLabels(it) },
                onSourceToggle = { viewModel.toggleSources(it) },
                onFilterModeToggle = { viewModel.toggleFilterModes(it) },
                showAiMode = inboxCapabilityEnabled,
                aiMode = aiListActive,
                onAiModeClick = {
                    viewModel.setHomeFeedListMode(
                        if (aiListActive) HomeFeedListMode.ORDINARY else HomeFeedListMode.AI,
                    )
                },
            )
        }
    }
}

@Composable
internal fun BoxScope.HomeScreenBackToTopOverlay(
    listState: LazyListState,
    effectiveSections: List<Pair<String, List<FeedItem>>>,
    homeVisibleHeaps: List<HomeTopicVisibleHeap>,
    aiListActive: Boolean,
    searchMode: Boolean,
    mergedReadLinks: Set<String>,
    newsFeedScroll: NewsFeedBackToTopSession,
    onShowToolbar: (() -> Unit)?,
    onBackToTopScrollInProgressChange: ((Boolean) -> Unit)?,
) {
    val backToTopVisible by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                viewportHeightPx = layoutInfo.viewportSize.height,
                layoutInfo = layoutInfo,
            )
        }
    }
    val warmupItems = remember(aiListActive, searchMode, effectiveSections, homeVisibleHeaps, mergedReadLinks) {
        if (aiListActive && !searchMode) {
            topHeapLiteWarmupItems(homeVisibleHeaps, mergedReadLinks)
        } else {
            topFeedLiteWarmupItems(effectiveSections, mergedReadLinks)
        }
    }
    if (backToTopVisible && !listState.isScrollInProgress) {
        BackToTopNearTopLiteWarmup(items = warmupItems)
    }
    UnifiedBackToTop(
        listState = listState,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp),
        cliId = "list.top.home",
        onShowToolbar = onShowToolbar,
        postScrollMotionSuppressMs = 0L,
        itemSizeLedgerKey = aiListActive to searchMode,
        onBackToTopScrollInProgressChange = { inProgress ->
            newsFeedScroll.onBackToTopProgress(
                inProgress,
                if (!inProgress) {
                    emptyList()
                } else if (aiListActive && !searchMode) {
                    topFeedCoverUrlsForHeaps(homeVisibleHeaps)
                } else {
                    topFeedCoverUrlsForPrefetch(effectiveSections)
                },
            )
            onBackToTopScrollInProgressChange?.invoke(inProgress)
        },
    )
}

internal val HomeFilterModeItems = listOf(
    FilterMode.ALL to Pair(Icons.AutoMirrored.Filled.FormatListBulleted, "全部状态"),
    FilterMode.UNREAD to Pair(Icons.Outlined.NewReleases, "未读"),
    FilterMode.READ to Pair(Icons.Default.History, "已读"),
    FilterMode.FAVORITES to Pair(Icons.Default.Star, "收藏"),
)
