package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.business.anomalyEvidenceLazyItems
import com.xmankevin.lightspot.data.insight.anomaly.showsAnomalyEvidenceChain
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.business.feed.rememberSwipeCollapseEpoch
import com.xmankevin.lightspot.ui.business.feed.FeedDisplayCopySource
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestionPolicy
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.visibleEvidenceLazyKeys
import com.xmankevin.lightspot.ui.screens.home.homeEvidenceLineChains
import com.xmankevin.lightspot.ui.screens.home.homeFeedCardLazyKey
import com.xmankevin.lightspot.ui.unified.EvidenceChainLineHost
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.ContentAreaHorizontalPadding
import com.xmankevin.lightspot.ui.unified.LayeredBackHandler
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
/**
 * 专题资讯子页：资讯 TAB L2。列表走 [HomeFeedListItem]（DCS / sidecar / 速览与首页资讯列表同一套）。
 */
@Composable
fun TopicHeapArticlesScreen(
    viewModel: HomeViewModel,
    heapId: String,
    onBack: () -> Unit,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    coveredByUpperLayer: Boolean = false,
    splitPaneSelectedArticleLink: String? = null,
) {
    val inboxTriageUi by viewModel.inboxTriageUiState.collectAsStateWithLifecycle()
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val articleMeta by articleSession.article.collectAsStateWithLifecycle()
    val displayCopyState = viewModel.displayCopyState.collectAsStateWithLifecycle()
    val displayCopy = remember(displayCopyState) { FeedDisplayCopySource(displayCopyState) }
    val articlePodcastLinks by viewModel.articlePodcastLinksState.collectAsStateWithLifecycle()
    val tagToTopic by viewModel.topicClassificationTagToTopic.collectAsStateWithLifecycle()
    val customTopics by viewModel.topicClassificationCustomTopics.collectAsStateWithLifecycle()
    val aiUserProfile by viewModel.aiUserProfile.collectAsStateWithLifecycle()
    var relevanceAnchorTagToTopic by remember { mutableStateOf(tagToTopic) }
    var relevanceAnchorCustomTopics by remember { mutableStateOf(customTopics) }
    LaunchedEffect(tagToTopic, customTopics, aiUserProfile) {
        val (t, c) = AiUserProfileConsumer.relevanceAnchorsForUi(tagToTopic, customTopics)
        relevanceAnchorTagToTopic = t
        relevanceAnchorCustomTopics = c
    }
    val heap = inboxTriageUi.visibleHeaps.firstOrNull { it.heapId == heapId }
        ?: inboxTriageUi.unfilteredHeaps.firstOrNull { it.heapId == heapId }
    val articles = heap?.articles.orEmpty()
    val items = articles.map { it.item }
    var hadArticles by remember(heapId) { mutableStateOf(false) }
    LaunchedEffect(articles.size) {
        if (articles.isNotEmpty()) hadArticles = true
        else if (hadArticles) onBack()
    }
    val panel = com.xmankevin.lightspot.ui.components.LocalPanelCoordinator.current
    val moveHeaps by androidx.compose.runtime.rememberUpdatedState(
        inboxTriageUi.unfilteredHeaps.ifEmpty { inboxTriageUi.visibleHeaps },
    )
    val moveRules by androidx.compose.runtime.rememberUpdatedState(inboxTriageUi.userRules)
    val listState = rememberLazyListState()
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val expandedEvidenceHeaps by viewModel.expandedEvidenceHeaps.collectAsStateWithLifecycle()
    val evidenceNowMillis = remember(heap?.heapId, heap?.anomalyEvidence, heap?.anomalyTimeline) {
        System.currentTimeMillis()
    }
    val feedLazyKeys = remember(
        articles,
        heap?.heapId,
        heap?.isAnomaly,
        heap?.anomalyEvidence,
        heap?.anomalyTimeline,
        evidenceNowMillis,
        expandedEvidenceHeaps,
    ) {
        val articleKeys = when {
            heap?.isAnomaly == true -> emptyList()
            articles.isEmpty() -> listOf("empty")
            else -> articles.map { homeFeedCardLazyKey(it.item.link, searchMode = false) }
        }
        val current = heap
        val evidenceKey = if (current != null && current.showsAnomalyEvidenceChain()) {
            current.visibleEvidenceLazyKeys(
                nowMillis = evidenceNowMillis,
                expanded = current.heapId in expandedEvidenceHeaps,
            )
        } else {
            emptyList()
        }
        evidenceKey + articleKeys
    }
    val coverPrefetchEntries = remember(articles) {
        { feedCoverPrefetchEntries(articles.map { it.item }) { homeFeedCardLazyKey(it.link, searchMode = false) } }
    }
    val feedMotionPolicy = rememberCardListSoftMotionPolicy(
        lazyKeys = feedLazyKeys,
        firstAppearanceIsEnter = true,
        listState = listState,
    )
    val isDark = isSystemInDarkTheme()
    val evidenceBrowseContext = LocalContext.current
    val evidenceOpenScope = rememberCoroutineScope()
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
    )
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler(enabled = !coveredByUpperLayer, onBack = onBack)
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlphaValue,
        modifier = Modifier.fillMaxSize(),
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = heap?.title?.takeIf { it.isNotBlank() } ?: "专题",
                onBack = onBack,
                backCliHitId = "home.news_l2.back",
                applyStatusBarInsets = true,
            )
        },
        overlay = { _ ->
            UnifiedBackToTop(
                listState = listState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.topic_heap",
                itemSizeLedgerKey = heapId,
                onShowToolbar = {},
                onBackToTopScrollInProgressChange = { inProgress ->
                    newsFeedScroll.onBackToTopProgress(
                        inProgress,
                        if (inProgress) topFeedCoverUrlsForPrefetchItems(items) else emptyList(),
                    )
                },
            )
        },
        content = { topBarHeight ->
            ProvideNewsFeedListScroll(
                listState = listState,
                session = newsFeedScroll,
                coverPrefetchEntries = coverPrefetchEntries,
                surface = "topic_heap",
            ) {
                CompositionLocalProvider(LocalFeedDisplayCopy provides displayCopy) {
                    com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(listState) { link ->
                        articles.indexOfFirst { it.item.link == link }.takeIf { it >= 0 }
                    }
                    val evidenceLineChains = remember(
                        heap?.heapId,
                        heap?.anomalyEvidence,
                        heap?.anomalyTimeline,
                        evidenceNowMillis,
                        expandedEvidenceHeaps,
                    ) {
                        val current = heap ?: return@remember emptyList()
                        homeEvidenceLineChains(
                            heaps = listOf(current),
                            nowMillis = evidenceNowMillis,
                            expandedHeapIds = expandedEvidenceHeaps,
                        )
                    }
                    EvidenceChainLineHost(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(contentAreaBackground()),
                        listState = listState,
                        chains = evidenceLineChains,
                    ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 0.dp,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            end = 0.dp,
                            bottom = 16.dp + pageBottomEdgeClearance(),
                        ),
                    ) {
                        val anomalyHeap = heap?.takeIf { it.showsAnomalyEvidenceChain() }
                        if (anomalyHeap != null) {
                            anomalyEvidenceLazyItems(
                                heapId = anomalyHeap.heapId,
                                evidence = anomalyHeap.anomalyEvidence,
                                timeline = anomalyHeap.anomalyTimeline,
                                groupTitle = anomalyHeap.title,
                                expanded = anomalyHeap.heapId in expandedEvidenceHeaps,
                                onToggle = { viewModel.toggleAnomalyEvidenceFold(anomalyHeap.heapId) },
                                onOpen = { link ->
                                    evidenceOpenScope.launch {
                                        val item = viewModel.cachedEvidenceItem(link) ?: return@launch
                                        onOpenArticle(item, isDark)
                                    }
                                },
                                onBrowse = { url -> openEvidenceInBrowser(evidenceBrowseContext, url) },
                                articles = anomalyHeap.articles,
                                readLinks = feedState.readLinks,
                                favoriteLinks = feedState.favoriteLinks,
                                podcastLinks = articlePodcastLinks,
                                memberCliId = anomalyHeap.anomalySignature?.let { "home.anomaly.evidence.$it" },
                                itemMotion = { feedMotionPolicy.motionForKey(it) },
                                nowMillis = evidenceNowMillis,
                                motionSuppress = newsFeedScroll.motionSuppress,
                            )
                        }
                        if (heap?.isAnomaly != true && articles.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Box(
                                modifier = cardListSoftAnimateItemModifier(
                                    motion = feedMotionPolicy.motionForKey("empty"),
                                    motionSuppress = newsFeedScroll.motionSuppress,
                                    base = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = ContentAreaHorizontalPadding)
                                        .padding(vertical = 48.dp),
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                    UnifiedEmptyState(
                                        text = "该专题暂无资讯",
                                        icon = Icons.Default.FilterList,
                                    )
                                }
                            }
                        } else if (heap?.isAnomaly != true) {
                            itemsIndexed(
                                articles,
                                key = { _, article ->
                                    homeFeedCardLazyKey(
                                        link = article.item.link,
                                        searchMode = false,
                                    )
                                },
                                contentType = { _, _ -> "feed_card" },
                            ) { index, article ->
                                val feedItem = article.item
                                val onFavoriteStable = remember(feedItem.link) {
                                    { viewModel.addFavorite(feedItem.link) }
                                }
                                val onUnfavoriteStable = remember(feedItem.link) {
                                    { viewModel.removeFavorite(feedItem.link) }
                                }
                                val feedCardCopy = LocalFeedDisplayCopy.current.rememberForLink(feedItem.link)
                                HomeFeedListItem(
                                    feedItem = feedItem,
                                    index = index,
                                    isFavorited = feedItem.link in feedState.favoriteLinks,
                                    isRead = feedItem.link in feedState.readLinks,
                                    isHasPodcast = feedItem.link in articlePodcastLinks,
                                    modifier = cardListSoftAnimateItemModifier(
                                        motion = feedMotionPolicy.motionForKey(
                                            homeFeedCardLazyKey(feedItem.link, searchMode = false),
                                        ),
                                        motionSuppress = newsFeedScroll.motionSuppress,
                                        base = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = ContentAreaHorizontalPadding),
                                    ),
                                    isSearchMode = false,
                                    searchQuery = "",
                                    isFavoritesOnly = feedState.filterMode == FilterMode.FAVORITES,
                                    translatedTitle = articleMeta.itemTranslations[feedItem.link]
                                        ?.translatedTitle?.takeIf { it.isNotBlank() },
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
                                    relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                    relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                    isSelected = splitPaneSelectedArticleLink != null &&
                                        feedItem.link == splitPaneSelectedArticleLink,
                                    extraCliId = heap?.anomalySignature?.let { "home.anomaly.evidence.$it" },
                                    inboxTriageBucket = article.bucket,
                                    leadingSwipeAction = if (heap?.isAnomaly == true) {
                                        null
                                    } else {
                                        rememberMoveOutSwipeAction(
                                            feedItem.link,
                                            heapId,
                                            article.bucket,
                                        ) { link, from, bucket ->
                                            val suggestionHeaps = moveHeaps
                                            val suggestionTitle = feedItem.title
                                            panel.showHeapMoveTargets(
                                                heaps = suggestionHeaps,
                                                rules = moveRules,
                                                fromHeapId = from,
                                                onMoveHere = { targetId ->
                                                    viewModel.moveArticleToHeap(link, from, targetId, bucket)
                                                },
                                                onRenameToNewGroup = { title ->
                                                    viewModel.moveArticleToNewNamedHeap(link, from, bucket, title)
                                                },
                                                loadRenameSuggestions = {
                                                    HeapRenameSuggestionPolicy.forVisibleArticle(
                                                        heaps = suggestionHeaps,
                                                        heapId = from,
                                                        link = link,
                                                        articleTitle = suggestionTitle,
                                                    )
                                                },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                    }
                }
            }
        },
    )
}
