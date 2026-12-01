package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.business.feed.rememberSwipeCollapseEpoch
import com.xmankevin.lightspot.ui.business.feed.FeedDisplayCopySource
import com.xmankevin.lightspot.ui.unified.startPositionWithoutObserving
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.DisplayText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.AiResultsEnterTransition
import com.xmankevin.lightspot.ui.unified.AiResultsExitTransition
import com.xmankevin.lightspot.ui.unified.AiTipEnterTransition
import com.xmankevin.lightspot.ui.unified.AiTipExitTransition
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.LocalHomeFeedSkipInitialListAnimations
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.UnifiedAnimateUnclippedContentHeight
import com.xmankevin.lightspot.ui.unified.fade.clipVerticalAllowHorizontalOverflow
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import com.xmankevin.lightspot.ui.unified.CardListSoftHoldMs
import com.xmankevin.lightspot.ui.screens.home.homeFeedLazyKeysForMotion
import com.xmankevin.lightspot.ui.screens.home.homeAiHeapHeaderLazyIndexWithEvidence
import com.xmankevin.lightspot.ui.screens.home.rememberHomeEvidenceFrame
import com.xmankevin.lightspot.ui.screens.home.homeFeedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.screens.home.homeFeedListFirstPaintReady
import com.xmankevin.lightspot.ui.screens.home.homeFeedShouldFreezeMotionToIdle
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForHeaps
import com.xmankevin.lightspot.ui.unified.HomeFeedColdStartExtraMotionSkipMs
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestionPolicy
import com.xmankevin.lightspot.ui.business.panel.HeapRenameRequest
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.heapScrollAnchorAfterRerun
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowBlockHeightCompact
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowBlockHeightWithFilterGap
import com.xmankevin.lightspot.ui.unified.TopBarInnerBottomPadding
import com.xmankevin.lightspot.ui.unified.TopBarSecondaryRowContentHeight
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.business.SummarySectionState
import com.xmankevin.lightspot.ui.business.UnifiedSummarySection
import com.xmankevin.lightspot.ui.unified.UnifiedTip
import com.xmankevin.lightspot.ui.unified.UnifiedTipTrailing
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import androidx.compose.runtime.Composable
import com.xmankevin.lightspot.ui.screens.home.HomeSearchBackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.util.search.KeywordParser
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.ui.screens.home.HomeForegroundPipelineEffects
import com.xmankevin.lightspot.ui.screens.home.HomeTagPanelOpener
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.buildFeedVisibleRefreshSignature
import com.xmankevin.lightspot.ui.screens.FilterMode
import com.xmankevin.lightspot.util.source.sortBySourceName
import com.xmankevin.lightspot.ui.screens.home.HomeFeedScrollDiagnosticsEffect
import com.xmankevin.lightspot.ui.screens.home.HomeFeedLazySection
import com.xmankevin.lightspot.ui.screens.home.HomeSearchHighlightProvider
import com.xmankevin.lightspot.ui.screens.home.HomeSearchImeInsetPolicy
import com.xmankevin.lightspot.ui.screens.home.HomeSearchListScenePolicy
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.SummaryCollapsePlacementPolicy
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.HomeSearchFilterChrome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    listState: LazyListState,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    onOpenPodcastTab: () -> Unit = {},
    onNavigateToArticle: () -> Unit = {},
    listContentPaddingBottom: androidx.compose.ui.unit.Dp = 4.dp,
    onShowToolbar: (() -> Unit)? = null,
    onBackToTopScrollInProgressChange: ((Boolean) -> Unit)? = null,
    onToolbarScrollDelta: ((Float) -> Unit)? = null,
    showFavoriteToast: Boolean = true,
    showFavoriteSummaryToasts: Boolean = true,
    onOpenAiSearchResult: () -> Unit = {},
    onOpenTopicHeap: (String) -> Unit = {},
    searchCoveredByUpperLayer: Boolean = false,
    splitPaneSelectedArticleLink: String? = null,
    blendTopBarWithNavigationRail: Boolean = false,
    reportShellChrome: Boolean = true,
) {
    DisposableEffect(Unit) {
        onDispose { AppContainer.setUiPerformanceProtected(false) }
    }
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val mergedReadLinks = feedState.readLinks
    val articlePodcastLinks by viewModel.articlePodcastLinksState.collectAsStateWithLifecycle()
    val homeSearch = rememberHomeSearchViewModel()
    val searchState by homeSearch.state.collectAsStateWithLifecycle()
    val summaryState by viewModel.summaryState.collectAsStateWithLifecycle()
    val summaryCloudModelLabels by viewModel.summaryCloudModelLabels.collectAsStateWithLifecycle()
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val articleMeta by articleSession.article.collectAsStateWithLifecycle()
    val toastFields by viewModel.toastState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val expandedSwipeKeyState = remember { mutableStateOf<String?>(null) }
    val expandedSwipeKey: () -> String? = remember(expandedSwipeKeyState) { { expandedSwipeKeyState.value } }
    val onSwipeExpandStable = remember {
        { link: String?, expanded: Boolean ->
            expandedSwipeKeyState.value = if (expanded) link
            else if (expandedSwipeKeyState.value == link) null else expandedSwipeKeyState.value
        }
    }
    val collapseEpoch = rememberSwipeCollapseEpoch(
        articleOpen = articleMeta.selectedArticle != null,
        searchMode = searchState.isSearchMode,
    )
    val searchFocusedState = remember { mutableStateOf(false) }
    var searchFocused by searchFocusedState
    val searchTextFieldValueState = remember { mutableStateOf(TextFieldValue("")) }
    var summaryInstantCollapseNonce by remember { mutableIntStateOf(0) }
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val backToTopLiteActive = newsFeedScroll.liteActive
    val backToTopListMotionSuppress = newsFeedScroll.motionSuppress
    val inboxTriageUi by viewModel.inboxTriageUiState.collectAsStateWithLifecycle()
    val aiListActive = inboxTriageUi.capabilityEnabled && inboxTriageUi.listMode == HomeFeedListMode.AI
    var previousAiListActive by remember { mutableStateOf<Boolean?>(null) }
    var modeSwitchStaggerActive by remember { mutableStateOf(false) }
    var previousVisibleHeaps by remember { mutableStateOf<List<HomeTopicVisibleHeap>>(emptyList()) }
    var seenMemberMoveHeapOrderEpoch by remember { mutableIntStateOf(inboxTriageUi.memberMoveHeapOrderEpoch) }
    var homeColdStartListPinned by remember { mutableStateOf(true) }
    var homeListUserDragged by remember { mutableStateOf(false) }
    LaunchedEffect(aiListActive) {
        val prev = previousAiListActive
        previousAiListActive = aiListActive
        if (prev != null && prev != aiListActive) {
            modeSwitchStaggerActive = true
            delay(CardListSoftHoldMs.toLong())
            modeSwitchStaggerActive = false
        }
    }
    LaunchedEffect(inboxTriageUi.visibleHeaps, aiListActive, inboxTriageUi.running, inboxTriageUi.restoreFinished, homeColdStartListPinned, inboxTriageUi.memberMoveHeapOrderEpoch) {
        val next = inboxTriageUi.visibleHeaps
        val memberMoveReorder = inboxTriageUi.memberMoveHeapOrderEpoch != seenMemberMoveHeapOrderEpoch
        seenMemberMoveHeapOrderEpoch = inboxTriageUi.memberMoveHeapOrderEpoch
        val skipAnchor = memberMoveReorder || !ColdStartWorkPolicy.shouldAnimateHeapScrollAnchor(
            ColdStartFeedGate.isWithinFeedListStableWindow() || ColdStartFeedGate.heapOrderLocked,
            previousVisibleHeaps.map { it.heapId }, next.map { it.heapId },
        )
        if (!aiListActive || inboxTriageUi.running || !inboxTriageUi.restoreFinished ||
            homeColdStartListPinned || skipAnchor
        ) {
            previousVisibleHeaps = next
            return@LaunchedEffect
        }
        val firstVisibleId = listState.layoutInfo.visibleItemsInfo
            .mapNotNull { it.key as? String }
            .firstOrNull { it.startsWith("header_heap_") }
            ?.removePrefix("header_heap_")
        val target = heapScrollAnchorAfterRerun(previousVisibleHeaps, next, firstVisibleId)
        previousVisibleHeaps = next
        if (target.isNullOrBlank() || next.none { it.heapId == target }) return@LaunchedEffect
        if (firstVisibleId == target) return@LaunchedEffect
        val index = homeAiHeapHeaderLazyIndexWithEvidence(
            heaps = next,
            heapId = target,
            nowMillis = System.currentTimeMillis(),
            expandedHeapIds = viewModel.expandedEvidenceHeaps.value,
        )
        newsFeedScroll.withLiteScroll(
            coverPrefetchUrls = topFeedCoverUrlsForHeaps(next, target),
        ) {
            listState.animateScrollToItem(index)
        }
    }
    val homeFeedAiMode = rememberUpdatedState(aiListActive)
    DisposableEffect(Unit) {
        com.xmankevin.lightspot.cli.CliHost.homeFeedAiMode = {
            homeFeedAiMode.value
        }
        onDispose { com.xmankevin.lightspot.cli.CliHost.homeFeedAiMode = null }
    }
    var homeFeedListAppearAnimationsReady by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) homeListUserDragged = true
        }
    }
    val topicTagPanelUsesTopics by viewModel.topicTagPanelUsesTopics.collectAsStateWithLifecycle()
    val tagToTopic by viewModel.topicClassificationTagToTopic.collectAsStateWithLifecycle()
    val customTopics by viewModel.topicClassificationCustomTopics.collectAsStateWithLifecycle()
    val aiUserProfile by viewModel.aiUserProfile.collectAsStateWithLifecycle()
    val globalPanelController = LocalPanelCoordinator.current
    var renamingHeap by remember { mutableStateOf<HeapRenameRequest?>(null) }
    var renameNonce by remember { mutableIntStateOf(0) }
    val renameNonceLive = remember { intArrayOf(0) }
    SideEffect { renameNonceLive[0] = renameNonce }
    HomeHeapRenameDialog(viewModel, renamingHeap) { closedNonce ->
        if (renameNonceLive[0] == closedNonce) {
            renameNonce = 0
            renamingHeap = null
        }
    }
    var relevanceAnchorTagToTopic by remember { mutableStateOf(tagToTopic) }
    var relevanceAnchorCustomTopics by remember { mutableStateOf(customTopics) }
    LaunchedEffect(tagToTopic, customTopics, aiUserProfile, inboxTriageUi.userRules, inboxTriageUi.visibleHeaps) {
        globalPanelController.syncOpenHeapIndex(inboxTriageUi.visibleHeaps, inboxTriageUi.userRules)
        val (t, c) = AiUserProfileConsumer.relevanceAnchorsForUi(tagToTopic, customTopics)
        relevanceAnchorTagToTopic = t
        relevanceAnchorCustomTopics = c
    }
    val aiInsightReschedulePending by viewModel.aiInsightReschedulePending.collectAsStateWithLifecycle()
    val homeBatchRunPending by viewModel.homeBatchRunPending.collectAsStateWithLifecycle()
    val readLaterEntries by viewModel.readLaterEntries.collectAsStateWithLifecycle()
    LaunchedEffect(topicTagPanelUsesTopics) {
        if (topicTagPanelUsesTopics) {
            runCatching { TopicTagSelectionRepository.resolveTagSelectionFollowInputsForOpen(scope) }
        }
    }
    val tagPanel = remember(scope, globalPanelController) { HomeTagPanelOpener(scope, globalPanelController) }
    // AI 分类未完成/已关闭：不按主题分组，面板只列收藏聚合标签（与原菜单同序）。
    fun plainTagsForPanel(): List<String>? =
        if (topicTagPanelUsesTopics) null
        else sortBySourceName(feedState.aggregatedFavoriteTags) { it }
    fun openTagPanelForSearch() = tagPanel.openMultiSelect(
        tagToTopic, customTopics, plainTags = plainTagsForPanel(), onCancel = {},
    ) { combined ->
        if (combined.isBlank()) return@openMultiSelect
        val keywords = KeywordParser.parseToKeywords(combined)
        val newText = KeywordParser.appendKeywordsDedupe(searchTextFieldValueState.value.text, keywords)
        searchTextFieldValueState.value = TextFieldValue(newText, TextRange(newText.length))
        homeSearch.search(newText)
    }
    fun openTagPanelForPick(onTagPicked: (String) -> Unit, onPanelClosed: () -> Unit = {}) =
        tagPanel.openMultiSelect(
            tagToTopic, customTopics, plainTags = plainTagsForPanel(), onCancel = onPanelClosed,
        ) { combined ->
            if (combined.isNotBlank()) onTagPicked(combined)
            onPanelClosed()
        }
    HomeForegroundPipelineEffects(
        viewModel = viewModel,
        feedState = feedState,
        inboxTriageUi = inboxTriageUi,
        aiInsightReschedulePending = aiInsightReschedulePending,
        homeBatchRunPending = homeBatchRunPending,
    )
    LaunchedEffect(searchState.searchQuery) {
        if (!searchFocused) {
            val q = searchState.searchQuery
            searchTextFieldValueState.value = TextFieldValue(q, TextRange(q.length))
        }
    }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var searchBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    var wasRefreshing by remember { mutableStateOf(false) }
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LaunchedEffect(feedState.isRefreshing, feedState.refreshJustCancelled, feedState.refreshCompletedWithoutItemChanges) {
        if (wasRefreshing && !feedState.isRefreshing) {
            when {
                feedState.refreshJustCancelled -> viewModel.clearRefreshJustCancelled()
                feedState.refreshCompletedWithoutItemChanges -> viewModel.clearRefreshCompletedWithoutItemChanges()
                else -> Unit
            }
        }
        wasRefreshing = feedState.isRefreshing
    }
    LaunchedEffect(Unit) {
        viewModel.autoRefreshOnLaunch()
    }
    LaunchedEffect(Unit) {
        AppContainer.appResumedFlow.collect { viewModel.autoRefreshOnResume() }
    }
    val atListTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    LaunchedEffect(atListTop) {
        if (atListTop) onShowToolbar?.invoke()
    }
    val onSummaryCollapsed: () -> Unit = {}
    val showSearchResults = searchState.isSearchMode &&
        (searchState.searchResults.isNotEmpty() || searchState.aiSearchResults.isNotEmpty())
    LaunchedEffect(searchState.isSearchMode, searchState.searchQuery, searchState.aiSemanticSearchEnabled) {
        if (searchState.isSearchMode && searchState.searchQuery.trim().isNotBlank() && searchState.aiSemanticSearchEnabled) {
            delay(400)
            withContext(Dispatchers.IO) {
                try {
                    AppContainer.llmTaskRouter.ensureEmbeddingLoaded()
                } catch (_: Exception) { }
            }
        }
    }
    val pinHomeListToSummary = homeColdStartListPinned &&
        !homeListUserDragged &&
        !searchState.isSearchMode
    var wasSearchMode by remember { mutableStateOf(searchState.isSearchMode) }
    val enteringSearch = searchState.isSearchMode && !wasSearchMode
    if (pinHomeListToSummary) {
        listState.requestScrollToItem(0)
    } else if (
        enteringSearch &&
        listState.startPositionWithoutObserving().let { (index, offset) ->
            HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter(index, offset)
        }
    ) {
        listState.requestScrollToItem(0)
    }
    SideEffect {
        wasSearchMode = searchState.isSearchMode
    }
    LaunchedEffect(
        inboxTriageUi.restoreFinished,
        feedState.items.isNotEmpty(),
        aiListActive,
    ) {
        if (!inboxTriageUi.restoreFinished) return@LaunchedEffect
        if (feedState.items.isEmpty()) return@LaunchedEffect
        homeColdStartListPinned = false
    }
    val exitSearch = remember(viewModel, keyboardController, focusManager) {
        {
            keyboardController?.hide()
            focusManager.clearFocus()
            homeSearch.clearSearch()
        }
    }
    if (searchState.isSearchMode) {
        HomeSearchBackHandler(
            isSearchMode = true,
            coveredByUpperLayer = searchCoveredByUpperLayer,
            onExitSearch = exitSearch,
        )
    }
    var wasAiSearchLoading by remember { mutableStateOf(false) }
    LaunchedEffect(searchState.aiSearchLoading, searchState.aiSearchResults) {
        if (searchState.aiSearchLoading) {
            wasAiSearchLoading = true
        } else if (wasAiSearchLoading) {
            wasAiSearchLoading = false
            if (searchState.aiSearchResults.isEmpty() && searchState.isSearchMode && searchState.searchQuery.trim().isNotBlank()) {
                showDisplayToast(context, "无 AI 搜索结果", Toast.LENGTH_SHORT)
            }
        }
    }
    HomeToastEffects(
        viewModel = viewModel,
        toastFields = toastFields,
        showFavoriteToast = showFavoriteToast,
        showFavoriteSummaryToasts = showFavoriteSummaryToasts,
    )
    val searchSectionInputs = remember(
        searchState.isSearchMode,
        searchState.searchResults,
        searchState.aiSearchResults,
        searchState.aiSearchFallback,
        feedState.items,
        feedState.selectedFilterModes,
        feedState.filterMode,
        feedState.readLinks,
        feedState.favoriteLinks,
        feedState.selectedSources,
        feedState.selectedDateLabels,
        feedState.selectedDateLabel
    ) {
        HomeSectionInputs.from(searchState, feedState)
    }
    var sectionsGeneration by remember { mutableIntStateOf(0) }
    val coldStartSectionsSeed = viewModel.coldStartFeedSectionsSeed
    var feedSectionsAndLabels by remember(coldStartSectionsSeed) {
        mutableStateOf(
            coldStartSectionsSeed ?: (emptyList<Pair<String, List<FeedItem>>>() to emptyList()),
        )
    }
    val inputSectionsGeneration = remember(searchSectionInputs) {
        sectionsGeneration += 1
        sectionsGeneration
    }
    LaunchedEffect(inputSectionsGeneration, searchState.isSearchMode) {
        if (!searchState.isSearchMode) {
            if (searchSectionInputs.feedItems.isEmpty()) return@LaunchedEffect
            if (!shouldUpdateHomeSectionsCache(searchSectionInputs)) return@LaunchedEffect
            val seed = coldStartSectionsSeed
            if (seed != null && canReuseColdStartSectionsSeed(
                    inputs = searchSectionInputs,
                    seedItemCount = seed.first.sumOf { it.second.size },
                    seedItemsSignature = buildFeedVisibleRefreshSignature(
                        seed.first.flatMap { it.second },
                    ),
                )
            ) {
                return@LaunchedEffect
            }
            val gen = inputSectionsGeneration
            val result = withContext(Dispatchers.Default) { computeSections(searchSectionInputs) }
            if (gen == sectionsGeneration && result != feedSectionsAndLabels) {
                feedSectionsAndLabels = result
            }
        }
    }
    val activeHomeFeedFilter = hasActiveHomeFeedFilter(searchSectionInputs)
    val effectiveSectionsAndDateLabels = when {
        searchState.isSearchMode -> remember(searchSectionInputs) { computeSections(searchSectionInputs) }
        activeHomeFeedFilter -> remember(searchSectionInputs) { computeSections(searchSectionInputs) }
        else -> feedSectionsAndLabels
    }
    val effectiveSections = effectiveSectionsAndDateLabels.first
    val dateLabels = effectiveSectionsAndDateLabels.second
    val allSources = remember(feedState.items) { sortBySourceName(feedState.items.map { it.source }.distinct()) { it } }
    val filterKey = remember(
        feedState.selectedDateLabel,
        feedState.selectedDateLabels,
        feedState.selectedSources,
        feedState.selectedFilterModes,
        feedState.filterMode
    ) {
        "${feedState.selectedDateLabels.sorted().joinToString()}_" +
            "${feedState.selectedDateLabel}_" +
            "${feedState.selectedSources.sorted().joinToString()}_" +
            "${feedState.selectedFilterModes.sortedBy { it.name }.joinToString { it.name }}_" +
            feedState.filterMode
    }
    val expandedEvidenceHeaps by viewModel.expandedEvidenceHeaps.collectAsStateWithLifecycle()
    val homeVisibleHeaps = remember(inboxTriageUi.visibleHeaps, inboxTriageUi.restoreFinished) {
        inboxTriageUi.visibleHeaps.takeUnless { heaps ->
            !inboxTriageUi.restoreFinished &&
                (heaps.isEmpty() || heaps.all { it.isUncategorized })
        }.orEmpty()
    }
    val homeFeedFirstPaintReady = homeFeedListFirstPaintReady(
        searchState.isSearchMode, aiListActive, inboxTriageUi.restoreFinished,
        homeVisibleHeaps.isNotEmpty(), feedState.items.isNotEmpty(),
        !feedState.isLoading && feedState.items.isEmpty())
    LaunchedEffect(homeFeedFirstPaintReady) {
        if (!homeFeedFirstPaintReady) {
            homeFeedListAppearAnimationsReady = false
            return@LaunchedEffect
        }
        homeFeedListAppearAnimationsReady = false
        delay(ColdStartWorkPolicy.homeFeedPlacementFreezeMs(
            ColdStartFeedGate.remainingFeedListStableMs(),
            (ListItemPlacementDurationMs + HomeFeedColdStartExtraMotionSkipMs).toLong(),
        ))
        homeFeedListAppearAnimationsReady = true
    }
    val showHeapEmptyForMotion = aiListActive && homeVisibleHeaps.isEmpty() && inboxTriageUi.restoreFinished
    val showAiSlotForMotion = searchState.isSearchMode &&
        searchState.searchQuery.trim().isNotBlank() &&
        searchState.aiSemanticSearchEnabled
    val showSearchEmptyForMotion = searchState.isSearchMode &&
        searchState.searchResults.isEmpty() &&
        searchState.aiSearchResults.isEmpty()
    val evidenceFrame = rememberHomeEvidenceFrame(homeVisibleHeaps, expandedEvidenceHeaps)
    val evidenceNowMillis = evidenceFrame.nowMillis
    val feedLazyKeysForMotion = remember(
        searchState.isSearchMode,
        aiListActive,
        effectiveSections,
        homeVisibleHeaps,
        showHeapEmptyForMotion,
        showAiSlotForMotion,
        showSearchEmptyForMotion,
        evidenceNowMillis,
        expandedEvidenceHeaps,
    ) {
        homeFeedLazyKeysForMotion(
            searchMode = searchState.isSearchMode,
            aiListActive = aiListActive,
            showHeapEmpty = showHeapEmptyForMotion,
            ordinarySections = effectiveSections,
            heaps = homeVisibleHeaps,
            showSearchAiSlot = showAiSlotForMotion,
            showSearchEmpty = showSearchEmptyForMotion,
            evidenceNowMillis = evidenceNowMillis,
            expandedEvidenceHeapIds = expandedEvidenceHeaps,
        )
    }
    val feedCoverPrefetchEntries = remember(searchState.isSearchMode, aiListActive, effectiveSections, homeVisibleHeaps) {
        val searchMode = searchState.isSearchMode
        val aiActive = aiListActive
        val sections = effectiveSections
        val heaps = homeVisibleHeaps
        { homeFeedCoverPrefetchEntries(searchMode, aiActive, sections, heaps) }
    }
    var currentSummaryPage by remember { mutableIntStateOf(0) }
    var previousSummaryPage by remember { mutableStateOf<Int?>(null) }
    var recentlySwitchedSummaryPage by remember { mutableStateOf(false) }
    var summaryHeightMoving by remember { mutableStateOf(false) }
    LaunchedEffect(currentSummaryPage) {
        val prev = previousSummaryPage
        previousSummaryPage = currentSummaryPage
        if (prev != null && prev != currentSummaryPage) {
            recentlySwitchedSummaryPage = true
            delay(500)
            recentlySwitchedSummaryPage = false
        }
    }
    val feedFilterMotionPolicy = rememberCardListSoftMotionPolicy(
        lazyKeys = feedLazyKeysForMotion,
        staggerTransform = modeSwitchStaggerActive,
        followContentHeight = SummaryCollapsePlacementPolicy.shouldFollowSummaryHeightPlacement(
            recentlySwitchedSummaryPage || summaryHeightMoving,
        ),
        freezeToIdle = homeFeedShouldFreezeMotionToIdle(
            homeFeedListAppearAnimationsReady, searchState.isSearchMode,
        ),
        listState = listState,
    )

    val backgroundColor = com.xmankevin.lightspot.ui.theme.contentAreaBackground()
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val statusBarSafe = maxOf(statusBarTopPadding, 24.dp)
    val topBarFilterRowVisible = HomeSearchListScenePolicy.shouldShowHomeSearchSecondRow(
        searchFocused = searchFocused,
        isSearchMode = searchState.isSearchMode,
        hasHistory = searchState.searchHistory.isNotEmpty(),
        queryShown = searchTextFieldValueState.value.text.isNotBlank(),
    )
    val FilterOrHistoryBlockHeightDp = TopBarSecondaryRowContentHeight + TopBarInnerBottomPadding
    val estimatedTopBarHeight = statusBarSafe +
        if (topBarFilterRowVisible) {
            TopBarHomeSearchRowBlockHeightWithFilterGap + FilterOrHistoryBlockHeightDp
        } else {
            TopBarHomeSearchRowBlockHeightCompact
        }
    var shellTopBarHeight by remember { mutableStateOf(0.dp) }
    val resolvedTopBarHeight = HomeSearchListScenePolicy.resolvedFeedTopBarHeight(
        measured = shellTopBarHeight,
        estimated = estimatedTopBarHeight,
    )
    val topBarPaddingDpEffective = resolvedTopBarHeight + 16.dp
    val topBarCoverPx = with(density) { resolvedTopBarHeight.roundToPx() }
    LaunchedEffect(listState, searchState.isSearchMode, topBarCoverPx) {
        if (searchState.isSearchMode) return@LaunchedEffect
        var wasCovered = false
        snapshotFlow { isSummaryFullyCoveredByTopBar(listState.layoutInfo, topBarCoverPx) }
            .collect { covered ->
                if (covered && !wasCovered) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
                wasCovered = covered
            }
    }
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    val (pullRefreshModifier, pullRefresh) = rememberHomeScreenPullRefresh(
        viewModel, feedState, inboxTriageUi, searchState.isSearchMode, listState,
    )

    UnifiedTopBarPageShell(
        blendWithNavigationRail = blendTopBarWithNavigationRail,
        reportShellChrome = reportShellChrome,
        backplateAlpha = topBarBackplateAlphaValue,
        onTopBarHeightMeasured = { shellTopBarHeight = it },
        content = { _ ->
        // 统一背景层：列表内容与顶部栏处于同一模糊层，保证与其它页面一致
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
        ) {
        feedState.error?.let { err ->
                DisplayText(
                    err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp)
                )
            }
            // 稳定化回调 lambda：使用 remember 避免 state 变化导致 lambda 重建，
            // 从而防止 UnifiedSummarySection 因参数引用变化而无谓重组。
            val onGenerateDaily = remember(viewModel) {
                    { topic: String?, dateYmd: String ->
                        if (viewModel.summaryState.value.summaryLoading) viewModel.cancelSummaryGeneration()
                        else viewModel.generateSummary(customTopic = topic, forDateYmd = dateYmd)
                    }
                }
                val onGenerateWeekly = remember(viewModel) {
                    { topic: String? ->
                        if (viewModel.summaryState.value.weeklySummaryLoading) viewModel.cancelWeeklySummaryGeneration()
                        else viewModel.generateWeeklySummary(topic)
                    }
                }
                val onGenerateFavorite = remember(viewModel) {
                    { topic: String? ->
                        if (viewModel.summaryState.value.favoriteSummaryLoading) viewModel.cancelFavoriteSummaryGeneration()
                        else viewModel.generateFavoriteSummary(topic)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        )
                ) {
                    HomePullRefreshContainer(modifier = pullRefreshModifier, state = pullRefresh) {
                        // 连续空结果时保持展示空项，避免 searchResultsSettled 在输入时置 false 导致 item 被移除再添加、整块刷新并丢失打字机状态（state/effect 需在 @Composable 内，故放 LazyColumn 外）
                        val hasDefaultResultsForEmpty = searchState.searchResults.isNotEmpty()
                        val hasAiResultsForEmpty = searchState.aiSearchResults.isNotEmpty()
                        var wasShowingSearchEmpty by remember(searchState.isSearchMode) { mutableStateOf(false) }
                        val showSearchEmpty = searchState.isSearchMode && !hasDefaultResultsForEmpty && !hasAiResultsForEmpty &&
                            (searchState.searchResultsSettled || wasShowingSearchEmpty)
                        LaunchedEffect(searchState.isSearchMode, hasDefaultResultsForEmpty, hasAiResultsForEmpty) {
                            if (!searchState.isSearchMode || hasDefaultResultsForEmpty || hasAiResultsForEmpty) wasShowingSearchEmpty = false
                        }
                        LaunchedEffect(showSearchEmpty) { if (showSearchEmpty) wasShowingSearchEmpty = true }
                        ProvideNewsFeedListScroll(
                            listState = listState,
                            session = newsFeedScroll,
                            coverPrefetchEntries = feedCoverPrefetchEntries,
                        ) {
                            val displayCopyState = viewModel.displayCopyState.collectAsStateWithLifecycle()
                            val displayCopy = remember(displayCopyState) { FeedDisplayCopySource(displayCopyState) }
                            CompositionLocalProvider(
                                LocalFeedDisplayCopy provides displayCopy,
                                LocalHomeFeedSkipInitialListAnimations provides
                                    (!homeFeedListAppearAnimationsReady && !searchState.isSearchMode),
                            ) {
                            HomeFeedScrollDiagnosticsEffect(
                                listState = listState,
                                displayCopy = displayCopy,
                                active = articleMeta.selectedArticle == null &&
                                    !articleMeta.isArticleClosing &&
                                    !LocalListUnderOverlayActive.current,
                            )
                            HomeSearchHighlightProvider(homeSearch.highlightQuery) { searchHighlightQuery ->
                            HomeFeedLazySection(
                                listState = listState,
                                modifier = Modifier.fillMaxSize(),
                                clip = false,
                                contentPadding = PaddingValues(start = 0.dp, top = topBarPaddingDpEffective, end = 0.dp, bottom = listContentPaddingBottom + pageBottomEdgeClearance()),
                                userScrollEnabled = !showSearchEmpty,
                                followImeBottomInset = HomeSearchImeInsetPolicy.shouldFollowImeBottomInset(searchFocused),
                                onScrollInProgress = viewModel::noteHomeFeedListBusy,
                                evidenceLineChains = evidenceFrame.lineChains,
                            ) {
                            fun feedMotionForKey(lazyKey: String) =
                                feedFilterMotionPolicy.motionForKey(lazyKey)
                            fun LazyItemScope.homeFeedItemModifier(
                                motion: ListItemMotionSpecs,
                                base: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            ): Modifier = cardListSoftAnimateItemModifier(
                                motion = motion,
                                motionSuppress = backToTopListMotionSuppress,
                                base = base,
                            )
                            if (!searchState.isSearchMode && !homeFeedFirstPaintReady) {
                                return@HomeFeedLazySection
                            }
                            if (!searchState.isSearchMode) {
                            item(key = "summary_section", contentType = "summary_section") {
                                // 摘要切页：高度由 SummaryContentArea 驱动，placement/fade 置空。进出搜索走 SpringReflow 进出场，禁止再把 fade 写死 null。
                                val summaryMotion = feedMotionForKey("summary_section")
                                val summaryModifier = Modifier
                                    .fillMaxWidth()
                                    .clipVerticalAllowHorizontalOverflow()
                                    .animateItem(
                                        placementSpec = if (recentlySwitchedSummaryPage) {
                                            null
                                        } else {
                                            summaryMotion.placementSpec
                                        },
                                        fadeInSpec = if (recentlySwitchedSummaryPage) {
                                            null
                                        } else {
                                            summaryMotion.fadeInSpec
                                        },
                                        fadeOutSpec = if (recentlySwitchedSummaryPage) {
                                            null
                                        } else {
                                            summaryMotion.fadeOutSpec
                                        },
                                    )
                                val summarySectionState = remember(
                                    summaryState,
                                    summaryCloudModelLabels,
                                ) {
                                    SummarySectionState(
                                        summary = summaryState.dailySummary,
                                        lastDailySummaryTopic = summaryState.lastDailySummaryTopic,
                                        summaryLoading = summaryState.summaryLoading,
                                        summaryWaiting = summaryState.summaryWaiting,
                                        summaryLastFailed = summaryState.summaryLastFailed,
                                        summaryForDate = summaryState.summaryForDate,
                                        summaryGeneratedAt = summaryState.summaryGeneratedAt,
                                        weeklySummary = summaryState.weeklySummary,
                                        lastWeeklySummaryTopic = summaryState.lastWeeklySummaryTopic,
                                        weeklySummaryLoading = summaryState.weeklySummaryLoading,
                                        weeklySummaryWaiting = summaryState.weeklySummaryWaiting,
                                        weeklySummaryLastFailed = summaryState.weeklySummaryLastFailed,
                                        weeklySummaryGeneratedAt = summaryState.weeklySummaryGeneratedAt,
                                        weeklySummaryDateLabel = summaryState.weeklySummaryDateLabel,
                                        favoriteSummary = summaryState.favoriteSummary,
                                        favoriteSummaryLoading = summaryState.favoriteSummaryLoading,
                                        favoriteSummaryWaiting = summaryState.favoriteSummaryWaiting,
                                        favoriteSummaryLastFailed = summaryState.favoriteSummaryLastFailed,
                                        favoriteSummaryGeneratedAt = summaryState.favoriteSummaryGeneratedAt,
                                        summaryUsedOnDevice = summaryState.summaryUsedOnDevice,
                                        weeklySummaryUsedOnDevice = summaryState.weeklySummaryUsedOnDevice,
                                        favoriteSummaryUsedOnDevice = summaryState.favoriteSummaryUsedOnDevice,
                                        multiSummaryCloudModelDisplayName = summaryCloudModelLabels.multiSummary,
                                        favoriteSummaryCloudModelDisplayName = summaryCloudModelLabels.favoriteSummary,
                                    )
                                }
                                val summarySection: @Composable () -> Unit = {
                                    UnifiedSummarySection(
                                        modifier = Modifier.fillMaxWidth(),
                                        summarySectionState = summarySectionState,
                                        instantSummaryCollapseNonce = summaryInstantCollapseNonce,
                                        searchFocused = searchFocused,
                                        isSearchMode = searchState.isSearchMode,
                                        onGenerateDaily = onGenerateDaily,
                                        onCancelDaily = viewModel::cancelSummaryGeneration,
                                        onGenerateWeekly = onGenerateWeekly,
                                        onCancelWeekly = viewModel::cancelWeeklySummaryGeneration,
                                        onGenerateFavorite = onGenerateFavorite,
                                        onCancelFavorite = viewModel::cancelFavoriteSummaryGeneration,
                                        onOpenTagPanel = { _, onTagPicked, onPanelClosed ->
                                            openTagPanelForPick(onTagPicked, onPanelClosed)
                                        },
                                        onSummaryCollapsed = onSummaryCollapsed,
                                        onSummaryPageChange = { currentSummaryPage = it },
                                        onSummaryHeightMotion = { summaryHeightMoving = it },
                                    )
                                }
                                UnifiedAnimateUnclippedContentHeight(
                                    modifier = summaryModifier,
                                    animationSpec = tween(durationMillis = 0),
                                ) {
                                    summarySection()
                                }
                            }
                            }
                            // 已有 AI 搜索结果时不再展示「可重新使用」提示条；用户更新输入框搜索词后通过 AI 结果组标签右侧「刷新」按钮带入最新搜索词并执行
                        val hasDefaultResults = searchState.searchResults.isNotEmpty()
                        val hasAiResults = searchState.aiSearchResults.isNotEmpty()
                        val showAiSlot = showAiSlotForMotion
                        // AI 搜索单 slot：提示与结果块用位移动画切换（提示淡出/结果自上略位移淡入；结果淡出/提示自下略位移淡入）
                        if (showAiSlot) {
                            item(key = "search_ai_slot", contentType = "search_ai_slot") {
                                val aiSlotMotion = feedMotionForKey("search_ai_slot")
                                Column(modifier = homeFeedItemModifier(aiSlotMotion, Modifier.fillMaxWidth())) {
                                    AnimatedVisibility(
                                        visible = !hasAiResults,
                                        enter = AiTipEnterTransition,
                                        exit = AiTipExitTransition,
                                        label = "search_ai_tip"
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                            UnifiedTip(
                                                text = searchState.aiSearchFailureMessage
                                                    ?: if (searchState.aiSearchLoading) {
                                                        "AI 语义搜索中⋯"
                                                    } else {
                                                        "使用 AI 搜索进行语义搜索"
                                                    },
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                icon = Icons.SemanticSearch,
                                                trailing = when {
                                                    searchState.aiSearchLoading -> UnifiedTipTrailing.Loading
                                                    else -> UnifiedTipTrailing.IconAction(
                                                        icon = Icons.Outlined.Search,
                                                        contentDescription = "搜索",
                                                        cliId = "home.search.semantic",
                                                        onClick = {
                                                            focusManager.clearFocus()
                                                            keyboardController?.hide()
                                                            homeSearch.runSemanticSearch()
                                                        },
                                                    )
                                                },
                                            )
                                            Spacer(Modifier.height(16.dp))
                                        }
                                    }
                                    val aiSection = effectiveSections.firstOrNull { (l, _) ->
                                        com.xmankevin.lightspot.data.llm.aisearch.isAiSearchSectionLabel(l)
                                    }
                                    AnimatedVisibility(
                                        visible = hasAiResults && aiSection != null,
                                        enter = AiResultsEnterTransition,
                                        exit = AiResultsExitTransition,
                                        label = "search_ai_results_block"
                                    ) {
                                        if (aiSection != null) {
                                            val (label, items) = aiSection
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                            // 组标签与上方间隔 16dp 总量（UnifiedSectionLabelItem 自带 top 8.dp，此处仅补 8.dp，避免两段间隔）
                                            Spacer(Modifier.height(8.dp))
                                            val aiRefreshing = searchState.aiSearchLoading && searchState.aiSearchResults.isNotEmpty()
                                            UnifiedSectionLabelItem(
                                                text = label,
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                                trailingText = if (aiRefreshing) "搜索中⋯" else "刷新",
                                                trailingIcon = if (aiRefreshing) null else Icons.Default.Refresh,
                                                onTrailingClick = if (aiRefreshing) null else { { homeSearch.refreshSemanticSearch() } },
                                                showTrailingLoading = aiRefreshing
                                            )
                                            val displayItems = items.take(3)
                                            displayItems.forEachIndexed { index, feedItem ->
                                                // 不在此处加 Spacer：HomeFeedListItem 内部已有 index>0 时 12.dp，避免重复导致 24.dp
                                                val itemModifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                                val onFavoriteStable = remember(feedItem.link) { { viewModel.addFavorite(feedItem.link) } }
                                                val onUnfavoriteStable = remember(feedItem.link) { { viewModel.removeFavorite(feedItem.link) } }
                                                val feedCardCopy = LocalFeedDisplayCopy.current.rememberForLink(feedItem.link)
                                                HomeFeedListItem(
                                                    feedItem = feedItem,
                                                    index = index,
                                                    isFavorited = feedItem.link in feedState.favoriteLinks,
                                                    isRead = feedItem.link in mergedReadLinks,
                                                    isHasPodcast = feedItem.link in articlePodcastLinks,
                                                    modifier = itemModifier,
                                                    isSearchMode = searchState.isSearchMode,
                                                    searchQuery = searchHighlightQuery,
                                                    isFavoritesOnly = feedState.filterMode == FilterMode.FAVORITES,
                                                    translatedTitle = articleMeta.itemTranslations[feedItem.link]?.translatedTitle?.takeIf { it.isNotBlank() },
                                                    showOriginalTitleInList = articleMeta.itemTitleShowOriginal[feedItem.link],
                                                    formattedTitle = feedCardCopy.formattedTitle,
                                                    formattedDescSnippet = feedCardCopy.formattedDescSnippet,
                                                    collapseEpoch = collapseEpoch,
                                                    expandedSwipeKey = expandedSwipeKey,
                                                    onFavorite = onFavoriteStable,
                                                    onUnfavorite = onUnfavoriteStable,
                                                    onOpenArticle = onOpenArticle,
                                                    isDark = isDark,
                                                    onSwipeExpandStable = onSwipeExpandStable,
                                                    observeArticleInsight = viewModel::observeArticleInsightCardFields,
                                                    lowRelevanceHint = searchState.aiSearchLowRelevance,
                                                    relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                                    relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                                    isSelected = splitPaneSelectedArticleLink != null &&
                                                        feedItem.link == splitPaneSelectedArticleLink,
                                                )
                                            }
                                            // 与资讯卡片之间仅保留 12dp 间距（不额外加 Spacer，由卡片 vertical padding 提供）
                                            if (items.size > 3) {
                                                UnifiedCard(
                                                    onClick = onOpenAiSearchResult,
                                                    anchorKey = AI_SEARCH_MORE_ANCHOR,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp)
                                                        .cliHit("home.search.more_results"),
                                                    groupPosition = UnifiedCardGroupPosition.Single
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        DisplayText(
                                                            text = "查看更多搜索结果",
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        UnifiedIcon(
                                                            image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            size = UnifiedIconSize.Dp20,
                                                        )
                                                    }
                                                }
                                            }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                            homeScreenSearchEmptyHeapsAndFeed(
                                showSearchEmpty = showSearchEmpty,
                                searchState = searchState,
                                aiListActive = aiListActive,
                                homeVisibleHeaps = homeVisibleHeaps,
                                inboxTriageUi = inboxTriageUi,
                                globalPanelController = globalPanelController,
                                scope = scope,
                                newsFeedScroll = newsFeedScroll,
                                listState = listState,
                                viewModel = viewModel,
                                homeSearch = homeSearch,
                                feedState = feedState,
                                mergedReadLinks = mergedReadLinks,
                                articlePodcastLinks = articlePodcastLinks,
                                articleMeta = articleMeta,
                                expandedSwipeKey = expandedSwipeKey,
                                collapseEpoch = collapseEpoch,
                                onOpenArticle = onOpenArticle,
                                isDark = isDark,
                                onSwipeExpandStable = onSwipeExpandStable,
                                relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                onOpenTopicHeap = onOpenTopicHeap,
                                effectiveSections = effectiveSections,
                                onOpenAiSearchResult = onOpenAiSearchResult,
                                splitPaneSelectedArticleLink = splitPaneSelectedArticleLink,
                                feedFilterMotionPolicy = feedFilterMotionPolicy,
                                backToTopListMotionSuppress = backToTopListMotionSuppress,
                                searchHighlightQuery = searchHighlightQuery,
                                expandedEvidenceHeaps = expandedEvidenceHeaps,
                                evidenceBrowseContext = context,
                                evidenceNowMillis = evidenceNowMillis,
                                onRenameHeap = { heapId, title ->
                                    val suggestionHeaps = inboxTriageUi.unfilteredHeaps.ifEmpty { homeVisibleHeaps }
                                    val nonce = renameNonce + 1
                                    renameNonce = nonce
                                    renamingHeap = HeapRenameRequest(
                                        heapId = heapId,
                                        currentTitle = title,
                                        nonce = nonce,
                                        loadSuggestions = {
                                            HeapRenameSuggestionPolicy.forVisibleGroup(suggestionHeaps, heapId)
                                        },
                                    )
                                },
                            )
                            }
                            }
                        }
                            }
                    }
                }
            }
        }
        },
        topBar = {
        HomeSearchFilterChrome(
                modifier = Modifier,
                blendWithNavigationRail = blendTopBarWithNavigationRail,
                searchContent = {
                    HomeScreenSearchRow(
                        searchFocusedState = searchFocusedState,
                        searchTextFieldValueState = searchTextFieldValueState,
                        searchFocusRequester = searchFocusRequester,
                        openTagPanelForSearch = { openTagPanelForSearch() },
                        exitSearch = exitSearch,
                        homeSearch = homeSearch,
                        searchState = searchState,
                        focusManager = focusManager,
                        keyboardController = keyboardController,
                    )
            },
            filterContent = {
                HomeScreenFilterOrHistory(
                    searchFocused = searchFocused,
                    searchState = searchState,
                    feedState = feedState,
                    inboxCapabilityEnabled = inboxTriageUi.capabilityEnabled,
                    aiListActive = aiListActive,
                    allSources = allSources,
                    dateLabels = dateLabels,
                    homeSearch = homeSearch,
                    viewModel = viewModel,
                    onApplyHistory = { kw ->
                        searchTextFieldValueState.value = TextFieldValue(kw, TextRange(kw.length))
                    },
                    queryShown = searchTextFieldValueState.value.text.isNotBlank(),
                    focusManager = focusManager,
                    keyboardController = keyboardController,
                )
            },
            filterVisible = topBarFilterRowVisible,
        )
        },
        behindChrome = {
            HomePullCapsuleBehindChrome(
                state = pullRefresh,
                searchMode = searchState.isSearchMode,
                listTop = topBarPaddingDpEffective,
                refreshing = feedState.isRefreshing,
                onStop = { viewModel.cancelRefresh() },
                onCancelTriage = { viewModel.cancelPullRefreshTriage() },
            )
        },
        overlay = { _ ->
            HomeScreenBackToTopOverlay(
                listState, effectiveSections, homeVisibleHeaps, aiListActive,
                searchState.isSearchMode, mergedReadLinks, newsFeedScroll,
                onShowToolbar, onBackToTopScrollInProgressChange,
            )
        },
    )
}

