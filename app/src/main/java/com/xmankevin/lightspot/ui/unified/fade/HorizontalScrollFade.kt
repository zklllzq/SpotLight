package com.xmankevin.lightspot.ui.unified.fade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.os.Build
import kotlinx.coroutines.delay

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.chrome.TopBarFrostedHorizontalEdgeFade
import com.xmankevin.lightspot.ui.unified.chrome.TopBarFrostedVerticalEdgeFade
import com.xmankevin.lightspot.ui.unified.chrome.resolveChipEdgeFrostedBackdrop
import com.xmankevin.lightspot.ui.unified.chrome.unifiedPanelScrollFadeBackgroundColor
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.topBarChipEdgeFadeBackgroundColor
private val FadeWidth: Dp = 24.dp

/**
 * 横屏父栏顶板已经铺到屏幕左缘时，筛选行左侧渐隐条不再画。
 * 右侧渐隐、子栏、竖屏和其它滚动区仍按能否滚动显示。
 */
internal val LocalHideTopBarFilterStartFade = staticCompositionLocalOf { false }

internal fun topBarFilterStartFadeVisible(
    hideStartFade: Boolean,
    canScrollBackward: Boolean,
): Boolean = canScrollBackward && !hideStartFade

@Composable
private fun HorizontalChipEdgeFade(
    backgroundColor: Color,
    fadeFromOpaqueStart: Boolean,
    edgeWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val frostedBackdrop = resolveChipEdgeFrostedBackdrop()
    Box(
        modifier = Modifier
            .width(edgeWidth)
            .then(modifier)
            .pointerInteropFilter { false },
    ) {
        if (frostedBackdrop != null) {
            TopBarFrostedHorizontalEdgeFade(
                barColor = backgroundColor,
                fadeFromOpaqueStart = fadeFromOpaqueStart,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 横向可滚动区域两侧的 24dp 渐变遮罩：右侧从透明到背景色（提示可向左划），左侧从背景色到透明（提示可向右划）。
 * 需将 [scrollState] 同时传给 [Modifier.horizontalScroll][androidx.compose.foundation.horizontalScroll]。
 */
@Composable
fun HorizontalScrollWithFadeEdge(
    scrollState: PressOverflowScrollState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val canScrollForward by remember(scrollState) {
        derivedStateOf { scrollState.maxValue > 0 && scrollState.value < scrollState.maxValue }
    }
    val canScrollBackward by remember(scrollState) {
        derivedStateOf { scrollState.value > 0 }
    }

    val revealPlate = LocalOverlayChromeHost.current
    val showStartFade = topBarFilterStartFadeVisible(
        hideStartFade = LocalHideTopBarFilterStartFade.current,
        canScrollBackward = canScrollBackward,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .graphicsLayer { clip = false }
            .revealPlateThroughContentEdges(revealPlate, true, showStartFade, canScrollForward, FadeWidth),
    ) {
        content()
        if (!revealPlate && canScrollForward) {
            val edgeHeightModifier = if (fadeHeight != null) Modifier.height(fadeHeight) else Modifier.fillMaxHeight()
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .then(edgeHeightModifier),
                contentAlignment = Alignment.CenterEnd,
            ) {
                HorizontalChipEdgeFade(
                    backgroundColor = backgroundColor,
                    fadeFromOpaqueStart = false,
                    edgeWidth = FadeWidth,
                    modifier = edgeHeightModifier,
                )
            }
        }
        if (!revealPlate && showStartFade) {
            val edgeHeightModifier = if (fadeHeight != null) Modifier.height(fadeHeight) else Modifier.fillMaxHeight()
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .then(edgeHeightModifier),
                contentAlignment = Alignment.CenterStart,
            ) {
                HorizontalChipEdgeFade(
                    backgroundColor = backgroundColor,
                    fadeFromOpaqueStart = true,
                    edgeWidth = FadeWidth,
                    modifier = edgeHeightModifier,
                )
            }
        }
    }
}

private val LazyRowFadeWidth: Dp = 16.dp

/** 渐隐离屏层只读不改，主线程共用一个。 */
private val RevealPlateLayerPaint = androidx.compose.ui.graphics.Paint()

/**
 * 浮层里把内容边缘透掉，露出已经画好的面板/弹窗底板。
 * 不再叠一层新的玻璃，避免和底板模糊对不上。[enabled] 为假（非浮层）时原样返回。
 */
private fun Modifier.revealPlateThroughContentEdges(
    enabled: Boolean,
    horizontal: Boolean,
    showStart: Boolean,
    showEnd: Boolean,
    fade: Dp,
): Modifier {
    if (!enabled || (!showStart && !showEnd)) return this
    return this.drawWithContent {
        // 离屏层两轴都外放 [VerticalPressOverflowMainAxisPadding]。
        // 纵滑若只外放左右，弹窗输入框下方的光标圆环会被视口高度裁掉。
        val cross = VerticalPressOverflowMainAxisPadding.toPx()
        val layer = androidx.compose.ui.geometry.Rect(
            -cross,
            -cross,
            size.width + cross,
            size.height + cross,
        )
        drawContext.canvas.saveLayer(layer, RevealPlateLayerPaint)
        drawContent()
        val extent = if (horizontal) size.width else size.height
        val band = fade.toPx().coerceAtMost(extent)
        if (band > 0f) {
            fun maskBand(from: Float, opaqueFirst: Boolean) {
                val stops = if (opaqueFirst) {
                    arrayOf(0f to Color.Black, 1f to Color.Transparent)
                } else {
                    arrayOf(0f to Color.Transparent, 1f to Color.Black)
                }
                // 渐变带覆盖外放的那段，阴影跟着标签一起淡出。
                drawRect(
                    brush = if (horizontal) {
                        Brush.horizontalGradient(*stops, startX = from, endX = from + band)
                    } else {
                        Brush.verticalGradient(*stops, startY = from, endY = from + band)
                    },
                    topLeft = if (horizontal) Offset(from, -cross) else Offset(-cross, from),
                    size = if (horizontal) {
                        Size(band, size.height + cross * 2f)
                    } else {
                        Size(size.width + cross * 2f, band)
                    },
                    blendMode = BlendMode.DstIn,
                )
            }
            if (showStart) maskBand(0f, opaqueFirst = false)
            if (showEnd) maskBand(extent - band, opaqueFirst = true)
        }
        drawContext.canvas.restore()
    }
}

/**
 * 横向 LazyRow 等区域两侧的 16dp 渐变遮罩，左右边缘从背景色渐变到透明，提示可左右滑动。
 * 传入 [listState] 时仅在可滚动方向显示对应渐隐（与 [HorizontalScrollWithFadeEdge] 一致）。
 */
@Composable
fun LazyRowWithFadeEdge(
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp? = null,
    listState: LazyListState? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val edgeHeightModifier = if (fadeHeight != null) Modifier.height(fadeHeight) else Modifier.fillMaxHeight()
    val canScrollForward by remember(listState) {
        derivedStateOf {
            if (listState == null) true
            else listState.layoutInfo.totalItemsCount > 0 &&
                listState.canScrollForward
        }
    }
    val canScrollBackward by remember(listState) {
        derivedStateOf {
            if (listState == null) true
            else listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    // fadeHeight 固定行高时内容须底对齐：渐隐层 40dp 会撑高 Box，默认 TopStart 会让矮 Tag
    // 悬空，顶栏底边距大于 40dp Capsule 筛选按钮。
    val revealPlate = LocalOverlayChromeHost.current
    val showStartFade = topBarFilterStartFadeVisible(
        hideStartFade = LocalHideTopBarFilterStartFade.current,
        canScrollBackward = canScrollBackward,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (fadeHeight != null) Modifier.height(fadeHeight)
                else Modifier.wrapContentHeight(),
            )
            .graphicsLayer { clip = false }
            .revealPlateThroughContentEdges(revealPlate, true, showStartFade, canScrollForward, LazyRowFadeWidth),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .wrapContentHeight(),
            content = content,
        )
        if (!revealPlate && showStartFade) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(edgeHeightModifier),
                contentAlignment = Alignment.CenterStart,
            ) {
                HorizontalChipEdgeFade(
                    backgroundColor = backgroundColor,
                    fadeFromOpaqueStart = true,
                    edgeWidth = LazyRowFadeWidth,
                    modifier = edgeHeightModifier,
                )
            }
        }
        if (!revealPlate && canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(edgeHeightModifier),
                contentAlignment = Alignment.CenterEnd,
            ) {
                HorizontalChipEdgeFade(
                    backgroundColor = backgroundColor,
                    fadeFromOpaqueStart = false,
                    edgeWidth = LazyRowFadeWidth,
                    modifier = edgeHeightModifier,
                )
            }
        }
    }
}

private val TopicRowEdgeBlurWidth: Dp = 24.dp
private val TopicRowEdgeBlurRadius: Dp = 6.dp

/** 主题标签区域左右边缘渐隐宽度：仅该 16dp 区域内内容渐隐，非整颗标签。 */
private val TopicTagEdgeFadeWidth: Dp = 16.dp

private val VerticalScrollFadeHeight: Dp = TopicTagEdgeFadeWidth

/** 弹窗/面板纵滑渐隐高度：长于页内 16dp，与背板更融合、渐隐更充分。 */
internal val OverlayPanelVerticalScrollFadeHeight: Dp = 32.dp

/** 浮层纵滑渐隐：调用方没指定高度时用 [OverlayPanelVerticalScrollFadeHeight]。 */
private fun overlayVerticalFade(fadeHeight: Dp): Dp =
    if (fadeHeight == VerticalScrollFadeHeight) OverlayPanelVerticalScrollFadeHeight else fadeHeight

/** 统一面板 scroll 内容区滚到底时，末项与视口底的最小间距。 */
val UnifiedPanelScrollContentBottomPadding: Dp = 16.dp

internal fun ensureUnifiedPanelLazyContentPadding(
    padding: PaddingValues,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
): PaddingValues {
    val bottom = maxOf(
        padding.calculateBottomPadding(),
        UnifiedPanelScrollContentBottomPadding,
    )
    return PaddingValues(
        start = padding.calculateStartPadding(layoutDirection),
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = bottom,
    )
}

/** 统一面板 scroll fade 视口：须固定 [height]；仅 [heightIn(max)] 时 LazyColumn/Column 会撑高，渐隐错位到视口外。 */
fun Modifier.panelScrollFadeViewport(height: Dp): Modifier = height(height)

/**
 * 统一面板 scroll 渐隐视口高度：短内容取实测高度，长内容限 [maxScrollHeightPx]（Subcompose 测量约束同逻辑）。
 */
internal fun resolveUnifiedPanelScrollViewportHeightPx(
    measuredHeightPx: Int,
    maxScrollHeightPx: Int,
): Int = measuredHeightPx.coerceIn(0, maxScrollHeightPx.coerceAtLeast(0))

/** 统一面板 sheet 总高：紧贴内容且不低于 [minSheetHeightPx]、不超过 [maxSheetHeightPx]。 */
internal fun resolveUnifiedPanelSheetHeightPx(
    measuredHeightPx: Int,
    minSheetHeightPx: Int,
    maxSheetHeightPx: Int,
): Int = measuredHeightPx.coerceIn(
    minSheetHeightPx.coerceAtLeast(0),
    maxSheetHeightPx.coerceAtLeast(minSheetHeightPx),
)

/** 统一面板 Lazy 可见列表高度：平时等于终态视口；内容变矮的面板形变期内留在旧视口。 */
internal fun resolveUnifiedPanelLazyVisibleListHeightPx(
    viewportPx: Int,
    shrinkHoldPx: Int,
): Int = maxOf(viewportPx, shrinkHoldPx).coerceAtLeast(0)

/**
 * 视口 = min(可见内容实测高, [scrollableMaxHeight])：滚动容器在上限内直接包住内容，同一帧跟内容伸缩。
 * 禁止另组隐藏探针测高：密集标签会组合两遍、拖慢面板拉起；探针里的分页停在初始页，也跟不了高。
 */
@Composable
private fun UnifiedPanelMeasuredScrollFadeHost(
    scrollableMaxHeight: Dp,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    scrollState: ScrollState,
    content: @Composable BoxScope.() -> Unit,
) {
    VerticalScrollWithFadeEdge(
        scrollState = scrollState,
        backgroundColor = unifiedPanelScrollFadeBackgroundColor(),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = scrollableMaxHeight),
        fadeHeight = fadeHeight,
        wrapContentHeight = true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = UnifiedPanelScrollContentBottomPadding),
        ) {
            content()
        }
    }
}

@Composable
private fun UnifiedPanelMeasuredLazyScrollFadeHost(
    scrollableMaxHeight: Dp,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val mergedContentPadding = remember(contentPadding, layoutDirection) {
        ensureUnifiedPanelLazyContentPadding(contentPadding, layoutDirection)
    }
    val measureProbeContent: LazyListScope.() -> Unit = { withoutItemMotionForMeasureProbe().content() }
    // [0] 上一帧终态视口；[1] 收缩保持高度；[2] 本次保持的序号
    val shrinkHold = remember { IntArray(3) }
    var shrinkHoldStartedSeq by remember { mutableIntStateOf(0) }
    var shrinkHoldReleasedSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(shrinkHoldStartedSeq) {
        if (shrinkHoldStartedSeq == 0) return@LaunchedEffect
        delay(UnifiedContentFadeDurationMs.toLong())
        shrinkHoldReleasedSeq = shrinkHoldStartedSeq
    }
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val maxScrollPx = minOf(
            scrollableMaxHeight.roundToPx(),
            constraints.maxHeight.takeUnless { it == Constraints.Infinity } ?: Int.MAX_VALUE,
        ).coerceAtLeast(0)
        val measureConstraints = constraints.copy(minHeight = 0, maxHeight = maxScrollPx)

        // LazyColumn 不能 Infinity 测高；触顶 max 即视为可滚，视口钉在 max 以便下渐隐。
        // 探针不挂条目动画：变少与变多一样当帧报终态高度，面板形变同步开始。
        val intrinsicPlaceable = subcompose("intrinsic") {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = mergedContentPadding,
                verticalArrangement = verticalArrangement,
                userScrollEnabled = false,
                content = measureProbeContent,
            )
        }.first().measure(measureConstraints)

        val hitScrollCap = maxScrollPx > 0 && intrinsicPlaceable.height >= maxScrollPx
        val viewportPx = if (hitScrollCap) {
            maxScrollPx
        } else {
            resolveUnifiedPanelScrollViewportHeightPx(intrinsicPlaceable.height, maxScrollPx)
        }
        // 向上只报终态高度。变矮时可见列表在面板形变期内留在旧视口：离场项原位淡出，
        // 由面板 clipToAnimatedHeight 的收缩边逐步盖住——与变高时面板生长逐步揭开互为镜像。
        val previousViewportPx = shrinkHold[0]
        if (previousViewportPx > 0 && viewportPx < previousViewportPx) {
            val holding = shrinkHold[2] != 0 && shrinkHold[2] != shrinkHoldReleasedSeq
            shrinkHold[1] = if (holding) maxOf(shrinkHold[1], previousViewportPx) else previousViewportPx
            shrinkHold[2] = shrinkHoldStartedSeq + 1
            shrinkHoldStartedSeq = shrinkHold[2]
        }
        shrinkHold[0] = viewportPx
        val holdActive = shrinkHold[2] != 0 && shrinkHold[2] != shrinkHoldReleasedSeq
        val visibleListPx = resolveUnifiedPanelLazyVisibleListHeightPx(
            viewportPx = viewportPx,
            shrinkHoldPx = if (holdActive) shrinkHold[1] else 0,
        )
        val listWidthPx = constraints.maxWidth.coerceAtLeast(0)
        val scrollPlaceable = subcompose("scroll") {
            LazyColumnWithFadeEdge(
                listState = listState,
                backgroundColor = unifiedPanelScrollFadeBackgroundColor(),
                modifier = Modifier.fillMaxWidth(),
                fadeHeight = fadeHeight,
                contentPadding = mergedContentPadding,
                verticalArrangement = verticalArrangement,
                content = content,
            )
        }.first().measure(Constraints.fixed(width = listWidthPx, height = visibleListPx))

        layout(listWidthPx, viewportPx) {
            scrollPlaceable.place(0, 0)
        }
    }
}

/**
 * 纵向可滚动区域上下 16dp 渐隐遮罩：内容层不 DstIn；渐隐由叠加上层背景色渐变实现。
 *
 * 含可按压形变控件时请用 [PressOverflowScrollState] 重载（无 Foundation [verticalScroll] 硬裁切）。
 */
@Composable
fun VerticalScrollWithFadeEdge(
    scrollState: ScrollState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    /** 测高已确认溢出但 ScrollState.maxValue 尚未跟上时，强制显示下渐隐。 */
    contentOverflows: Boolean = false,
    /**
     * true：四边 clipToBounds（面板默认）。
     * false：仅裁切上下，允许水平溢出（弹窗内 [UnifiedHorizontalPager] 穿内容边距）。
     */
    clipHorizontally: Boolean = true,
    /**
     * true：视口高度 = min(内容实测高, 调用方 heightIn 上限)，由滚动容器自身撑开；
     * false：视口高度由调用方固定（弹窗定高视口）。
     */
    wrapContentHeight: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val canScrollForward by remember(scrollState, contentOverflows) {
        derivedStateOf {
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = scrollState.value,
                maxScroll = scrollState.maxValue,
                contentOverflows = contentOverflows,
            )
        }
    }
    val canScrollBackward by remember(scrollState) {
        derivedStateOf { VerticalScrollFadeLogic.scrollStateCanShowTopFade(scrollState.value) }
    }

    val clipModifier = if (clipHorizontally) {
        Modifier.clipToBounds()
    } else {
        Modifier.drawWithContent {
            // 视口高度内裁切；左右放宽一整倍宽度，供分页穿 24dp 内容边距；
            // 上下放宽 [VerticalPressOverflowMainAxisPadding]，供弹窗内组件按压形变/跟手位移穿出视口上下缘
            val drawScope = this
            val overflowPx = VerticalPressOverflowMainAxisPadding.toPx()
            clipRect(
                left = -size.width,
                top = -overflowPx,
                right = size.width * 2f,
                bottom = size.height + overflowPx,
            ) {
                drawScope.drawContent()
            }
        }
    }
    val revealPlate = LocalOverlayChromeHost.current
    Box(
        modifier = modifier.then(clipModifier).revealPlateThroughContentEdges(
            revealPlate, false, canScrollBackward, canScrollForward, overlayVerticalFade(fadeHeight),
        ),
    ) {
        Box(
            modifier = Modifier
                .then(if (wrapContentHeight) Modifier.fillMaxWidth() else Modifier.matchParentSize())
                .graphicsLayer { clip = false }
                .verticalScroll(scrollState),
            content = content,
        )
        if (!revealPlate) {
            VerticalScrollFadeOverlay(
                showTop = canScrollBackward,
                showBottom = canScrollForward,
                backgroundColor = backgroundColor,
                fadeHeight = fadeHeight,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 纵滑 + 按压溢出：对齐横滑 [pressOverflowHorizontalScroll]，主轴 clip 放宽、内容 [offset] 滚动，
 * 供弹窗 FormField / 按钮按压形变穿出视口。
 */
@Composable
fun VerticalScrollWithFadeEdge(
    scrollState: PressOverflowScrollState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    /** 测高已确认溢出但 ScrollState.maxValue 尚未跟上时，强制显示下渐隐。 */
    contentOverflows: Boolean = false,
    mainAxisOverflow: Dp = VerticalPressOverflowMainAxisPadding,
    bottomOverflow: Dp = mainAxisOverflow,
    content: @Composable BoxScope.() -> Unit,
) {
    val canScrollForward by remember(scrollState, contentOverflows) {
        derivedStateOf {
            VerticalScrollFadeLogic.scrollStateCanShowBottomFade(
                scrollValue = scrollState.value,
                maxScroll = scrollState.maxValue,
                contentOverflows = contentOverflows,
            )
        }
    }
    val canScrollBackward by remember(scrollState) {
        derivedStateOf { VerticalScrollFadeLogic.scrollStateCanShowTopFade(scrollState.value) }
    }

    val revealPlate = LocalOverlayChromeHost.current
    Box(
        modifier = modifier
            .graphicsLayer { clip = false }
            .pressOverflowVerticalScroll(
                state = scrollState,
                mainAxisOverflow = mainAxisOverflow,
                bottomOverflow = bottomOverflow,
            )
            .revealPlateThroughContentEdges(
                revealPlate, false, canScrollBackward, canScrollForward, overlayVerticalFade(fadeHeight),
            ),
        contentAlignment = Alignment.TopStart,
    ) {
        // unbounded=true：父级固定视口高度时仍按内容真实高度测高，否则 contentHeight==viewport → maxValue=0 无法纵滑
        // TopStart：内容区从视口顶起算，禁止按弹窗顶边/垂直居中裁掉开头
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(unbounded = true)
                .graphicsLayer { clip = false }
                .onSizeChanged { size ->
                    if (scrollState.contentHeightPx != size.height) {
                        scrollState.contentHeightPx = size.height
                    }
                }
                .offset { IntOffset(0, -scrollState.value) },
            content = content,
        )
        if (!revealPlate) {
            VerticalScrollFadeOverlay(
                showTop = canScrollBackward,
                showBottom = canScrollForward,
                backgroundColor = backgroundColor,
                fadeHeight = fadeHeight,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 固定高度视口内的纵向滚动渐隐；供 [UnifiedDialog] 调用。
 *
 * **必须**走 Foundation [ScrollState]+[verticalScroll]：
 * PressOverflow 的 offset 滚动会在弹窗内被 focus/bringIntoView 把内容起点
 * 推到弹窗上缘，而视口仍停在标题下方——开头不在视区顶。
 *
 * [clipHorizontally]=false：仅按视口高度裁切，允许横滑分页穿出内容区 24dp
 * 到达弹窗卡片左右边缘（[UnifiedHorizontalPager] parentHorizontalPadding）。
 */
@Composable
internal fun FixedHeightVerticalScrollWithFadeEdge(
    scrollState: ScrollState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    contentOverflows: Boolean = false,
    /** false 时允许内容水平画出视口（弹窗内标签分页穿边距）。 */
    clipHorizontally: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    VerticalScrollWithFadeEdge(
        scrollState = scrollState,
        backgroundColor = backgroundColor,
        modifier = modifier,
        fadeHeight = fadeHeight,
        contentOverflows = contentOverflows,
        clipHorizontally = clipHorizontally,
        content = content,
    )
}

@Composable
private fun VerticalScrollFadeOverlay(
    showTop: Boolean,
    showBottom: Boolean,
    backgroundColor: Color,
    fadeHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val fadeHeightPx = with(density) { fadeHeight.toPx() }
    val frostedBackdrop = LocalPageContentBackdrop.current ?: LocalOverlayBackdrop.current ?: LocalTopBarBackdrop.current
    val useFrostedEdge = frostedBackdrop != null
    Box(modifier = modifier) {
        if (showTop) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(fadeHeight)
                    .pointerInteropFilter { false },
            ) {
                if (useFrostedEdge) {
                    TopBarFrostedVerticalEdgeFade(
                        barColor = backgroundColor,
                        fadeFromOpaqueStart = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to backgroundColor,
                                1f to Color.Transparent,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(size.width, fadeHeightPx.coerceAtMost(size.height)),
                        )
                    }
                }
            }
        }
        if (showBottom) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(fadeHeight)
                    .pointerInteropFilter { false },
            ) {
                if (useFrostedEdge) {
                    TopBarFrostedVerticalEdgeFade(
                        barColor = backgroundColor,
                        fadeFromOpaqueStart = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to backgroundColor,
                            ),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, fadeHeightPx.coerceAtMost(size.height)),
                        )
                    }
                }
            }
            if (!useFrostedEdge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(backgroundColor)
                        .pointerInteropFilter { false },
                )
            }
        }
    }
}

/**
 * LazyColumn 上下 16dp 渐隐遮罩：显隐与 [VerticalScrollWithFadeEdge] 一致（仅溢出可滚动时显示）。
 * **UnifiedPanel 体系**须用 [UnifiedPanelLazyColumnWithFadeEdge]，禁止各 PanelContent 单独拼 modifier/底色。
 */
@Composable
fun LazyColumnWithFadeEdge(
    listState: LazyListState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val canScrollBackward by remember(listState) {
        derivedStateOf {
            VerticalScrollFadeLogic.lazyListCanShowTopFade(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
    }
    val canScrollForward by remember(listState) {
        derivedStateOf {
            VerticalScrollFadeLogic.lazyListCanShowBottomFade(listState.canScrollForward)
        }
    }

    val revealPlate = LocalOverlayChromeHost.current
    Box(
        modifier = modifier
            .clipToBounds()
            .revealPlateThroughContentEdges(
                revealPlate, false, canScrollBackward, canScrollForward, overlayVerticalFade(fadeHeight),
            ),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            content = content,
        )
        if (!revealPlate) {
            VerticalScrollFadeOverlay(
                showTop = canScrollBackward,
                showBottom = canScrollForward,
                backgroundColor = backgroundColor,
                fadeHeight = fadeHeight,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 统一面板纵向 ScrollState 渐隐区：短内容紧贴实测高度，长内容限 [scrollableMaxHeight]；
 * 底色/ frosted 材质见 [unifiedPanelScrollFadeBackgroundColor]。
 */
@Composable
fun UnifiedPanelScrollWithFadeEdge(
    scrollState: ScrollState,
    scrollableMaxHeight: Dp,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    content: @Composable BoxScope.() -> Unit,
) {
    UnifiedPanelMeasuredScrollFadeHost(
        scrollableMaxHeight = scrollableMaxHeight,
        modifier = modifier,
        fadeHeight = fadeHeight,
        scrollState = scrollState,
        content = content,
    )
}

/**
 * 统一面板 LazyColumn 渐隐区：与 [UnifiedPanelScrollWithFadeEdge] 同视口策略。
 * 必须是面板正文最后一个元素：内容变矮时列表会在面板形变期内画出自身报告高度之外，
 * 由面板收缩边裁掉；下方若还有兄弟元素会被盖住。
 */
@Composable
fun UnifiedPanelLazyColumnWithFadeEdge(
    listState: LazyListState,
    scrollableMaxHeight: Dp,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = VerticalScrollFadeHeight,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    UnifiedPanelMeasuredLazyScrollFadeHost(
        scrollableMaxHeight = scrollableMaxHeight,
        listState = listState,
        modifier = modifier,
        fadeHeight = fadeHeight,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/**
 * 主题标签横向列表容器：内容层不 DstIn 裁切；左右渐隐由 [LazyRowWithFadeEdge] 叠加上层遮罩实现，
 * 按压缩放后的 chip 可完整绘制，仅边缘被遮罩淡出。
 */
@Composable
fun TopicTagRowWithFadeAndBlur(
    state: LazyListState,
    modifier: Modifier = Modifier,
    edgeFadeBackgroundColor: Color = topBarChipEdgeFadeBackgroundColor(),
    @Suppress("UNUSED_PARAMETER") edgeBlurWidthDp: Dp = TopicRowEdgeBlurWidth,
    @Suppress("UNUSED_PARAMETER") edgeBlurRadiusDp: Dp = TopicRowEdgeBlurRadius,
    content: @Composable (LazyListState, Modifier) -> Unit,
) {
    LazyRowWithFadeEdge(
        backgroundColor = edgeFadeBackgroundColor,
        modifier = modifier.fillMaxWidth(),
        fadeHeight = TopBarHomeSearchRowHeight,
        listState = state,
    ) {
        content(
            state,
            Modifier.fillMaxWidth(),
        )
    }
}

