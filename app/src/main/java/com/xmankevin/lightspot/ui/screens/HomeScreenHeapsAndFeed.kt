package com.xmankevin.lightspot.ui.screens
import android.content.Context
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.business.anomalyEvidenceLazyItems
import com.xmankevin.lightspot.data.insight.anomaly.showsAnomalyEvidenceChain
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.DisplayText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.screens.home.evidenceChainDisplayCount
import com.xmankevin.lightspot.ui.screens.home.homeFeedCardLazyKey
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForHeaps
import com.xmankevin.lightspot.ui.screens.home.homeAiHeapHeaderLazyIndexWithEvidence
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.data.article.ArticleState
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
import com.xmankevin.lightspot.data.insight.triage.previewArticles
import com.xmankevin.lightspot.data.insight.triage.shouldShowMoreCard
import com.xmankevin.lightspot.data.llm.aisearch.SearchState
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.unified.CardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.screens.home.NewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.icon.inboxAnomalyIconTint
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestionPolicy
import com.xmankevin.lightspot.ui.business.panel.HeapRenameDialog
import com.xmankevin.lightspot.ui.business.panel.HeapRenameRequest
import com.xmankevin.lightspot.ui.business.panel.HomeHeapRenameSuggestCliPrefix
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.FilterMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState

/** 首页搜索「查看全部结果」入口卡。搜索结果页从它长出、收回它。 */
internal const val AI_SEARCH_MORE_ANCHOR = "ai_search_more"

/** 分组「查看更多」卡的入口键。打开分组页从它长出，大屏右栏换 L2 按它的位置定方向。 */
internal fun heapMoreAnchorKey(heapId: String): String = "heap_more_$heapId"

internal fun homeHeapIndexEntries(
    heaps: List<HomeTopicVisibleHeap>,
    followedTitles: Set<String>,
): List<HomeHeapIndexEntry> = heaps.map {
    HomeHeapIndexEntry(
        heapId = it.heapId,
        title = it.title,
        count = it.evidenceChainDisplayCount(nowMillis = 0L),
        isAnomaly = it.isAnomaly,
        isFollowed = it.title in followedTitles &&
            !it.isAnomaly &&
            !it.isUncategorized &&
            it.heapId != UNCATEGORIZED_HEAP_ID,
        isUncategorized = it.isUncategorized || it.heapId == UNCATEGORIZED_HEAP_ID,
    )
}

internal fun PanelCoordinatorViewModel.syncOpenHeapIndex(
    heaps: List<HomeTopicVisibleHeap>,
    rules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules,
) {
    syncHeapIndexIfOpen(
        items = homeHeapIndexEntries(heaps, rules.followedTitleSet()),
        mergeRules = rules.merges,
        ignoredSurgeTopics = rules.ignoredSurgeTopics,
    )
}

/** 更换分组：打开议题目录，目标卡右侧「更换到这里」。能不能换由 VM 交给 InboxTriageHeapUserPolicy 判断。 */
internal fun PanelCoordinatorViewModel.showHeapMoveTargets(
    heaps: List<HomeTopicVisibleHeap>,
    rules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules,
    fromHeapId: String,
    onMoveHere: (String) -> Unit,
    onRenameToNewGroup: (String) -> Boolean,
    loadRenameSuggestions: (() -> List<com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestion>)? = null,
) {
    showHeapIndex(
        items = homeHeapIndexEntries(heaps, rules.followedTitleSet()),
        onPick = onMoveHere,
        onCancel = {},
        mergeRules = rules.merges,
        ignoredSurgeTopics = rules.ignoredSurgeTopics,
        moveSourceHeapId = fromHeapId,
        onMoveHere = onMoveHere,
        onRenameToNewGroup = onRenameToNewGroup,
        loadRenameSuggestions = loadRenameSuggestions,
    )
}

/**
 * 右滑「更换分组」配置按卡记住。每次新建会带新 lambda，数据类判等永远不等，
 * 冷启动分组几轮更新时首屏每张卡都没法跳过重组。
 */
@Composable
internal fun rememberMoveOutSwipeAction(
    link: String,
    heapId: String,
    bucket: String,
    onMoveOutOfHeap: (link: String, fromHeapId: String, bucket: String) -> Unit,
): com.xmankevin.lightspot.ui.business.feed.SwipeActionConfig {
    val currentOnMove by rememberUpdatedState(onMoveOutOfHeap)
    val container = MaterialTheme.colorScheme.secondaryContainer
    val content = MaterialTheme.colorScheme.onSecondaryContainer
    return remember(link, heapId, bucket, container, content) {
        com.xmankevin.lightspot.ui.business.feed.SwipeActionConfig(
            label = "更换分组",
            icon = Icons.AutoMirrored.Outlined.CallMerge,
            containerColor = container,
            contentColor = content,
            onAction = { currentOnMove(link, heapId, bucket) },
        )
    }
}

/** 分组标签「更名」：预填当前组名；新名已被别的组占用时并进那一组并提示。 */
@Composable
internal fun HomeHeapRenameDialog(
    viewModel: HomeViewModel,
    request: HeapRenameRequest?,
    onClose: (closedNonce: Int) -> Unit,
) {
    val pending = request ?: return
    val closeCurrent by rememberUpdatedState(onClose)
    key(pending.nonce) {
        val nonce = pending.nonce
        HeapRenameDialog(
            initialName = pending.currentTitle,
            fieldCliId = "home.heap.rename.field",
            loadSuggestions = pending.loadSuggestions,
            suggestionCliPrefix = HomeHeapRenameSuggestCliPrefix,
            onDismiss = { closeCurrent(nonce) },
            onSave = { next ->
                viewModel.renameHeap(pending.heapId, next, mergeIfTaken = true).also { saved ->
                    if (saved) closeCurrent(nonce)
                }
            },
        )
    }
}

internal fun LazyListScope.homeScreenSearchEmptyHeapsAndFeed(
    showSearchEmpty: Boolean,
    searchState: SearchState,
    aiListActive: Boolean,
    homeVisibleHeaps: List<HomeTopicVisibleHeap>,
    inboxTriageUi: InboxTriageUiState,
    globalPanelController: PanelCoordinatorViewModel,
    scope: CoroutineScope,
    newsFeedScroll: NewsFeedBackToTopSession,
    listState: LazyListState,
    viewModel: HomeViewModel,
    homeSearch: HomeSearchViewModel,
    feedState: FeedState,
    mergedReadLinks: Set<String>,
    articlePodcastLinks: Set<String>,
    articleMeta: ArticleState,
    expandedSwipeKey: () -> String?,
    collapseEpoch: () -> Int,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    isDark: Boolean,
    onSwipeExpandStable: (String?, Boolean) -> Unit,
    relevanceAnchorTagToTopic: Map<String, String>,
    relevanceAnchorCustomTopics: Set<String>,
    onOpenTopicHeap: (String) -> Unit,
    effectiveSections: List<Pair<String, List<FeedItem>>>,
    onOpenAiSearchResult: () -> Unit,
    splitPaneSelectedArticleLink: String?,
    feedFilterMotionPolicy: CardListSoftMotionPolicy,
    backToTopListMotionSuppress: Boolean,
    searchHighlightQuery: String,
    onRenameHeap: (heapId: String, title: String) -> Unit,
    expandedEvidenceHeaps: Set<String>,
    evidenceBrowseContext: Context,
    evidenceNowMillis: Long,
) {
                        val onMoveOutOfHeap: (String, String, String) -> Unit = { link, from, bucket ->
                            val suggestionHeaps = inboxTriageUi.unfilteredHeaps.ifEmpty { homeVisibleHeaps }
                            globalPanelController.showHeapMoveTargets(
                                heaps = homeVisibleHeaps,
                                rules = inboxTriageUi.userRules,
                                fromHeapId = from,
                                onMoveHere = { targetId -> viewModel.moveArticleToHeap(link, from, targetId, bucket) },
                                onRenameToNewGroup = { title -> viewModel.moveArticleToNewNamedHeap(link, from, bucket, title) },
                                loadRenameSuggestions = {
                                    HeapRenameSuggestionPolicy.forVisibleArticle(
                                        heaps = suggestionHeaps,
                                        heapId = from,
                                        link = link,
                                    )
                                },
                            )
                        }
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
                        if (showSearchEmpty) {
                            // 无结果时：空状态一项，垂直居中；淡入与列表位移动画衔接
                            item(key = "search_empty", contentType = "search_empty") {
                                val emptyMotion = feedMotionForKey("search_empty")
                                Column(
                                    modifier = homeFeedItemModifier(
                                        emptyMotion,
                                        Modifier.fillMaxWidth().fillParentMaxHeight(),
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = true,
                                            enter = fadeIn(emptyMotion.fadeInSpec),
                                            exit = fadeOut(emptyMotion.fadeOutSpec),
                                            label = "search_empty"
                                        ) {
                                            UnifiedEmptyState(
                                                text = "未找到与「${searchHighlightQuery}」相关的内容",
                                                icon = Icons.Outlined.Search,
                                                animateTextChangeAsTypewriter = true
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (!searchState.isSearchMode && aiListActive) {
                            val visibleHeaps = homeVisibleHeaps
                            if (visibleHeaps.isEmpty() && inboxTriageUi.restoreFinished) {
                                item(key = "heap_empty", contentType = "heap_empty") {
                                    Box(
                                        modifier = homeFeedItemModifier(feedMotionForKey("heap_empty")),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        UnifiedEmptyState(
                                            text = "当前筛选条件下暂无资讯",
                                            icon = Icons.Default.FilterList,
                                        )
                                    }
                                }
                            } else if (visibleHeaps.isNotEmpty()) {
                                val seenFeedLinks = HashSet<String>()
                                val openHeapIndex: (String?) -> Unit = { mergeSourceId ->
                                    val entries = homeHeapIndexEntries(visibleHeaps, inboxTriageUi.userRules.followedTitleSet())
                                    val suggestionHeaps = inboxTriageUi.unfilteredHeaps.ifEmpty { visibleHeaps }
                                    val loadRenameSuggestions = mergeSourceId?.let { sourceId ->
                                        {
                                            HeapRenameSuggestionPolicy.forVisibleGroup(
                                                suggestionHeaps,
                                                sourceId,
                                            )
                                        }
                                    }
                                    globalPanelController.showHeapIndex(
                                        items = entries,
                                        onPick = { heapId ->
                                            if (mergeSourceId != null) {
                                                viewModel.mergeHeap(mergeSourceId, heapId)
                                            } else {
                                                scope.launch {
                                                    val headerIndex = homeAiHeapHeaderLazyIndexWithEvidence(
                                                        heaps = visibleHeaps,
                                                        heapId = heapId,
                                                        nowMillis = evidenceNowMillis,
                                                        expandedHeapIds = expandedEvidenceHeaps,
                                                    )
                                                    newsFeedScroll.withLiteScroll(
                                                        coverPrefetchUrls = topFeedCoverUrlsForHeaps(
                                                            visibleHeaps,
                                                            heapId,
                                                        ),
                                                    ) {
                                                        listState.animateScrollToItem(headerIndex)
                                                    }
                                                }
                                            }
                                        },
                                        onUnfollow = { title -> viewModel.followHeapTopic(title) },
                                        onCancel = {},
                                        mergeSourceHeapId = mergeSourceId,
                                        mergeRules = inboxTriageUi.userRules.merges,
                                        ignoredSurgeTopics = inboxTriageUi.userRules.ignoredSurgeTopics,
                                        onMergeHere = { targetId ->
                                            mergeSourceId?.let { viewModel.mergeHeap(it, targetId) }
                                        },
                                        onRenameToNewGroup = mergeSourceId?.let { sourceId ->
                                            { title -> viewModel.renameHeap(sourceId, title) }
                                        },
                                        loadRenameSuggestions = loadRenameSuggestions,
                                        onCancelMerge = { sourceId -> viewModel.cancelHeapMerge(sourceId) },
                                        onCancelIgnore = { topic -> viewModel.cancelIgnoredSurge(topic) },
                                    )
                                }
                                visibleHeaps.forEachIndexed { heapIndex, heap ->
                                    if (heapIndex > 0) {
                                        item(key = "spacer_heap_${heap.heapId}", contentType = "spacer") {
                                            val spacerMotion = feedMotionForKey("spacer_heap_${heap.heapId}")
                                            UnifiedSectionLabelSpacerItem(
                                                modifier = homeFeedItemModifier(spacerMotion),
                                            )
                                        }
                                    }
                                    item(key = "header_heap_${heap.heapId}", contentType = "section_header") {
                                        val headerMotion = feedMotionForKey("header_heap_${heap.heapId}")
                                        val showFollow = !heap.isAnomaly &&
                                            !heap.isUncategorized &&
                                            heap.heapId != UNCATEGORIZED_HEAP_ID
                                        val followed = heap.title in inboxTriageUi.userRules.followedTitleSet()
                                        UnifiedSectionLabelItem(
                                            text = heap.title,
                                            modifier = homeFeedItemModifier(headerMotion),
                                            onTitleClick = { openHeapIndex(null) },
                                            titleCliId = "home.heap.title.${heap.heapId}",
                                            leadingIcon = if (heap.isAnomaly) {
                                                Icons.InboxAnomaly
                                            } else {
                                                null
                                            },
                                            leadingIconContentDescription = if (heap.isAnomaly) "异常" else null,
                                            leadingIconTint = if (heap.isAnomaly) {
                                                inboxAnomalyIconTint()
                                            } else {
                                                null
                                            },
                                            countText = "${heap.evidenceChainDisplayCount(evidenceNowMillis)} 篇",
                                            titleShowsJumpAffordance = true,
                                            trailingText = when {
                                                heap.isAnomaly && !heap.anomalyRead -> "已读"
                                                showFollow -> if (followed) "已关注" else "关注"
                                                else -> null
                                            },
                                            trailingIcon = when {
                                                heap.isAnomaly && !heap.anomalyRead -> Icons.Default.Check
                                                showFollow && followed -> Icons.Default.Check
                                                showFollow -> Icons.Default.Add
                                                else -> null
                                            },
                                            onTrailingClick = when {
                                                heap.isAnomaly && !heap.anomalyRead -> {
                                                    { heap.anomalySignature?.let { viewModel.markAnomalyRead(it) } }
                                                }
                                                showFollow -> {
                                                    { viewModel.followHeapTopic(heap.title) }
                                                }
                                                else -> null
                                            },
                                            trailingCliId = when {
                                                heap.isAnomaly && !heap.anomalyRead ->
                                                    heap.anomalySignature?.let { "home.anomaly.mark_read.$it" }
                                                showFollow -> "home.heap.follow.${heap.heapId}"
                                                else -> null
                                            },
                                            trailingEnabled = true,
                                            secondaryTrailingText = when {
                                                showFollow -> "合并"
                                                heap.isAnomaly &&
                                                    heap.anomalyKind ==
                                                    com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.SURGE ->
                                                    "忽略"
                                                else -> null
                                            },
                                            secondaryTrailingIcon = when {
                                                showFollow -> Icons.AutoMirrored.Outlined.CallMerge
                                                heap.isAnomaly &&
                                                    heap.anomalyKind ==
                                                    com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.SURGE ->
                                                    Icons.Default.VisibilityOff
                                                else -> null
                                            },
                                            onSecondaryTrailingClick = when {
                                                showFollow -> {
                                                    { openHeapIndex(heap.heapId) }
                                                }
                                                heap.isAnomaly &&
                                                    heap.anomalyKind ==
                                                    com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.SURGE -> {
                                                    { viewModel.ignoreSurgeHeap(heap.heapId) }
                                                }
                                                else -> null
                                            },
                                            secondaryTrailingCliId = when {
                                                showFollow -> "home.heap.merge.${heap.heapId}"
                                                heap.isAnomaly &&
                                                    heap.anomalyKind ==
                                                    com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.SURGE ->
                                                    "home.heap.ignore.${heap.heapId}"
                                                else -> null
                                            },
                                            tertiaryTrailingText = if (showFollow) "更名" else null,
                                            tertiaryTrailingIcon = if (showFollow) Icons.Default.Edit else null,
                                            onTertiaryTrailingClick = if (showFollow) {
                                                { onRenameHeap(heap.heapId, heap.title) }
                                            } else {
                                                null
                                            },
                                            tertiaryTrailingCliId = if (showFollow) {
                                                "home.heap.rename.${heap.heapId}"
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                    if (heap.showsAnomalyEvidenceChain()) {
                                        anomalyEvidenceLazyItems(
                                            heapId = heap.heapId,
                                            evidence = heap.anomalyEvidence,
                                            timeline = heap.anomalyTimeline,
                                            groupTitle = heap.title,
                                            expanded = heap.heapId in expandedEvidenceHeaps,
                                            onToggle = { viewModel.toggleAnomalyEvidenceFold(heap.heapId) },
                                            onOpen = { link ->
                                                scope.launch {
                                                    val item = viewModel.cachedEvidenceItem(link) ?: return@launch
                                                    onOpenArticle(item, isDark)
                                                }
                                            },
                                            onBrowse = { url -> openEvidenceInBrowser(evidenceBrowseContext, url) },
                                            itemMotion = { feedMotionForKey(it) },
                                            articles = heap.articles,
                                            readLinks = mergedReadLinks,
                                            favoriteLinks = feedState.favoriteLinks,
                                            podcastLinks = articlePodcastLinks,
                                            memberCliId = heap.anomalySignature?.let { "home.anomaly.evidence.$it" },
                                            nowMillis = evidenceNowMillis,
                                            motionSuppress = backToTopListMotionSuppress,
                                        )
                                    }
                                    val previewArticles = if (heap.isAnomaly) emptyList() else heap.previewArticles()
                                    val previewKeys = ArrayList<String>(previewArticles.size)
                                    for (article in previewArticles) {
                                        previewKeys.add(
                                            homeFeedCardLazyKey(
                                                link = article.item.link,
                                                searchMode = false,
                                                duplicateOccurrence = !seenFeedLinks.add(article.item.link),
                                            ),
                                        )
                                    }
                                    itemsIndexed(
                                        previewArticles,
                                        key = { i, _ -> previewKeys[i] },
                                        contentType = { _, _ -> "feed_card" },
                                    ) { index, article ->
                                        val feedItem = article.item
                                        val feedLazyKey = previewKeys[index]
                                        val itemMotion = feedMotionForKey(feedLazyKey)
                                        val itemModifier = homeFeedItemModifier(itemMotion)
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
                                            relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                            relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                            isSelected = splitPaneSelectedArticleLink != null &&
                                                feedItem.link == splitPaneSelectedArticleLink,
                                            extraCliId = heap.anomalySignature?.let { "home.anomaly.evidence.$it" },
                                            inboxTriageBucket = article.bucket,
                                            leadingSwipeAction = if (heap.isAnomaly) {
                                                null
                                            } else {
                                                rememberMoveOutSwipeAction(feedItem.link, heap.heapId, article.bucket, onMoveOutOfHeap)
                                            },
                                        )
                                    }
                                    if (!heap.isAnomaly && heap.shouldShowMoreCard()) {
                                        item(key = "heap_more_${heap.heapId}", contentType = "heap_more") {
                                            val moreMotion = feedMotionForKey("heap_more_${heap.heapId}")
                                            UnifiedCard(
                                                onClick = { onOpenTopicHeap(heap.heapId) },
                                                anchorKey = heapMoreAnchorKey(heap.heapId),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                                    .padding(top = 12.dp)
                                                    .cliHit("home.heap.more.${heap.heapId}")
                                                    .animateItem(
                                                        placementSpec = moreMotion.placementSpec,
                                                        fadeInSpec = moreMotion.fadeInSpec,
                                                        fadeOutSpec = moreMotion.fadeOutSpec,
                                                    ),
                                                groupPosition = UnifiedCardGroupPosition.Single,
                                            ) {
                                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                                    UnifiedCardRow(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        leading = {
                                                            DisplayText(
                                                                text = "查看更多",
                                                                style = MaterialTheme.typography.bodyLarge,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                            )
                                                        },
                                                        trailing = {
                                                            UnifiedIcon(
                                                                image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                size = UnifiedIconSize.Dp20,
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (!searchState.isSearchMode && effectiveSections.none { it.second.isNotEmpty() }) {
                            item(key = "filter_empty", contentType = "filter_empty") {
                                Box(
                                    modifier = homeFeedItemModifier(feedMotionForKey("filter_empty")),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    UnifiedEmptyState(
                                        text = "当前筛选条件下暂无资讯",
                                        icon = Icons.Default.FilterList,
                                    )
                                }
                            }
                        } else {
                        effectiveSections.forEachIndexed { sIdx, (label, items) ->
                            // AI 段已在 search_ai_slot 内用位移动画展示，此处跳过避免重复
                            if (com.xmankevin.lightspot.data.llm.aisearch.isAiSearchSectionLabel(label)) return@forEachIndexed
                            if (sIdx > 0) {
                                item(key = "spacer_$label", contentType = "spacer") {
                                    val spacerMotion = feedMotionForKey("spacer_$label")
                                    UnifiedSectionLabelSpacerItem(
                                        modifier = homeFeedItemModifier(spacerMotion),
                                    )
                                }
                            }
                            item(key = "header_$label", contentType = "section_header") {
                                val isAiSectionHeader = com.xmankevin.lightspot.data.llm.aisearch.isAiSearchSectionLabel(label)
                                val aiRefreshing = searchState.aiSearchLoading && searchState.aiSearchResults.isNotEmpty()
                                val headerMotion = feedMotionForKey("header_$label")
                                UnifiedSectionLabelItem(
                                    text = label,
                                    modifier = homeFeedItemModifier(headerMotion),
                                    trailingText = if (isAiSectionHeader) if (aiRefreshing) "搜索中⋯" else "刷新" else null,
                                    trailingIcon = if (isAiSectionHeader && !aiRefreshing) Icons.Default.Refresh else null,
                                    onTrailingClick = if (isAiSectionHeader && !aiRefreshing) { { homeSearch.refreshSemanticSearch() } } else null,
                                    showTrailingLoading = isAiSectionHeader && aiRefreshing
                                )
                            }
                            val isAiSection = com.xmankevin.lightspot.data.llm.aisearch.isAiSearchSectionLabel(label)
                            val displayItems = if (searchState.isSearchMode && isAiSection) items.take(3) else items
                            // 默认搜索与资讯流共用 feed_$link，进入/退出搜索才能 placement；
                            // 同一篇同时出现在 AI 分组时由 [homeFeedCardLazyKey] 加 AI 段前缀保唯一。
                            itemsIndexed(
                                displayItems,
                                key = { _, feedItem ->
                                    homeFeedCardLazyKey(
                                        link = feedItem.link,
                                        searchMode = searchState.isSearchMode,
                                        sectionLabel = label,
                                    )
                                },
                                contentType = { _, _ -> "feed_card" }
                            ) { index, feedItem ->
                                    val feedLazyKey = homeFeedCardLazyKey(
                                        link = feedItem.link,
                                        searchMode = searchState.isSearchMode,
                                        sectionLabel = label,
                                    )
                                    val itemMotion = feedMotionForKey(feedLazyKey)
                                    val itemModifier = homeFeedItemModifier(itemMotion)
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
                                        lowRelevanceHint = isAiSection && searchState.aiSearchLowRelevance,
                                        relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                        relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                        isSelected = splitPaneSelectedArticleLink != null &&
                                            feedItem.link == splitPaneSelectedArticleLink,
                                    )
                            }
                            // 超过 3 个 AI 语义结果时才展示「查看更多」，进入独立全量结果页。
                            // 与资讯卡相同：只在上方留 12.dp。下方组间距由组标签间隔承担，不再在卡底另加一截。
                            if (searchState.isSearchMode && isAiSection && items.size > 3) {
                                item(key = "ai_search_more", contentType = "ai_search_more") {
                                    val moreMotion = feedMotionForKey("ai_search_more")
                                    UnifiedCard(
                                        onClick = onOpenAiSearchResult,
                                        anchorKey = AI_SEARCH_MORE_ANCHOR,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(top = 12.dp)
                                            .cliHit("home.search.more_results")
                                            .animateItem(placementSpec = moreMotion.placementSpec, fadeInSpec = moreMotion.fadeInSpec, fadeOutSpec = moreMotion.fadeOutSpec),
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
