package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.business.feed.rememberSwipeCollapseEpoch
import com.xmankevin.lightspot.ui.business.feed.rememberSelected
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.collectAsStateWithBootstrap
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import kotlinx.coroutines.delay

/** 与 slideOut 退场对齐，略大于动画时长，避免 Lazy 过早摘掉 key截断滑出 */
private const val NotInterestedSwipeDismissLazyRemoveDelayMs = 210L

/** 重挂首帧 bootstrap holders（进程级，收编原私有 object）。 */
private val niLinksHolder =
    com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder<Set<String>>(emptySet())
private val niSnapshotsHolder =
    com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder<Map<String, FeedItem>>(emptyMap())
private val niTimestampsHolder =
    com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder<Map<String, Long>>(emptyMap())

/**
 * 「不感兴趣」设置子页：展示用户标记的资讯列表，支持滑动「移出不感兴趣」。
 * 进入文章后返回时，列表保持原位置（#10 需求）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotInterestedScreen(
    onBack: () -> Unit,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    isDark: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    viewModel: NotInterestedViewModel = viewModel(factory = NotInterestedViewModel.Factory()),
) {
    val notInterestedLinksLoaded by viewModel.notInterestedLinksFlow
        .collectAsStateWithBootstrap(holder = niLinksHolder, shouldCache = { it.isNotEmpty() })
    val notInterestedLinks = notInterestedLinksLoaded ?: niLinksHolder.lastValue
    val linksSettled = notInterestedLinksLoaded != null
    // 条目 / 已读 / 收藏 / 播客保持为 State：列表项按 link 派生，不在页面组合阶段读整份集合。
    val niEntriesState = viewModel.entries.collectAsStateWithLifecycle()
    val readLinksState = viewModel.readLinks.collectAsStateWithLifecycle()
    val favoriteLinksState = viewModel.favoriteLinks.collectAsStateWithLifecycle()
    val articlePodcastLinksState = viewModel.articlePodcastLinks.collectAsStateWithLifecycle()

    val cachedFeedItems by viewModel.cachedFeedItems.collectAsStateWithLifecycle()
    val cachedFeedByLink = remember(cachedFeedItems) {
        cachedFeedItems.associateBy { it.link }
    }
    val niSnapshotsLoaded by viewModel.snapshots
        .collectAsStateWithBootstrap(holder = niSnapshotsHolder, shouldCache = { it.isNotEmpty() })
    val niSnapshots = niSnapshotsLoaded ?: niSnapshotsHolder.lastValue
    val resolveFeedForCover = remember(cachedFeedByLink, niSnapshots) {
        { link: String -> cachedFeedByLink[link] ?: niSnapshots[link] }
    }

    // 按标记时间倒序展示（最新标记的在前）
    val allWithTsLoaded by viewModel.timestamps
        .collectAsStateWithBootstrap(holder = niTimestampsHolder, shouldCache = { it.isNotEmpty() })
    val allWithTs = allWithTsLoaded ?: niTimestampsHolder.lastValue
    // v14810 QA bug6：link-only 占位项（1970/URL 片段标题）不展示，并触发后台回填真实元数据
    LaunchedEffect(Unit) {
        viewModel.rehydratePlaceholderSnapshots()
    }
    val entries = remember(notInterestedLinks, allWithTs, cachedFeedByLink, niSnapshots) {
        notInterestedLinks
            .sortedByDescending { allWithTs[it] ?: 0L }
            .mapNotNull { link ->
                cachedFeedByLink[link] ?: niSnapshots[link]
            }
            .filterNot {
                com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it)
            }
    }
    var pendingLazyRemovalKeys by remember { mutableStateOf(emptySet<String>()) }
    val listEntries = remember(entries, pendingLazyRemovalKeys) {
        entries.filter { it.link !in pendingLazyRemovalKeys }
    }
    LaunchedEffect(entries.map { it.link }.toSet()) {
        val stillPresent = entries.map { it.link }.toSet()
        pendingLazyRemovalKeys = pendingLazyRemovalKeys.intersect(stillPresent)
    }

    LaunchedEffect(entries.isNotEmpty()) {
        if (entries.isNotEmpty()) {
            RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_NOT_INTERESTED)
        }
    }
    // Flow 未 settle 前抑制空态；已 settle 且确空则正常空态（勿 timeout clearPresented）
    val suppressNotInterestedEmptyFlash =
        entries.isEmpty() &&
            !linksSettled &&
            RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_NOT_INTERESTED)

    // 列表滚动状态持久化，使进入文章后返回时保持位置（#10 需求）
    val notInterestedListState = listState
    val newsFeedScroll = rememberNewsFeedBackToTopSession()

    val remountSkipPlacement = remember {
        RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_NOT_INTERESTED)
    }
    val readLaterListMotion = remember(remountSkipPlacement) {
        if (remountSkipPlacement) {
            ListItemMotionSpecs(
                placementSpec = tween(0),
                fadeInSpec = tween(0),
                fadeOutSpec = tween(0),
            )
        } else {
            ListItemMotionSpecs(
                placementSpec = tween(200, easing = FastOutSlowInEasing),
                fadeInSpec = tween(200, easing = FastOutSlowInEasing),
                fadeOutSpec = tween(140, easing = FastOutSlowInEasing),
            )
        }
    }
    val expandedSwipeKeyState = remember { mutableStateOf<String?>(null) }
    val expandedSwipeKey: () -> String? = remember(expandedSwipeKeyState) { { expandedSwipeKeyState.value } }
    val onSwipeExpandStable = remember {
        { link: String?, expanded: Boolean ->
            expandedSwipeKeyState.value =
                if (expanded) link
                else if (expandedSwipeKeyState.value == link) null else expandedSwipeKeyState.value
        }
    }
    val articleSession = rememberArticleSessionViewModel()
    val collapseEpoch = rememberSwipeCollapseEpoch(articleSession.articlePresented)
    val displayCopy = rememberFeedSidecarDisplayCopy(listEntries)

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val coverPrefetchEntries = remember(listEntries) {
        { feedCoverPrefetchEntries(listEntries) { it.link } }
    }
    ProvideNewsFeedListScroll(
        listState = notInterestedListState,
        session = newsFeedScroll,
        coverPrefetchEntries = coverPrefetchEntries,
        surface = "not_interested",
    ) {
    SettingsSubpageLazyScaffold(
        title = "不感兴趣",
        onBack = onBack,
        listState = notInterestedListState,
        modifier = Modifier.testTag("not_interested_screen"),
        overlay = { state, _ ->
            UnifiedBackToTop(
                listState = state,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.not_interested",
                itemSizeLedgerKey = suppressNotInterestedEmptyFlash to entries.isEmpty(),
                onBackToTopScrollInProgressChange = { inProgress ->
                    newsFeedScroll.onBackToTopProgress(
                        inProgress,
                        if (inProgress) topFeedCoverUrlsForPrefetchItems(listEntries) else emptyList(),
                    )
                },
            )
        },
    ) {
        if (suppressNotInterestedEmptyFlash) {
            item(key = "empty_suppress") {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight()
                        .fillMaxWidth(),
                )
            }
        } else if (entries.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight()
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedEmptyState(
                        text = "暂无不感兴趣的内容。",
                        icon = Icons.Outlined.ThumbDown,
                    )
                }
            }
        } else {
            itemsIndexed(listEntries, key = { _, item -> item.link }) { index, feedItem ->
                        var rowVisible by remember(feedItem.link) { mutableStateOf(true) }
                        LaunchedEffect(rowVisible, feedItem.link) {
                            if (!rowVisible) {
                                delay(NotInterestedSwipeDismissLazyRemoveDelayMs)
                                pendingLazyRemovalKeys = pendingLazyRemovalKeys + feedItem.link
                            }
                        }
                        val isRead = readLinksState.rememberSelected(feedItem.link) { feedItem.link in it }
                        val isFav = favoriteLinksState.rememberSelected(feedItem.link) { feedItem.link in it }
                        val niEntry = niEntriesState.rememberSelected(feedItem.link) { it[feedItem.link] }
                        val latestOpenArticle by androidx.compose.runtime.rememberUpdatedState(onOpenArticle)
                        val onClickStable = remember(feedItem.link, isDark) { { latestOpenArticle(feedItem, isDark) } }
                        val removeConfig = SwipeActionConfig(
                            label = "移出不感兴趣",
                            icon = Icons.Default.Remove,
                            containerColor = Color(0xFFFFF3CD),
                            contentColor = Color(0xFF7B5800),
                            onAction = {
                                rowVisible = false
                                viewModel.remove(feedItem.link)
                            },
                        )
                        val removeHitId = "settings.not_interested.remove.${feedItem.link}"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    placementSpec = if (newsFeedScroll.motionSuppress) null else readLaterListMotion.placementSpec,
                                    fadeInSpec = if (newsFeedScroll.motionSuppress) null else readLaterListMotion.fadeInSpec,
                                    fadeOutSpec = if (newsFeedScroll.motionSuppress) null else readLaterListMotion.fadeOutSpec,
                                ),
                        ) {
                            AnimatedVisibility(
                                visible = rowVisible,
                                exit = slideOutHorizontally(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> -fullWidth },
                                ) + fadeOut(
                                    animationSpec = tween(140, easing = FastOutSlowInEasing),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    if (index > 0) Spacer(Modifier.height(12.dp))
                                    SwipeActionCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .cliHit("article.card.${feedItem.link}"),
                                        item = feedItem,
                                        isFavoritesOnly = false,
                                        isFavorited = isFav,
                                        isRead = isRead,
                                        isHasPodcast = articlePodcastLinksState.rememberSelected(feedItem.link) { feedItem.link in it },
                                        translatedTitle = null,
                                        showOriginalTitleInList = true,
                                        formattedTitle = displayCopy.rememberForLink(feedItem.link).formattedTitle,
                                        onFavorite = {},
                                        onUnfavorite = {},
                                        swipeHitId = removeHitId,
                                        collapseEpoch = collapseEpoch,
                                        expandedSwipeKey = expandedSwipeKey,
                                        onSwipeExpand = onSwipeExpandStable,
                                        onClick = onClickStable,
                                        quickReadSummary = null,
                                        relevanceReason = null,
                                        changeSummary = null,
                                        swipeActionOverride = removeConfig,
                                        cardMetaPreview = niEntry?.let { entry ->
                                            buildNotInterestedListSubtitle(entry).takeIf { it.isNotBlank() }?.let { body ->
                                                FeedCardMetaPreview(
                                                    label = "不感兴趣",
                                                    body = body,
                                                    icon = Icons.Outlined.ThumbDown,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
            }
            if (navBarBottom > 0.dp) {
                item(key = "nav_bar_bottom_spacer") {
                    Spacer(Modifier.height(navBarBottom))
                }
            }
        }
    }
    }
}

private fun buildNotInterestedListSubtitle(
    entry: NotInterestedEntry,
): String {
    val typeSummary = entry.reasonTypesSummary()
    val notePreview = entry.notePreview()
    return when {
        notePreview.isNotBlank() -> "$typeSummary · $notePreview"
        else -> typeSummary
    }
}
