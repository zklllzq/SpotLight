package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.business.feed.rememberSwipeCollapseEpoch
import com.xmankevin.lightspot.ui.business.feed.rememberSelected
import com.xmankevin.lightspot.ui.unified.startPositionWithoutObserving
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedFilterTagItem
import com.xmankevin.lightspot.ui.unified.UnifiedTopBarFilterTagRow
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.SettingsSubpageSystemBack
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.cardListSoftFrozenSpecs
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.collectAsStateWithBootstrap
import com.xmankevin.lightspot.ui.unified.shouldResetSelection
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 与列表项 slideOut 退场对齐，略大于动画时长，避免 Lazy 过早摘掉 key 截断滑出 */
private const val ReadLaterSwipeDismissLazyRemoveDelayMs = 210L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReadLaterScreen(
    onBack: () -> Unit,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    isDark: Boolean,
    onMarkNotInterested: (link: String, feedItem: FeedItem) -> Unit,
    deferListPlacementAnimation: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    tagRowListState: androidx.compose.foundation.lazy.LazyListState,
    viewModel: ReadLaterViewModel = viewModel(factory = ReadLaterViewModel.Factory()),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPaneActive = LocalPaneActive.current
    val allLoaded by viewModel.allEntriesFlow
        .collectAsStateWithBootstrap(holder = readLaterAllEntriesHolder, shouldCache = { it.isNotEmpty() })
    val all = allLoaded ?: readLaterAllEntriesHolder.lastValue
    val entriesSettled = allLoaded != null
    val lastOrganizeAt by viewModel.lastOrganizeAt.collectAsStateWithLifecycle()
    // 收藏 / 洞察 / 播客保持为 State：列表项按 link 派生，不在页面组合阶段读整份集合。
    val favoriteLinksLoaded = viewModel.favoriteLinksFlow
        .collectAsStateWithBootstrap(holder = readLaterFavoriteLinksHolder, shouldCache = { it.isNotEmpty() })
    val favoriteLinksState = remember(favoriteLinksLoaded) {
        derivedStateOf { favoriteLinksLoaded.value ?: readLaterFavoriteLinksHolder.lastValue }
    }
    val articleInsightsState = viewModel.articleInsights.collectAsStateWithLifecycle()
    val articlePodcastLinksState = viewModel.articlePodcastLinks.collectAsStateWithLifecycle()
    val cachedFeedItems by viewModel.cachedFeedItems.collectAsStateWithLifecycle()
    val cachedFeedByLink = remember(cachedFeedItems) {
        cachedFeedItems.associateBy { it.link }
    }
    val resolveFeedForCover = remember(cachedFeedByLink) {
        { link: String -> cachedFeedByLink[link] }
    }

    val activeEntries = remember(all) {
        all.values.filter { !it.archived }
    }
    val displayEntries = remember(activeEntries) {
        sortReadLaterEntriesByPubDateDesc(activeEntries)
    }
    val followSlice by viewModel.followSlice.collectAsStateWithLifecycle()
    val followGroupCache = remember(followSlice) { followSlice?.let(::ReadLaterFollowGroupCache) }
    val readLaterGroups = remember(displayEntries, followGroupCache) {
        followGroupCache?.group(displayEntries).orEmpty()
    }
    val readLaterCategoryKeys = remember(readLaterGroups) {
        val sortedRest = readLaterGroups
            .sortedByDescending { it.second.size }
            .map { it.first }
        listOf("全部") + sortedRest
    }
    val readLaterCategoryToCount = remember(readLaterGroups, displayEntries) {
        val m = mutableMapOf<String, Int>()
        m["全部"] = displayEntries.size
        for ((k, list) in readLaterGroups) {
            m[k] = list.size
        }
        m
    }
    var selectedReadLaterCategory by remember {
        mutableStateOf(RotationPageStatePreserver.readLaterSelectedCategory)
    }
    LaunchedEffect(readLaterCategoryKeys, followSlice) {
        if (shouldResetSelection(
                currentSelected = selectedReadLaterCategory,
                validKeys = readLaterCategoryKeys.toSet(),
                dataSettled = followSlice != null,
                defaultValue = "全部",
            )
        ) {
            selectedReadLaterCategory = "全部"
            // 不写回 Preserver：auto-reset 不应永久覆盖用户选择
        }
    }
    LaunchedEffect(displayEntries.isNotEmpty()) {
        if (displayEntries.isNotEmpty()) {
            RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_READ_LATER)
        }
    }
    // 重挂：Flow 未 settle、或非「全部」分类且 followSlice/分组未就绪时抑制空态
    val suppressReadLaterEmptyFlash =
        RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_READ_LATER) &&
            (
                (displayEntries.isEmpty() && !entriesSettled) ||
                    (
                        selectedReadLaterCategory != "全部" &&
                            followSlice == null &&
                            readLaterGroups.isEmpty()
                    )
                )
    val visibleEntries = remember(selectedReadLaterCategory, displayEntries, readLaterGroups) {
        if (selectedReadLaterCategory == "全部") displayEntries
        else {
            val links = readLaterGroups
                .find { it.first == selectedReadLaterCategory }
                ?.second
                ?.map { it.link }
                ?.toSet()
                ?: emptySet()
            displayEntries.filter { it.link in links }
        }
    }
    var pendingLazyRemovalKeys by remember { mutableStateOf(emptySet<String>()) }
    val listEntries = remember(visibleEntries, pendingLazyRemovalKeys) {
        visibleEntries.filter { it.link !in pendingLazyRemovalKeys }
    }
    LaunchedEffect(visibleEntries.map { it.link }.toSet()) {
        val stillPresent = visibleEntries.map { it.link }.toSet()
        pendingLazyRemovalKeys = pendingLazyRemovalKeys.intersect(stillPresent)
    }
    var previousReadLaterCategory by remember { mutableStateOf(selectedReadLaterCategory) }
    if (previousReadLaterCategory != selectedReadLaterCategory) {
        previousReadLaterCategory = selectedReadLaterCategory
        val (startIndex, startOffset) = listState.startPositionWithoutObserving()
        if (shouldRebindLazyListStartToIndexZero(
                firstVisibleItemIndex = startIndex,
                firstVisibleItemScrollOffset = startOffset,
            )
        ) {
            listState.requestScrollToItem(0)
        }
    }
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    val remountSkipPlacement = remember {
        RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_READ_LATER)
    }
    val readLaterLazyKeys = remember(listEntries) { listEntries.map { it.link } }
    val readLaterCardMotion = rememberCardListSoftMotionPolicy(
        lazyKeys = readLaterLazyKeys,
        freezeToIdle = remountSkipPlacement,
        listState = listState,
    )
    val readLaterFrozenMotion = remember { cardListSoftFrozenSpecs() }
    var organizing by remember { mutableStateOf(false) }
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
    val feedItemsForCopy = remember(listEntries, cachedFeedByLink) {
        listEntries.map { readLaterEntryToFeedItem(it, resolveFeedForCover(it.link)) }
    }
    val displayCopy = rememberFeedSidecarDisplayCopy(feedItemsForCopy)
    val coverPrefetchEntries = remember(feedItemsForCopy) {
        { feedCoverPrefetchEntries(feedItemsForCopy) { it.link } }
    }

    val lastOrganizeLabel = remember(lastOrganizeAt) {
        if (lastOrganizeAt <= 0L) "尚未 AI 整理"
        else {
            val fmt = SimpleDateFormat("M/d HH:mm", Locale.getDefault())
            "上次整理：${fmt.format(Date(lastOrganizeAt))}"
        }
    }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val readLaterListHorizontalPadding = 16.dp
    val readLaterListBottomPadding = 16.dp + navBarBottom

    // 切走 TAB / 资讯 overlay 盖住时仍须挂载列表：LocalPaneActive=false 只让位返回键与回顶。
    // 卸成空 Box 会丢掉 LazyListState 现场，回来先闪默认位再跳记忆位。
    if (isPaneActive) {
        SettingsSubpageSystemBack(onBack = onBack)
    }
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlphaValue,
        modifier = Modifier.testTag("read_later_screen"),
        topBar = {
        UnifiedTopBar(
            mode = TopBarMode.SETTINGS,
            title = null,
            onBack = onBack,
            backCliHitId = "nav.settings.back",
            belowToolbarContent = {
                UnifiedTopBarFilterTagRow(
                    items = readLaterCategoryKeys.map { category ->
                        UnifiedFilterTagItem(
                            key = category,
                            label = category,
                            selected = selectedReadLaterCategory == category,
                            trailingCount = readLaterCategoryToCount[category]?.takeIf { it > 0 },
                            cliId = "settings.read_later.category.$category",
                            onClick = {
                                selectedReadLaterCategory = category
                                RotationPageStatePreserver.readLaterSelectedCategory = category
                            },
                        )
                    },
                    listState = tagRowListState,
                )
            },
            titleContent = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    DisplayText(
                        text = "稍后阅读",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = TextUnit.Unspecified,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    DisplayText(
                        text = lastOrganizeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("read_later_organize_status"),
                    )
                }
            },
            actions = {
                UnifiedCircleButton(
                    cliId = "settings.read_later.organize",
                    onClick = {
                        if (organizing || displayEntries.isEmpty()) return@UnifiedCircleButton
                        scope.launch {
                            organizing = true
                            pendingLazyRemovalKeys = emptySet()
                            try {
                                when (val outcome = viewModel.organize(displayEntries)) {
                                    ReadLaterOrganizeOutcome.Success -> {
                                        selectedReadLaterCategory = "全部"
                                        RotationPageStatePreserver.readLaterSelectedCategory = "全部"
                                        showDisplayToast(context, "AI 整理完成", Toast.LENGTH_SHORT)
                                    }
                                    ReadLaterOrganizeOutcome.Empty ->
                                        showDisplayToast(context, "暂无可整理条目", Toast.LENGTH_SHORT)
                                    ReadLaterOrganizeOutcome.Duplicate ->
                                        showDisplayToast(context, "已有 AI 分流任务进行中，请稍后再试")
                                    ReadLaterOrganizeOutcome.CapabilityDisabled ->
                                        showDisplayToast(
                                            context,
                                            AiCapability.HOME_INBOX_TRIAGE.disabledActionToast(),
                                        )
                                    is ReadLaterOrganizeOutcome.Failed ->
                                        showDisplayToast(context, "整理失败：${outcome.message}")
                                }
                            } catch (e: Exception) {
                                showDisplayToast(context, "整理失败：${e.message ?: "未知错误"}", Toast.LENGTH_SHORT)
                            } finally {
                                organizing = false
                            }
                        }
                    },
                    icon = Icons.Default.AutoAwesome,
                    contentDescription = "AI 整理",
                    enabled = !organizing && displayEntries.isNotEmpty(),
                    loading = organizing,
                    modifier = Modifier.testTag("read_later_organize"),
                )
            },
        )
        },
        overlay = { _ ->
            if (isPaneActive && displayEntries.isNotEmpty() && visibleEntries.isNotEmpty()) {
                UnifiedBackToTop(
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp),
                    cliId = "list.top.read_later",
                    itemSizeLedgerKey = selectedReadLaterCategory,
                    onBackToTopScrollInProgressChange = { inProgress ->
                        newsFeedScroll.onBackToTopProgress(
                            inProgress,
                            if (inProgress) topFeedCoverUrlsForPrefetchItems(feedItemsForCopy) else emptyList(),
                        )
                    },
                )
            }
        },
        content = { topBarHeight ->
        ProvideNewsFeedListScroll(
            listState = listState,
            session = newsFeedScroll,
            coverPrefetchEntries = coverPrefetchEntries,
            surface = "read_later",
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(contentAreaBackground())
        ) {
            if (suppressReadLaterEmptyFlash) {
                // 横竖屏重挂首帧 collectAsState 可能仍是空初值：保留壳、不闪空态
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = readLaterListHorizontalPadding,
                            end = readLaterListHorizontalPadding,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            bottom = readLaterListBottomPadding + pageBottomEdgeClearance(),
                        ),
                )
            } else if (displayEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = readLaterListHorizontalPadding,
                            end = readLaterListHorizontalPadding,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            bottom = readLaterListBottomPadding + pageBottomEdgeClearance(),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedEmptyState(
                        text = "暂无稍后阅读的内容。",
                        icon = Icons.ReadLater,
                    )
                }
            } else if (visibleEntries.isEmpty() && followSlice == null && selectedReadLaterCategory != "全部") {
                // 分类已恢复、分组尚未算完：勿闪「当前分类下暂无」
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = readLaterListHorizontalPadding,
                            end = readLaterListHorizontalPadding,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            bottom = readLaterListBottomPadding + pageBottomEdgeClearance(),
                        ),
                )
            } else if (visibleEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = readLaterListHorizontalPadding,
                            end = readLaterListHorizontalPadding,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            bottom = readLaterListBottomPadding + pageBottomEdgeClearance(),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedEmptyState(
                        text = "当前分类下暂无条目。",
                        icon = Icons.ReadLater,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("read_later_list"),
                    contentPadding = PaddingValues(
                        start = readLaterListHorizontalPadding,
                        end = readLaterListHorizontalPadding,
                        top = topBarHeight + SettingsSubpageFirstContentTopGap,
                        bottom = readLaterListBottomPadding + pageBottomEdgeClearance(),
                    ),
                ) {
                        itemsIndexed(listEntries, key = { _, e -> e.link }) { index, entry ->
                            var rowVisible by remember(entry.link) { mutableStateOf(true) }
                            LaunchedEffect(rowVisible, entry.link) {
                                if (!rowVisible) {
                                    delay(ReadLaterSwipeDismissLazyRemoveDelayMs)
                                    pendingLazyRemovalKeys = pendingLazyRemovalKeys + entry.link
                                }
                            }
                            Column(
                                modifier = cardListSoftAnimateItemModifier(
                                    motion = if (deferListPlacementAnimation) {
                                        readLaterFrozenMotion
                                    } else {
                                        readLaterCardMotion.motionForKey(entry.link)
                                    },
                                    motionSuppress = newsFeedScroll.motionSuppress ||
                                        deferListPlacementAnimation,
                                    base = Modifier.fillMaxWidth(),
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
                                    ReadLaterFeedRow(
                                        index = index,
                                        entry = entry,
                                        cachedFeedOverlay = resolveFeedForCover(entry.link),
                                        isDark = isDark,
                                        isFavorited = favoriteLinksState.rememberSelected(entry.link) { entry.link in it },
                                        insight = articleInsightsState.rememberSelected(entry.link) { it[entry.link] },
                                        isHasPodcast = articlePodcastLinksState.rememberSelected(entry.link) { entry.link in it },
                                        expandedSwipeKey = expandedSwipeKey,
                                        onSwipeExpandStable = onSwipeExpandStable,
                                        collapseEpoch = collapseEpoch,
                                        onOpenArticle = { feedItem, dark ->
                                            // 乐观摘掉卡片：进页动画期间底层已 blit 冻结，返回列表即已是去掉该卡后的结果。
                                            pendingLazyRemovalKeys = pendingLazyRemovalKeys + entry.link
                                            onOpenArticle(feedItem, dark)
                                        },
                                        onToggleFavorite = { link, add ->
                                            viewModel.toggleFavorite(link, add)
                                        },
                                        onMarkNotInterested = { link, feedItem ->
                                            onMarkNotInterested(link, feedItem)
                                        },
                                        formattedTitle = displayCopy.rememberForLink(entry.link).formattedTitle,
                                    )
                                }
                            }
                        }
                }
            }
        }
        }
        },
    )
}
