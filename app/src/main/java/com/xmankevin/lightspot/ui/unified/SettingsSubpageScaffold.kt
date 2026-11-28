package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
/**
 * 设置子页顶栏估算高度：旋转重挂首帧 [UnifiedTopBarPageShell.topBarHeight] 为 0.dp，
 * 用估算值兜底避免内容闪上移；实测值到达后取 max。
 *
 * - 无 [belowToolbarContent]：statusBar + 工具栏行（4+40）+ 底边距 10
 * - 有 [belowToolbarContent]：再叠加第二行（6+40）+ 底边距 10
 */
@Composable
private fun estimatedSettingsTopBarHeight(belowToolbarContent: (@Composable () -> Unit)?): Dp {
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusBarSafe = maxOf(statusBarTopPadding, 24.dp)
    return statusBarSafe +
        if (belowToolbarContent != null) {
            TopBarHomeSearchRowBlockHeightWithFilterGap +
                TopBarSecondaryRowContentHeight + TopBarInnerBottomPadding
        } else {
            TopBarHomeSearchRowBlockHeightCompact
        }
}

/** 设置子页 overlay 默认回顶：与 [RssSettingsScreen] 等已接入页一致（450ms 显隐 + [UnifiedCircleButton]）。 */
@Composable
internal fun BoxWithConstraintsScope.SettingsSubpageDefaultBackToTopOverlay(
    scroll: ScrollState,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景 Haze 无法采样 SurfaceView）。 */
    backToTopContainerColor: Color? = null,
    cliId: String? = null,
) {
    val childOverlayActive = LocalSettingsChildOverlayActive.current
    val paneActive = LocalPaneActive.current
    if (!paneActive || childOverlayActive) return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scrolledPx = rememberScrollStateScrolledPx(scroll)
    UnifiedBackToTop(
        scrolledPx = scrolledPx,
        viewportHeight = with(density) { maxHeight.roundToPx() },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp),
        containerColor = backToTopContainerColor,
        cliId = cliId,
        onClick = { scope.launch { scroll.animateScrollTo(0) } },
    )
}

@Composable
internal fun BoxWithConstraintsScope.SettingsSubpageDefaultBackToTopOverlay(
    listState: LazyListState,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景 Haze 无法采样 SurfaceView）。 */
    backToTopContainerColor: Color? = null,
    onBackToTopScrollInProgressChange: ((Boolean) -> Unit)? = null,
    cliId: String? = null,
    itemSizeLedgerKey: Any = Unit,
) {
    val childOverlayActive = LocalSettingsChildOverlayActive.current
    val paneActive = LocalPaneActive.current
    if (!paneActive || childOverlayActive) return
    UnifiedBackToTop(
        listState = listState,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp),
        containerColor = backToTopContainerColor,
        itemSizeLedgerKey = itemSizeLedgerKey,
        onBackToTopScrollInProgressChange = onBackToTopScrollInProgressChange,
        cliId = cliId,
    )
}

/**
 * 设置子页统一壳：Haze 毛玻璃顶栏浮层 + 内容可滚入顶栏区（非 Scaffold 叠色/双重 statusBar）。
 */
@Composable
fun SettingsSubpageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    backIcon: ImageVector? = null,
    backText: String? = null,
    backContentDescription: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    belowToolbarContent: (@Composable () -> Unit)? = null,
    onTopBarHeightChange: ((Dp) -> Unit)? = null,
    scrollModifier: Modifier = Modifier,
    backToTopCliId: String? = null,
    listSurface: String = "settings_sub_column",
    overlay: @Composable BoxWithConstraintsScope.(ScrollState, scrolledPx: Int) -> Unit = { scroll, _ ->
        SettingsSubpageDefaultBackToTopOverlay(scroll = scroll, cliId = backToTopCliId)
    },
    /** 非 null 时覆盖 L2 让位 Local；L3 自身页（如 HDR 验证）须传 false。 */
    systemBackCoveredByUpperLayer: Boolean? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = scrollState
    val scrolledPx by remember(scroll) { derivedStateOf { scroll.value } }
    val estimatedHeight = estimatedSettingsTopBarHeight(belowToolbarContent)
    val paneActive = LocalPaneActive.current
    SettingsSubpageSystemBack(
        onBack = onBack,
        enabled = paneActive,
        coveredByUpperLayer = systemBackCoveredByUpperLayer,
    )
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlpha(scrolledPx, topBarBackplateThresholdPx()),
        modifier = modifier,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = title,
                onBack = onBack,
                backIcon = backIcon,
                backText = backText,
                backContentDescription = backContentDescription,
                backCliHitId = "nav.settings.back",
                actions = actions,
                belowToolbarContent = belowToolbarContent,
                applyStatusBarInsets = true,
            )
        },
        overlay = {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                overlay(scroll, scrolledPx)
            }
        },
        content = { topBarHeight ->
            val resolved = if (topBarHeight > 0.dp) topBarHeight else estimatedHeight
            onTopBarHeightChange?.invoke(resolved)
            ProvideUnifiedListScroll(scrollState = scroll, surface = listSurface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(contentAreaBackground())
                    .verticalScroll(scroll)
                    .then(scrollModifier)
                    .padding(horizontal = SettingsContentPadding)
                    .padding(bottom = 16.dp + pageBottomEdgeClearance()),
            ) {
                Spacer(Modifier.height(resolved + SettingsSubpageFirstContentTopGap))
                content()
            }
            }
        },
    )
}

/** 设置子页 LazyColumn 壳：顶栏 Haze 浮层 + 列表滚入 blur 区。 */
@Composable
fun SettingsSubpageLazyScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState,
    backIcon: ImageVector? = null,
    backText: String? = null,
    backContentDescription: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    belowToolbarContent: (@Composable () -> Unit)? = null,
    onTopBarHeightChange: ((Dp) -> Unit)? = null,
    listModifier: Modifier = Modifier,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景 Haze 无法采样 SurfaceView）。 */
    backToTopContainerColor: Color? = null,
    backToTopCliId: String? = null,
    backToTopItemSizeLedgerKey: Any = Unit,
    listSurface: String = "settings_sub_lazy",
    overlay: @Composable BoxWithConstraintsScope.(LazyListState, topBarHeight: Dp) -> Unit = { state, _ ->
        SettingsSubpageDefaultBackToTopOverlay(
            listState = state,
            backToTopContainerColor = backToTopContainerColor,
            cliId = backToTopCliId,
            itemSizeLedgerKey = backToTopItemSizeLedgerKey,
        )
    },
    /** 非 null 时覆盖 L2 让位 Local；L3 自身页（实况验证）须传 false。 */
    systemBackCoveredByUpperLayer: Boolean? = null,
    content: LazyListScope.() -> Unit,
) {
    val state = listState
    val scrolledPx by remember(state) {
        derivedStateOf {
            if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset
            else Int.MAX_VALUE
        }
    }
    val estimatedHeight = estimatedSettingsTopBarHeight(belowToolbarContent)
    val paneActive = LocalPaneActive.current
    SettingsSubpageSystemBack(
        onBack = onBack,
        enabled = paneActive,
        coveredByUpperLayer = systemBackCoveredByUpperLayer,
    )
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlpha(scrolledPx, topBarBackplateThresholdPx()),
        modifier = modifier,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = title,
                onBack = onBack,
                backIcon = backIcon,
                backText = backText,
                backContentDescription = backContentDescription,
                backCliHitId = "nav.settings.back",
                actions = actions,
                belowToolbarContent = belowToolbarContent,
                applyStatusBarInsets = true,
            )
        },
        overlay = { topBarHeight ->
            val resolved = if (topBarHeight > 0.dp) topBarHeight else estimatedHeight
            BoxWithConstraints(Modifier.fillMaxSize()) {
                overlay(state, resolved)
            }
        },
        content = { topBarHeight ->
            val resolved = if (topBarHeight > 0.dp) topBarHeight else estimatedHeight
            onTopBarHeightChange?.invoke(resolved)
            ProvideUnifiedListScroll(
                listState = state,
                enableCardPool = true,
                surface = listSurface,
            ) {
                LazyColumn(
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(contentAreaBackground())
                        .then(listModifier),
                    contentPadding = PaddingValues(
                        start = SettingsContentPadding,
                        end = SettingsContentPadding,
                        top = resolved,
                        bottom = 16.dp + pageBottomEdgeClearance(),
                    ),
                ) {
                    item(key = "settings_subpage_content_top_gap") {
                        Spacer(Modifier.height(SettingsSubpageFirstContentTopGap))
                    }
                    content()
                }
            }
        },
    )
}
