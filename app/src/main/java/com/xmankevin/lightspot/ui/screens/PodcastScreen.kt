package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import android.annotation.SuppressLint
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedAnimatedVisibility
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItemWithSubmenu
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.util.time.getDateLabelFromEpoch
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedFilterTagItem
import com.xmankevin.lightspot.ui.unified.UnifiedTopBarFilterTagRow
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.reportEntryListViewport
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.util.search.KeywordParser
import com.xmankevin.lightspot.util.time.groupByDateLabel
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import java.util.concurrent.atomic.AtomicInteger
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.extendListViewportUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.listUnderNavigationRailStartPadding

private data class PodcastFilterOption(val label: String, val type: PodcastType?, val isFavorites: Boolean = false)

private const val PODCAST_SCROLL_PERF_TAG = "PodcastScrollPerf"

private val podcastFilterOptions = listOf(
    PodcastFilterOption("全部", null),
    PodcastFilterOption("收藏", null, isFavorites = true),
    PodcastFilterOption("文章播客", PodcastType.ARTICLE),
    PodcastFilterOption("每日播客", PodcastType.DAILY),
    PodcastFilterOption("话题播客", PodcastType.TOPIC),
)

internal data class PodcastNavigationContext(
    val flatOrderedIds: List<String>,
    val indexInSectionById: Map<String, Int>,
    val indexInFlatById: Map<String, Int>,
) {
    fun hasPrevious(id: String): Boolean = (indexInFlatById[id] ?: -1) > 0
    fun hasNext(id: String): Boolean {
        val index = indexInFlatById[id] ?: return false
        return index < flatOrderedIds.lastIndex
    }
}

internal fun buildPodcastNavigationContext(
    sectionsByDate: List<Pair<String, List<PodcastEntry>>>
): PodcastNavigationContext {
    val flatOrderedIds = ArrayList<String>(sectionsByDate.sumOf { it.second.size })
    val indexInSectionById = HashMap<String, Int>()
    val indexInFlatById = HashMap<String, Int>()
    var flatIndex = 0
    sectionsByDate.forEach { (_, entries) ->
        entries.forEachIndexed { sectionIndex, entry ->
            flatOrderedIds += entry.id
            indexInSectionById[entry.id] = sectionIndex
            indexInFlatById[entry.id] = flatIndex++
        }
    }
    return PodcastNavigationContext(
        flatOrderedIds = flatOrderedIds,
        indexInSectionById = indexInSectionById,
        indexInFlatById = indexInFlatById
    )
}

/** 计算 [LazyColumn] 中播客卡片 item 的 index（含分组 spacer/header）。 */
internal fun lazyListIndexForPodcastEntry(
    sectionsByDate: List<Pair<String, List<PodcastEntry>>>,
    entryId: String,
): Int? {
    var index = 0
    sectionsByDate.forEachIndexed { sectionIndex, (_, entries) ->
        if (sectionIndex > 0) index += 1
        index += 1
        for (entry in entries) {
            if (entry.id == entryId) return index
            index += 1
        }
    }
    return null
}

/** 目标卡片不在视口内，或已露出但未完整显示时需滚入。 */
internal fun podcastListItemNeedsScrollIntoView(
    layoutInfo: LazyListLayoutInfo,
    targetIndex: Int,
): Boolean {
    val item = layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    return podcastListItemNeedsScrollIntoView(
        itemOffset = item?.offset,
        itemSize = item?.size ?: 0,
        viewportStart = layoutInfo.viewportStartOffset,
        viewportEnd = layoutInfo.viewportEndOffset,
    )
}

internal fun podcastListItemNeedsScrollIntoView(
    itemOffset: Int?,
    itemSize: Int,
    viewportStart: Int,
    viewportEnd: Int,
): Boolean {
    if (itemOffset == null) return true
    return itemOffset < viewportStart || itemOffset + itemSize > viewportEnd
}

/**
 * 播客能力关闭等 Toast。须挂在 [PodcastViewModel] 的 Activity 作用域，文章页建卡也能弹。
 */
@Composable
fun PodcastCapabilityToastEffect(
    toastMessage: String?,
    onConsumed: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            showDisplayToast(context, msg, Toast.LENGTH_SHORT)
            onConsumed()
        }
    }
}

@Composable
fun PodcastScreen(
    viewModel: PodcastViewModel,
    playbackState: PlaybackState,
    isActivePage: Boolean,
    onPlayPause: (PodcastEntry) -> Unit,
    onSeek: (PodcastEntry, Long) -> Unit,
    onExpandPodcast: (PodcastEntry, List<PodcastEntry>) -> Unit,
    modifier: Modifier = Modifier,
    onSkipToEntry: (PodcastEntry) -> Unit = onPlayPause,
    listContentPaddingBottom: androidx.compose.ui.unit.Dp = 0.dp,
    /** 文章 link -> (来源, 发布时间)，用于历史文章播客卡片显示来源与时间 */
    articleMetaByLink: Map<String, Pair<String, String>> = emptyMap(),
    /** 列表回到顶部时调用，用于拉起底部统一组件，避免概率性未拉起 */
    onShowToolbar: (() -> Unit)? = null,
    onBackToTopScrollInProgressChange: ((Boolean) -> Unit)? = null,
    /** 文章播客卡片点击「阅读文章」时调用，打开该文章内容页；与资讯卡片进入文章效果一致，退出时回到播客页 */
    onOpenArticleByLink: (String) -> Unit = {},
    listState: LazyListState? = null,
    /** 大屏横屏父子级左栏：切歌/倒计时选中项滚入视口时用 [animateScrollToItem]；竖屏等场景保持 [scrollToItem]。 */
    animateScrollToSelectedOnSongChange: Boolean = false,
    /** 收藏/取消收藏播客；与全屏页收藏逻辑一致（含文章播客收藏时同步资讯收藏与静默摘要）。为 null 时使用 viewModel.toggleFavorite。 */
    onToggleFavorite: ((PodcastEntry) -> Unit)? = null,
    /** 当前已在全屏层展开的播客 entry id；对应卡片「全屏」按钮置灰。 */
    fullScreenExpandedEntryId: String? = null,
    blendTopBarWithNavigationRail: Boolean = false,
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var showAddMenu by remember { mutableStateOf(false) }
    var showDailySubMenu by remember { mutableStateOf(false) }
    var showTopicDialog by remember { mutableStateOf(false) }
    var topicInputQuery by remember { mutableStateOf("") }
    val expandedSwipeKeyState = remember { mutableStateOf<String?>(null) }
    val expandedSwipeKey: () -> String? = remember(expandedSwipeKeyState) { { expandedSwipeKeyState.value } }
    var selectedPodcastId by remember { mutableStateOf<String?>(null) }
    var entryToConfirmDelete by remember { mutableStateOf<PodcastEntry?>(null) }
    val resolvedListState = listState ?: rememberLazyListState()
    val transportPlayback = remember(
        playbackState.currentPodcastId,
        playbackState.isPlaying,
        playbackState.autoContinueCountdownSec,
        playbackState.totalDurationMs,
        playbackState.playbackSpeed,
        playbackState.isBuffering,
    ) { playbackState }
    if (BuildConfig.DEBUG && isActivePage) {
        val recomposeCounter = remember { AtomicInteger(0) }
        SideEffect {
            val n = recomposeCounter.incrementAndGet()
            if (n <= 3 || n % 40 == 0) {
                Log.d(
                    PODCAST_SCROLL_PERF_TAG,
                    "PodcastScreen recompose#$n playing=${transportPlayback.isPlaying} " +
                        "currentId=${transportPlayback.currentPodcastId}",
                )
            }
        }
        LaunchedEffect(resolvedListState) {
            var lastLogTime = 0L
            snapshotFlow {
                Triple(
                    resolvedListState.firstVisibleItemIndex,
                    resolvedListState.firstVisibleItemScrollOffset,
                    resolvedListState.layoutInfo.totalItemsCount,
                )
            }.collect { (idx, off, total) ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastLogTime >= 200L) {
                    Log.d(
                        PODCAST_SCROLL_PERF_TAG,
                        "listScroll idx=$idx off=$off total=$total elapsed=$now backplateAlpha=1f",
                    )
                    lastLogTime = now
                }
            }
        }
    }
    LaunchedEffect(
        transportPlayback.currentPodcastId,
        transportPlayback.isPlaying,
        transportPlayback.autoContinueCountdownSec,
    ) {
        selectedPodcastId = when {
            transportPlayback.isPlaying -> transportPlayback.currentPodcastId
            transportPlayback.autoContinueCountdownSec != null -> transportPlayback.currentPodcastId
            else -> null
        }
    }
    LaunchedEffect(isActivePage, transportPlayback.isPlaying) {
        if (!isActivePage && !transportPlayback.isPlaying) {
            selectedPodcastId = null
        }
    }
    LaunchedEffect(uiState.filterType, uiState.filterFavoritesOnly, uiState.podcasts) {
        val current = selectedPodcastId ?: return@LaunchedEffect
        if (uiState.podcasts.none { it.id == current }) {
            selectedPodcastId = null
        }
    }

    val globalPanelController = LocalPanelCoordinator.current
    val scope = rememberCoroutineScope()
    val tagToTopic by viewModel.topicTagToTopic.collectAsStateWithLifecycle()
    val customTopics by viewModel.topicCustomTopics.collectAsStateWithLifecycle()
    val topicClassificationStatus by viewModel.topicClassificationStatus.collectAsStateWithLifecycle()
    val topicClassificationCompleted = topicClassificationStatus == TOPIC_STATUS_COMPLETED

    androidx.compose.runtime.CompositionLocalProvider(
        com.xmankevin.lightspot.ui.unified.LocalEntryListId provides
            com.xmankevin.lightspot.ui.unified.EntryAnchorStore.LIST_PODCAST,
    ) {
    UnifiedTopBarPageShell(
        backplateAlpha = 1f,
        modifier = modifier.reportEntryListViewport(
            com.xmankevin.lightspot.ui.unified.EntryAnchorStore.LIST_PODCAST,
        ),
        blendWithNavigationRail = blendTopBarWithNavigationRail,
        reportShellChrome = isActivePage,
        topBar = {
        UnifiedTopBar(
            mode = TopBarMode.SETTINGS,
            blendWithNavigationRail = blendTopBarWithNavigationRail,
            title = null,
            titleContent = {
                DisplayText(
                    text = "听见",
                    kind = DisplayTextKind.Title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = TextUnit.Unspecified,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            },
            actions = {
                val density = LocalDensity.current
                Box(Modifier.size(TopBarHomeSearchRowHeight)) {
                    UnifiedCircleButton(
                        onClick = { showAddMenu = true },
                        icon = Icons.Default.Add,
                        contentDescription = "新建播客",
                        modifier = Modifier.size(TopBarHomeSearchRowHeight),
                        cliId = "podcast.add",
                    )
                    UnifiedMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false; showDailySubMenu = false },
                    ) {
                        UnifiedMenuItem(
                            text = { DisplayText("文章播客") },
                            cliId = "panel.show.info_selection",
                            onClick = {
                                showAddMenu = false
                                globalPanelController.showInfoSelection(
                                    singleSelect = false,
                                    onConfirm = { items ->
                                        items.forEach { item ->
                                            viewModel.addArticlePodcast(
                                                articleLink = item.link,
                                                articleTitle = item.title,
                                                articleSource = item.source,
                                                articlePubDate = item.pubDate,
                                                articleImageUrl = item.imageUrl,
                                                articleSourceIconUrl = item.sourceUrl
                                            )
                                        }
                                    },
                                    onCancel = { }
                                )
                            }
                        )
                        UnifiedMenuItemWithSubmenu(
                            text = { DisplayText("每日播客") },
                            cliId = "podcast.add.daily",
                            onClick = { showDailySubMenu = true },
                            submenuExpanded = showDailySubMenu,
                            onDismissSubmenu = { showDailySubMenu = false },
                            submenuContent = {
                                val locale = LocalLocale.current.platformLocale
                                PodcastViewModel.last7DaysDates().forEach { dateStr ->
                                    val displayLabel = getDateLabelFromEpoch(
                                        java.text.SimpleDateFormat("yyyy-MM-dd", locale).parse(dateStr)!!.time
                                    )
                                    UnifiedMenuItem(
                                        text = { DisplayText(displayLabel) },
                                        cliId = "podcast.add.daily.$dateStr",
                                        onClick = {
                                            showDailySubMenu = false
                                            showAddMenu = false
                                            viewModel.addDailyPodcast(dateStr)
                                        }
                                    )
                                }
                            }
                        )
                        UnifiedMenuItem(
                            text = { DisplayText("话题播客") },
                            cliId = "podcast.add.topic",
                            onClick = { showAddMenu = false; showTopicDialog = true }
                        )
                    }
                }
            },
            belowToolbarContent = {
                val favoriteCount = remember(uiState.allPodcasts) {
                    uiState.allPodcasts.count { it.isFavorite || it.isFavoriteLinked }
                }
                val typeToCount = remember(uiState.allPodcasts, favoriteCount) {
                    mapOf(
                        null to uiState.allPodcasts.size,
                        PodcastType.ARTICLE to uiState.allPodcasts.count { it.type == PodcastType.ARTICLE },
                        PodcastType.DAILY to uiState.allPodcasts.count { it.type == PodcastType.DAILY },
                        PodcastType.TOPIC to uiState.allPodcasts.count { it.type == PodcastType.TOPIC },
                    )
                }
                UnifiedTopBarFilterTagRow(
                    items = podcastFilterOptions.map { option ->
                        val isSelected = when {
                            option.isFavorites -> uiState.filterFavoritesOnly
                            else -> !uiState.filterFavoritesOnly && option.type == uiState.filterType
                        }
                        val count = if (option.isFavorites) {
                            favoriteCount
                        } else {
                            typeToCount[option.type] ?: 0
                        }
                        UnifiedFilterTagItem(
                            key = option.label,
                            label = option.label,
                            selected = isSelected,
                            trailingCount = count,
                            cliId = when {
                                option.isFavorites -> "podcast.filter.FAVORITES"
                                option.type != null -> "podcast.filter.${option.type.name}"
                                else -> "podcast.filter.ALL"
                            },
                            onClick = {
                                viewModel.setFilter(
                                    if (option.isFavorites) null else option.type,
                                    option.isFavorites,
                                )
                            },
                        )
                    },
                )
            }
        )
        },
        overlay = { _ ->
            if (uiState.podcasts.isNotEmpty()) {
                UnifiedBackToTop(
                    listState = resolvedListState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp),
                    cliId = "list.top.podcast",
                    itemSizeLedgerKey = uiState.filterType to uiState.filterFavoritesOnly,
                    onShowToolbar = onShowToolbar,
                    onBackToTopScrollInProgressChange = onBackToTopScrollInProgressChange,
                )
            }
        },
        content = { topBarHeight ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
            ) {
        ProvidePodcastListScroll(listState = resolvedListState) {
            val sortedPodcasts = remember(uiState.podcasts) {
                uiState.podcasts.sortedByDescending { it.generatedAt ?: it.createdAt }
            }
            val sectionsByDate = remember(sortedPodcasts) {
                groupByDateLabel(sortedPodcasts) { it.generatedAt ?: it.createdAt }
            }
            /** 与列表展示顺序一致的扁平列表，用于计算上一首/下一首并仅在有时传回调（无则置灰） */
            val flatOrderedList = remember(sectionsByDate) {
                sectionsByDate.flatMap { (_, list) -> list }
            }
            val navigationContext = remember(sectionsByDate) { buildPodcastNavigationContext(sectionsByDate) }
            val flatEntryById = remember(flatOrderedList) { flatOrderedList.associateBy { it.id } }
            LaunchedEffect(selectedPodcastId, sectionsByDate, animateScrollToSelectedOnSongChange) {
                val id = selectedPodcastId ?: return@LaunchedEffect
                val targetIndex = lazyListIndexForPodcastEntry(sectionsByDate, id) ?: return@LaunchedEffect
                val layoutInfo = resolvedListState.layoutInfo
                if (!podcastListItemNeedsScrollIntoView(layoutInfo, targetIndex)) return@LaunchedEffect
                if (animateScrollToSelectedOnSongChange) {
                    resolvedListState.animateScrollToItem(targetIndex)
                } else {
                    resolvedListState.scrollToItem(targetIndex)
                }
            }
            val atListTop by remember {
                derivedStateOf {
                    resolvedListState.firstVisibleItemIndex == 0 && resolvedListState.firstVisibleItemScrollOffset == 0
                }
            }
            LaunchedEffect(atListTop) {
                if (atListTop) onShowToolbar?.invoke()
            }
            val currentPlayingPodcastId = transportPlayback.currentPodcastId
            val livePlayback = transportPlayback
            val underRail = LocalListExtendsUnderNavigationRail.current
            Box(modifier = Modifier.fillMaxSize()) {
                val listMotionPolicy = rememberPodcastListMotionPolicy(sectionsByDate, listState = resolvedListState)
                val podcastListId = com.xmankevin.lightspot.ui.unified.LocalEntryListId.current
                // 与资讯列表同一套：转屏后按序号判断卡片在可视区上方还是下方，收回前把它滚回眼前。
                com.xmankevin.lightspot.ui.unified.ReportEntryListOrder(podcastListId, resolvedListState) { key ->
                    (key as? String)?.takeUnless { it.startsWith("header_") || it.startsWith("spacer_") }
                }
                com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(resolvedListState) { key ->
                    com.xmankevin.lightspot.ui.unified.EntryAnchorStore.listIndex(key)
                }
                LazyColumn(
                    state = resolvedListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .extendListViewportUnderNavigationRail(underRail),
                    contentPadding = PaddingValues(
                        start = 16.dp + listUnderNavigationRailStartPadding(underRail),
                        end = 16.dp,
                        top = topBarHeight + SettingsSubpageFirstContentTopGap,
                        bottom = listContentPaddingBottom + pageBottomEdgeClearance(),
                    ),
                ) {
                    sectionsByDate.forEachIndexed { sectionIndex, (dateLabel, entries) ->
                    if (sectionIndex > 0) {
                        item(key = "spacer_$dateLabel", contentType = "spacer") {
                            UnifiedSectionLabelSpacerItem(
                                modifier = podcastListAnimateItemModifier(
                                    listMotionPolicy,
                                    "spacer_$dateLabel",
                                    Modifier.fillMaxWidth(),
                                ),
                            )
                        }
                    }
                    item(key = "header_$dateLabel", contentType = "section_header") {
                        UnifiedSectionLabelItem(
                            text = dateLabel,
                            modifier = podcastListAnimateItemModifier(
                                listMotionPolicy,
                                "header_$dateLabel",
                                Modifier.fillMaxWidth(),
                            ),
                        )
                    }
                    items(
                        items = entries,
                        key = { entry -> entry.id }
                    ) { entry ->
                        val indexInSection = navigationContext.indexInSectionById[entry.id] ?: 0
                        val indexInFlat = navigationContext.indexInFlatById[entry.id] ?: -1
                        val hasPrevious = navigationContext.hasPrevious(entry.id)
                        val hasNext = navigationContext.hasNext(entry.id)
                        val previousEntry = flatEntryById[navigationContext.flatOrderedIds.getOrNull(indexInFlat - 1)]
                        val nextEntry = flatEntryById[navigationContext.flatOrderedIds.getOrNull(indexInFlat + 1)]
                        Column(
                            modifier = podcastListAnimateItemModifier(
                                listMotionPolicy,
                                entry.id,
                                Modifier.fillMaxWidth(),
                            ),
                        ) {
                            if (indexInSection > 0) Spacer(Modifier.height(12.dp))
                            SwipePodcastDeleteCardWithLivePlayback(
                                entry = entry,
                                isCurrentPodcast = entry.id == currentPlayingPodcastId,
                                livePlayback = livePlayback,
                                onPlayPause = {
                                    selectedPodcastId = entry.id
                                    onPlayPause(entry)
                                },
                                onSeek = { positionMs -> onSeek(entry, positionMs) },
                                onExpand = { onExpandPodcast(entry, uiState.podcasts) },
                                onRetry = { viewModel.retryPodcast(entry) },
                                showSkipControls = true,
                                onSkipPrevious = if (hasPrevious && previousEntry != null) {
                                    {
                                        selectedPodcastId = previousEntry.id
                                        onSkipToEntry(previousEntry)
                                    }
                                } else null,
                                onSkipNext = if (hasNext && nextEntry != null) {
                                    {
                                        selectedPodcastId = nextEntry.id
                                        onSkipToEntry(nextEntry)
                                    }
                                } else null,
                                groupPosition = UnifiedCardGroupPosition.Single,
                                expandedSwipeKey = expandedSwipeKey,
                                onSwipeExpand = { id, expanded ->
                                    expandedSwipeKeyState.value = if (expanded) id else null
                                },
                                onDeleteClick = { entryToConfirmDelete = it },
                                articleMetaByLink = articleMetaByLink,
                                isSelected = entry.id == selectedPodcastId,
                                onSelect = {
                                    selectedPodcastId = entry.id
                                    expandedSwipeKeyState.value = entry.id
                                },
                                onOpenArticle = if (entry.type == PodcastType.ARTICLE && !entry.articleLink.isNullOrBlank()) {
                                    { onOpenArticleByLink(entry.articleLink) }
                                } else null,
                                onToggleFavorite = if (onToggleFavorite != null) { { onToggleFavorite(entry) } } else { { viewModel.toggleFavorite(entry) } },
                                isFavorite = entry.isFavorite,
                                expandEnabled = fullScreenExpandedEntryId != entry.id,
                            )
                        }
                    }
                }
                }
                UnifiedAnimatedVisibility(
                    visible = uiState.podcasts.isEmpty(),
                    modifier = Modifier.fillMaxSize(),
                    label = "podcast_list_empty",
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        UnifiedEmptyState(text = "暂无播客，点击右上角 + 创建")
                    }
                }
            }
        }
        }
        },
    )

    entryToConfirmDelete?.let { entry ->
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { entryToConfirmDelete = null },
            title = "确认删除",
            text = "确定要删除该播客吗？删除后无法恢复。",
            onConfirm = {
                viewModel.deletePodcast(entry.id)
                entryToConfirmDelete = null
            }
        )
    }

    if (showTopicDialog) {
        UnifiedDialog(
            onDismissRequest = { showTopicDialog = false; topicInputQuery = "" },
            title = "话题播客",
            confirmText = "创建",
            onConfirm = {
                viewModel.addTopicPodcast(topicInputQuery.trim(), emptyList())
                topicInputQuery = ""
                showTopicDialog = false
            },
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UnifiedFormField(
                        value = androidx.compose.ui.text.input.TextFieldValue(topicInputQuery, androidx.compose.ui.text.TextRange(topicInputQuery.length)),
                        onValueChange = { topicInputQuery = it.text },
                        placeholder = "输入话题",
                        leadingIcon = Icons.Default.Tag,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        cliId = "podcast.add.topic.query",
                    )
                    Spacer(Modifier.height(12.dp))
                    UnifiedCapsuleButton(
                        text = "选择标签",
                        icon = Icons.Default.Tag,
                        cliId = "podcast.add.topic.pick_tags",
                        onClick = {
                            showTopicDialog = false
                            scope.launch {
                                val (mention, panelHiddenTags) = TopicTagSelectionRepository.resolveTagSelectionFollowInputsForOpen(scope)
                                globalPanelController.showTagSelection(
                                    tagToTopic = tagToTopic,
                                    customTopics = customTopics,
                                    tagMentionCounts = mention,
                                    hiddenTags = panelHiddenTags,
                                    singleSelect = true,
                                    onConfirm = { combined ->
                                        val tags = KeywordParser.parseToKeywords(combined)
                                        viewModel.addTopicPodcast(combined.trim(), tags)
                                        topicInputQuery = ""
                                    },
                                    onCancel = { },
                                )
                            }
                        }
                    )
                }
            }
        )
    }
    }
}
