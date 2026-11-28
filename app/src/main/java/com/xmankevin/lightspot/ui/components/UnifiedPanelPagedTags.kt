package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.TagPaginationStore
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.UnifiedHorizontalPager
import com.xmankevin.lightspot.ui.unified.UnifiedPagerIndicator
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.DenseTagPagerBeyondViewportPageCount
import com.xmankevin.lightspot.ui.unified.DenseTagPagerShadowClipOverflow
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.DenseTagItemHost
import com.xmankevin.lightspot.ui.unified.denseTagFlowContentSize
import com.xmankevin.lightspot.ui.unified.paginateTagsByMaxRows
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.panel.GlobalPanelType
import com.xmankevin.lightspot.ui.business.panel.TagSelectionPanelContent
import com.xmankevin.lightspot.ui.business.panel.InfoSelectionPanelContent
import com.xmankevin.lightspot.ui.business.panel.AiInsightScopePanelContent
import com.xmankevin.lightspot.ui.business.panel.HiddenTagsPanelContent
import com.xmankevin.lightspot.ui.business.panel.HeapIndexPanelContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.rememberPagerState

/**
 * 分页流式标签布局：将 [items] 按 [maxPerPage] 或 [maxRows] 分页，用 [UnifiedHorizontalPager] + [FlowRow] 展示，多页时显示 [UnifiedPagerIndicator]。
 * - [maxRows] 非空时按行分页（非末页恰好 maxRows 行，末页 ≤maxRows 行），与关注主题页一致；否则按 [maxPerPage] 个数分页。
 * - [contentHorizontalPadding] 单页与多页均应用，保证与屏幕左右视觉间隔一致（默认 16.dp）。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
fun PagedFlowTagLayout(
    items: List<String>,
    modifier: Modifier = Modifier,
    maxPerPage: Int = 12,
    maxRows: Int? = null,
    parentHorizontalPadding: Dp = 16.dp,
    contentHorizontalPadding: Dp = 16.dp,
    trailingTextProvider: (String) -> String? = { null },
    content: @Composable (item: String) -> Unit
) {
    if (maxRows != null) {
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val contentPaddingPx = with(density) { (contentHorizontalPadding * 2).roundToPx() }
            val localContentWidthPx = (with(density) { maxWidth.roundToPx() } - contentPaddingPx).toFloat().coerceAtLeast(0f)
            val refWidth = TagPaginationStore.referenceContentWidthPx
            val cachedPages = TagPaginationStore.cachedPages
            val cachedTags = TagPaginationStore.cachedTags
            val textMeasurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelLarge
            val trailingStyle = MaterialTheme.typography.bodySmall
            val pages = remember(items, items.size, localContentWidthPx, maxRows, refWidth, cachedPages, cachedTags) {
                if (cachedTags == items && cachedPages != null && cachedTags.size == items.size) {
                    cachedPages
                } else {
                    val widthPx = if (refWidth > 0f) refWidth else localContentWidthPx
                    paginateTagsByMaxRows(
                        tags = items,
                        containerWidthPx = widthPx,
                        density = density,
                        maxRows = maxRows,
                        trailingTextProvider = trailingTextProvider,
                        measureMainTextPx = { text -> textMeasurer.measure(text, labelStyle).size.width.toFloat() },
                        measureTrailingTextPx = { text -> textMeasurer.measure(text, trailingStyle).size.width.toFloat() }
                    )
                }
            }
            PagedFlowTagLayoutContent(
                pages = pages,
                items = items,
                modifier = Modifier.fillMaxWidth(),
                parentHorizontalPadding = parentHorizontalPadding,
                contentHorizontalPadding = contentHorizontalPadding,
                content = content
            )
        }
    } else {
        val pages = remember(items, maxPerPage) { items.chunked(maxPerPage) }
        PagedFlowTagLayoutContent(
            pages = pages,
            items = items,
            modifier = modifier,
            parentHorizontalPadding = parentHorizontalPadding,
            contentHorizontalPadding = contentHorizontalPadding,
            content = content
        )
    }
}

internal fun buildAiInsightScopeTitle(itemCount: Int): String = "本次 $itemCount 条 AI 速览"

/**
 * 与「选择主题或标签」面板标签区一致的 chip 网格（[PagedFlowTagLayout] + [UnifiedTag] Large）。
 * [singleSelect] 为 true 时由调用方在 [onTagClick] 内替换选中集；为 false 时典型用法为 toggle 多选。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun FollowTagSelectChipGrid(
    tags: List<String>,
    selectedTags: Set<String>,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    tagMentionCounts: Map<String, Int> = emptyMap(),
    sectionLabel: String? = "选择标签",
    isFirstSection: Boolean = true,
    singleSelect: Boolean = false,
    parentHorizontalPadding: Dp = 0.dp,
    contentHorizontalPadding: Dp = 16.dp,
    sectionLabelStartPadding: Dp = 16.dp,
    cliIdPrefix: String? = null,
) {
    if (tags.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        sectionLabel?.let { label ->
            UnifiedSectionLabel(
                text = label,
                isFirstSection = isFirstSection,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = sectionLabelStartPadding),
            )
        }
        PagedFlowTagLayout(
            items = tags,
            maxRows = 5,
            modifier = Modifier.fillMaxWidth(),
            parentHorizontalPadding = parentHorizontalPadding,
            contentHorizontalPadding = contentHorizontalPadding,
            trailingTextProvider = { tag -> tagMentionCounts[tag]?.takeIf { it > 0 }?.let { " +$it" } },
        ) { tag ->
            val selected = tag in selectedTags
            UnifiedSelectableLargeTag(
                text = tag,
                selected = selected,
                trailingCount = tagMentionCounts[tag]?.takeIf { it > 0 },
                onClick = { onTagClick(tag) },
                cliId = cliIdPrefix?.let { prefix -> "$prefix$tag" },
            )
        }
    }
}

@Composable
internal fun UnifiedPanelHeaderBar(
    title: String,
    leftAction: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    rightAction: (@Composable () -> Unit)? = null
) {
    val sheetChromeGesture = LocalUnifiedPanelSheetChromeGestureModifier.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            // 标题栏空白/标题文字可拖 sheet；左右按钮在上层消费点击，不进入拖拽。
            .then(sheetChromeGesture)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.widthIn(min = UnifiedPanelHeaderSideMinWidth),
                contentAlignment = Alignment.CenterStart
            ) {
                leftAction()
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier.widthIn(min = UnifiedPanelHeaderSideMinWidth),
                contentAlignment = Alignment.CenterEnd
            ) {
                rightAction?.invoke()
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
internal fun PagedFlowTagLayoutContent(
    pages: List<List<String>>,
    items: List<String>,
    modifier: Modifier,
    parentHorizontalPadding: Dp,
    contentHorizontalPadding: Dp,
    content: @Composable (item: String) -> Unit
) {
    UnifiedInteractiveChromeClipEscapeHost(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { clip = false },
    ) {
    ProvideDenseTagAppearMotionHold {
    if (pages.size <= 1) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = contentHorizontalPadding)
                .graphicsLayer { clip = false }
                .denseTagFlowContentSize(paged = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                key(item) {
                    DenseTagItemHost {
                        content(item)
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            val pagerState = rememberPagerState(pageCount = { pages.size })
            val safeCurrentPage = pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            LaunchedEffect(pages.size) {
                val lastIndex = (pages.size - 1).coerceAtLeast(0)
                if (pagerState.currentPage > lastIndex) {
                    pagerState.scrollToPage(lastIndex)
                }
            }
            UnifiedHorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
                parentHorizontalPadding = parentHorizontalPadding,
                contentHorizontalPadding = contentHorizontalPadding,
                beyondViewportPageCount = DenseTagPagerBeyondViewportPageCount,
                // 与首页摘要分页同一套：高度按当前页插值，指示器与下方内容同一帧位移。
                heightFollowsCurrentPage = true,
                followHeightClipVerticalOverflow = DenseTagPagerShadowClipOverflow,
            ) { pageIndex ->
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { clip = false }
                        .denseTagFlowContentSize(paged = true),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pages.getOrElse(pageIndex) { emptyList() }.forEach { item ->
                        key(item) {
                            DenseTagItemHost {
                                content(item)
                            }
                        }
                    }
                }
            }
            UnifiedPagerIndicator(
                pageCount = pages.size,
                currentPage = safeCurrentPage,
                pagerState = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 16.dp)
            )
        }
    }
    }
    }
}


/** 面板可滚动区最大高度：窗高 × [maxHeightFraction] 减去标题栏等固定占位。 */
@Composable
fun rememberUnifiedPanelScrollableMaxHeight(
    fixedAboveScrollDp: Dp,
    maxHeightFraction: Float = TagSelectionPanelMaxHeightFraction,
): Dp {
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    return remember(containerHeightPx, fixedAboveScrollDp, maxHeightFraction) {
        val maxPanelHeightDp = with(density) {
            (containerHeightPx * maxHeightFraction / density.density).dp
        }
        (maxPanelHeightDp - fixedAboveScrollDp).coerceAtLeast(0.dp)
    }
}


/** 全局面板 CompositionLocal；根布局提供 [PanelCoordinatorViewModel]，子界面通过 current 发起请求。 */
val LocalPanelCoordinator = staticCompositionLocalOf<PanelCoordinatorViewModel> {
    error("No PanelCoordinatorViewModel provided")
}

/** 全局面板宿主：根据 coordinator.currentPanel 类型展示 UnifiedPanelWithDialogHost + 对应内容。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalPanelHost(
    panelCoordinator: PanelCoordinatorViewModel,
    onUnhideHiddenTag: (String) -> Unit,
) {
    val panel by panelCoordinator.currentPanel.collectAsStateWithLifecycle()
    val panelState by panelCoordinator.uiState.collectAsStateWithLifecycle()
    var dismissRequested by remember { mutableStateOf(false) }
    var onDismissComplete by remember { mutableStateOf<(() -> Unit)?>(null) }

    // S3 / 4.1：Panel 可见期置 UI 保护窗，PreVec 缩批/gap 让路；dismiss 后 280ms tail 解除。
    // Tag 按压不降级（铁律四件套锁）；保护窗只减重组，不碰玻璃参数。
    val panelVisible = panel !is GlobalPanelType.None
    LaunchedEffect(panelVisible) {
        if (panelVisible) {
            com.xmankevin.lightspot.AppContainer.setUiPerformanceProtected(true)
        } else {
            delay(com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator.PROTECTION_WINDOW_TAIL_MS)
            com.xmankevin.lightspot.AppContainer.setUiPerformanceProtected(false)
        }
    }

    fun currentCancelAction(): (() -> Unit)? = when (val current = panel) {
        is GlobalPanelType.TagSelection -> current.onCancel
        is GlobalPanelType.InfoSelection -> current.onCancel
        is GlobalPanelType.AiInsightScope -> current.onCancel
        is GlobalPanelType.HeapIndex -> current.onCancel
        is GlobalPanelType.HiddenTags -> null
        is GlobalPanelType.None -> null
    }

    fun requestDismiss(afterDismiss: (() -> Unit)? = null) {
        onDismissComplete = afterDismiss
        dismissRequested = true
    }
    androidx.compose.runtime.SideEffect {
        panelCoordinator.bindHostRequestDismiss { requestDismiss() }
    }

    fun consumeDismiss() {
        // 无显式回调时，默认视为取消路径（返回键/系统关闭等）。
        val callback = onDismissComplete ?: currentCancelAction()
        onDismissComplete = null
        dismissRequested = false
        panelCoordinator.dismiss()
        callback?.invoke()
    }
    UnifiedPanelWithDialogHost(
        visible = panel !is GlobalPanelType.None,
        onDismiss = { consumeDismiss() },
        onSheetFractionChange = null,
        onDisplayFractionChange = { panelCoordinator.updatePanelDisplayFraction(it) },
        maxHeightFraction = TagSelectionPanelMaxHeightFraction,
        dismissRequested = dismissRequested,
        onScrimClick = { requestDismiss(currentCancelAction()) }
    ) {
        when (val current = panel) {
            is GlobalPanelType.None -> { }
            is GlobalPanelType.TagSelection -> TagSelectionPanelContent(
                tagToTopic = current.tagToTopic,
                customTopics = current.customTopics,
                tagMentionCounts = current.tagMentionCounts,
                hiddenTags = current.hiddenTags,
                plainTags = current.plainTags,
                onConfirm = { combined -> requestDismiss { current.onConfirm(combined) } },
                onCancel = { requestDismiss { current.onCancel() } }
            )
            is GlobalPanelType.InfoSelection -> InfoSelectionPanelContent(
                items = panelState.selectableFeedItems,
                articleInsights = panelState.articleInsights,
                readLinks = panelState.readLinks,
                singleSelect = current.singleSelect,
                onConfirm = { items -> requestDismiss { current.onConfirm(items) } },
                onCancel = { requestDismiss { current.onCancel() } }
            )
            is GlobalPanelType.AiInsightScope -> {
                val scopeItems = remember(panelState.rawFeedItems, current.articleLinks) {
                    panelCoordinator.insightScopeItems(current.articleLinks)
                }
                AiInsightScopePanelContent(
                    items = scopeItems,
                    articleInsights = panelState.articleInsights,
                    articleLinks = current.articleLinks,
                    readLinks = panelState.readLinks,
                    onOpenArticle = { item -> requestDismiss { current.onOpenArticle(item) } },
                    onClose = { requestDismiss { current.onCancel() } }
                )
            }
            is GlobalPanelType.HiddenTags -> HiddenTagsPanelContent(
                hiddenTags = panelState.hiddenTags,
                onUnhideTag = onUnhideHiddenTag,
                onClose = { requestDismiss() },
            )
            is GlobalPanelType.HeapIndex -> HeapIndexPanelContent(
                items = current.items,
                onPick = { heapId -> requestDismiss { current.onPick(heapId) } },
                onUnfollow = current.onUnfollow,
                onClose = { requestDismiss { current.onCancel() } },
                mergeSourceHeapId = current.mergeSourceHeapId,
                mergeRules = current.mergeRules,
                ignoredSurgeTopics = current.ignoredSurgeTopics,
                onMergeHere = { heapId -> requestDismiss { current.onMergeHere(heapId) } },
                moveSourceHeapId = current.moveSourceHeapId,
                onMoveHere = { heapId -> requestDismiss { current.onMoveHere(heapId) } },
                onRenameToNewGroup = current.onRenameToNewGroup?.let { rename ->
                    { title ->
                        val saved = rename(title)
                        if (saved) requestDismiss { }
                        saved
                    }
                },
                loadRenameSuggestions = current.loadRenameSuggestions,
                onCancelMerge = current.onCancelMerge,
                onCancelIgnore = current.onCancelIgnore,
            )
        }
    }
}
