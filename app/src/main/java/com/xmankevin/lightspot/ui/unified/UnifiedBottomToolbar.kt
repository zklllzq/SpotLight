package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import com.xmankevin.lightspot.ui.unified.glass.OverlayAncestorTransformStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.chrome.BottomBarEdgeLightingIslandPunch
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.LocalBottomBarEdgeLightingIslandPunch
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedBottomToolbarPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeFloatingShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePanelHost
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarHighlightCenter
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.resolveBottomCapsuleBarChromePolicy
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.chrome.catalogLiquidBottomBarInteractiveHighlight
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromePanelHitZone
import com.xmankevin.lightspot.ui.unified.observe.unifiedChromeOcclusion
/** 竖屏浮动胶囊底栏：内容区高度。 */
val BottomToolbarCapsuleContentHeight = 64.dp

/** 竖屏浮动胶囊底栏：胶囊底缘至系统导航栏顶的悬浮间距。 */
val BottomToolbarCapsuleFloatGap = 16.dp

/** 竖屏浮动胶囊底栏：左右外边距下限（小屏保证与屏缘留白）。 */
val BottomToolbarCapsuleHorizontalMarginMin = 16.dp

/** 竖屏浮动胶囊底栏：左右外边距上限（宽屏收窄胶囊宽度；仅当胶囊已达 [BottomToolbarMinTabWidth] 下限仍无法继续扩边距时生效）。 */
val BottomToolbarCapsuleHorizontalMarginMax = 96.dp

/** 竖屏浮动胶囊底栏：单个 TAB 最小宽度（icon + 文案）。 */
val BottomToolbarMinTabWidth = 72.dp

/** 竖屏浮动胶囊底栏：单个 TAB 最大宽度（宽屏下胶囊不再随屏宽等比拉长）。 */
val BottomToolbarMaxTabWidth = 100.dp

private val BottomToolbarCapsuleShape = RoundedCornerShape(BottomToolbarCapsuleContentHeight / 2)

internal data class BottomToolbarCapsuleLayout(
    val capsuleWidth: Dp,
    val horizontalMargin: Dp,
)

/** 按容器长度与槽位数计算胶囊长度与两端边距（单槽 ∈ [min, max]，长屏优先扩边距收窄胶囊）。 */
internal fun computeBottomToolbarCapsuleLayout(
    containerWidth: Dp,
    slotCount: Int,
    minTab: Dp = BottomToolbarMinTabWidth,
    maxTab: Dp = BottomToolbarMaxTabWidth,
    minMargin: Dp = BottomToolbarCapsuleHorizontalMarginMin,
    maxMargin: Dp = BottomToolbarCapsuleHorizontalMarginMax,
): BottomToolbarCapsuleLayout {
    val count = slotCount.coerceAtLeast(1)
    val minCapsuleWidth = minTab * count
    val maxCapsuleWidth = maxTab * count
    val maxWidthWithMinMargin = containerWidth - minMargin * 2

    var capsuleWidth = maxWidthWithMinMargin
        .coerceAtMost(maxCapsuleWidth)
        .coerceAtLeast(minCapsuleWidth)

    var horizontalMargin = (containerWidth - capsuleWidth) / 2
    if (capsuleWidth <= minCapsuleWidth) {
        horizontalMargin = horizontalMargin.coerceAtMost(maxMargin)
        capsuleWidth = (containerWidth - horizontalMargin * 2).coerceAtLeast(minCapsuleWidth)
    } else {
        horizontalMargin = horizontalMargin.coerceAtLeast(minMargin)
    }

    return BottomToolbarCapsuleLayout(
        capsuleWidth = capsuleWidth,
        horizontalMargin = horizontalMargin,
    )
}

/**
 * 底岛按压缩放。迷你播放器只跟胶囊左缘平移，保持固定间距，自身不缩放。
 */
internal class BottomCapsulePlateStore {
    var pressProgress by mutableFloatStateOf(0f)
    var widthPx by mutableFloatStateOf(0f)
    /** 滑块所在槽位，含小数。点击弹簧和手指拖动都写这里，TAB 选中色跟着它走。 */
    var dragIndex by mutableFloatStateOf(0f)
}

internal val LocalBottomCapsulePlateStore = compositionLocalOf { BottomCapsulePlateStore() }

internal const val BottomCapsulePressExtraDp = 16f

/** 和胶囊壳同一套按压缩放。原点在中心。 */
internal fun bottomCapsuleShellPressScale(widthPx: Float, pressProgress: Float, pressExtraPx: Float): Float {
    if (widthPx <= 0f) return 1f
    return 1f + (pressExtraPx / widthPx) * pressProgress
}

/** 中心缩放后左缘的水平偏移。正值向右。迷你播放器用它保持间距。 */
internal fun bottomCapsulePlateLeftEdgeDeltaPx(
    widthPx: Float,
    pivotX: Float,
    scaleX: Float,
    translationX: Float,
): Float {
    if (widthPx <= 0f) return 0f
    val originX = pivotX.coerceIn(0f, 1f) * widthPx
    return originX * (1f - scaleX) + translationX
}

/** 竖屏列表底部留白：胶囊 + 悬浮间距 + [contentGap] + 导航栏 inset。 */
fun bottomToolbarPortraitListBottomInset(
    navBarBottom: Dp,
    contentGap: Dp = 8.dp,
): Dp = BottomToolbarCapsuleContentHeight + BottomToolbarCapsuleFloatGap + contentGap + navBarBottom

/** 竖屏底栏滚动 hide 动画位移（胶囊 + 悬浮间距 + 导航栏 inset）。 */
fun bottomToolbarPortraitScrollHideHeight(navBarBottom: Dp): Dp =
    BottomToolbarCapsuleContentHeight + BottomToolbarCapsuleFloatGap + navBarBottom

/**
 * 统一底部胶囊 frosted 壳（TAB 导航 / 编辑模式操作栏等共用 chrome）。
 * 条形背板无论有无选中岛，方案 C 都走 [LiquidGlassSolutionCStyle.BottomBar] 霜化，与无选中态对齐。
 */
@Composable
private fun UnifiedBottomToolbarCapsuleShell(
    capsuleWidth: Dp,
    pressScaleProgress: Float = 0f,
    suppressPanelPressChrome: Boolean = false,
    /** 竖屏横条为 false；横屏左栏把同一条岛转成沿竖直方向，玻璃配方不变。 */
    trackVertical: Boolean = false,
    /** 方案 C 有选中岛：外条 InteractiveHighlight（滑块投到外条的一圈光晕）。 */
    islandInteractiveHighlight: BottomBarEdgeLightingIslandPunch? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val barColor = frostedChromeBarColor()
    val longSide = capsuleWidth
    val shortSide = BottomToolbarCapsuleContentHeight
    val topPlateOccluder = LocalLandscapeTopPlateOccluder.current
    val ancestorTransformHost = remember { OverlayAncestorTransformStore() }
    DisposableEffect(topPlateOccluder, trackVertical) {
        onDispose {
            if (trackVertical) topPlateOccluder?.island = null
        }
    }
    UnifiedInteractiveChromePanelHost(
        modifier = Modifier
            .width(if (trackVertical) shortSide else longSide)
            .height(if (trackVertical) longSide else shortSide)
            .graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                val scale = bottomCapsuleShellPressScale(
                    if (trackVertical) size.height else size.width,
                    pressScaleProgress,
                    BottomCapsulePressExtraDp.dp.toPx(),
                )
                scaleX = scale
                scaleY = scale
                clip = false
            },
        shape = BottomToolbarCapsuleShape,
        tuning = if (suppressPanelPressChrome) {
            UnifiedBottomToolbarPanelChromeTuning.copy(
                suppressPressTransform = true,
                pressGlow = false,
            )
        } else {
            UnifiedBottomToolbarPanelChromeTuning
        },
        shadowElevation = UnifiedChromeFloatingShadowElevation,
        overlaysBehindContent = suppressPanelPressChrome,
        background = {
            val highlightPunch = islandInteractiveHighlight
            // 先 clip → 毛玻璃 → 再叠 Plus 光晕（Catalog 透玻璃；我们 frost 更实，须在玻璃上）
            Box(
                modifier = Modifier
                    .matchParentSize()
                    // 外层按压缩放之内取坐标：外条玻璃据此乘回缩放的逆，页内 HDR Surface 不跟着缩放位移。
                    .onPlaced { ancestorTransformHost.coordinates = it }
                    .then(
                        // 在按压缩放与形变层之内取形状，父栏顶板镂空才跟着岛的拉伸和位移走。
                        if (trackVertical && topPlateOccluder != null) {
                            Modifier.onGloballyPositioned {
                                topPlateOccluder.island = it.toTopPlateOccluder()
                            }
                        } else {
                            Modifier
                        },
                    )
                    .unifiedAntiAliasedClip(BottomToolbarCapsuleShape),
            ) {
                FrostedBarBackgroundLayer(
                    barColor = barColor,
                    modifier = Modifier.matchParentSize(),
                    shape = BottomToolbarCapsuleShape,
                    preferPageContentBackdrop = true,
                    style = LiquidGlassSolutionCStyle.BottomBar,
                    ancestorTransformHost = ancestorTransformHost,
                )
                if (highlightPunch != null && highlightPunch.pressProgress > 0.001f) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .unifiedAntiAliasedClip(BottomToolbarCapsuleShape)
                            .catalogLiquidBottomBarInteractiveHighlight(
                                pressProgress = highlightPunch.pressProgress,
                                highlightCenterInBar = { barSize ->
                                    catalogLiquidBottomBarHighlightCenter(
                                        barSize = barSize,
                                        islandLeftPx = highlightPunch.leftPx,
                                        islandWidthPx = highlightPunch.widthPx,
                                    )
                                },
                                islandWidthPx = highlightPunch.widthPx,
                                islandHeightPx = highlightPunch.heightPx,
                                islandScaleX = highlightPunch.scaleX,
                                islandScaleY = highlightPunch.scaleY,
                            ),
                    )
                }
            }
        },
        content = content,
    )
}

/**
 * 统一底部胶囊视觉组件：浮动 frosted 壳 + 布局计算 + 导航栏 inset。
 * TAB 导航、编辑模式操作栏等业务内容通过 [content] 注入。
 */
@Composable
fun UnifiedBottomCapsuleBar(
    slotCount: Int,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
        islandMode: BottomCapsuleIslandMode = BottomCapsuleIslandMode.None,
    selectedSlotIndex: Int = 0,
    hiddenTintContent: (@Composable RowScope.() -> Unit)? = null,
    onIslandSlotActivated: (Int) -> Unit = {},
    islandSlotKeys: List<Any> = emptyList(),
    /** 岛左侧那一颗。必须是胶囊壳的兄弟，不能画进岛的玻璃层里。竖直时改到岛上端。 */
    leadingSibling: (@Composable () -> Unit)? = null,
    /** 横屏左栏：同一套底岛沿竖直方向排，文字仍横排。 */
    trackVertical: Boolean = false,
    verticalContent: (@Composable ColumnScope.() -> Unit)? = null,
    verticalHiddenTint: (@Composable ColumnScope.() -> Unit)? = null,
    /** 横排内容；[trackVertical] 时改用 [verticalContent]，此处不调用。 */
    content: @Composable RowScope.() -> Unit = {},
) {
    val navBarBottom = if (trackVertical) {
        0.dp
    } else {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
    BoxWithConstraints(
        modifier = modifier
            .then(if (trackVertical) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
            .padding(bottom = navBarBottom + if (trackVertical) 0.dp else BottomToolbarCapsuleFloatGap)
            .unifiedChromeOcclusion(if (trackVertical) "nav_rail" else "bottom_bar"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val layout = if (trackVertical) {
            landscapeCapsuleLength(maxHeight, slotCount)
        } else {
            computeBottomToolbarCapsuleLayout(maxWidth, slotCount)
        }
        val liquidMode = LiquidGlassDispatch.resolveMode()
        val plate = remember {
            BottomCapsulePlateStore().apply { dragIndex = selectedSlotIndex.toFloat() }
        }
        var islandPressProgress by remember { mutableFloatStateOf(0f) }
        var islandEdgeLightingPunch by remember {
            mutableStateOf<BottomBarEdgeLightingIslandPunch?>(null)
        }
        val chromePolicy = resolveBottomCapsuleBarChromePolicy(
            liquidMode = liquidMode,
            islandMode = islandMode,
            hasHiddenTint = hiddenTintContent != null || verticalHiddenTint != null,
        )
        val showCatalogIsland = chromePolicy.showCatalogIsland
        val capsuleWidthPx = with(LocalDensity.current) { layout.capsuleWidth.toPx() }
        val platePress = if (showCatalogIsland) islandPressProgress else 0f
        SideEffect {
            plate.widthPx = capsuleWidthPx
            plate.pressProgress = platePress
        }
        if (!showCatalogIsland) {
            SideEffect {
                islandEdgeLightingPunch = null
                plate.dragIndex = selectedSlotIndex.toFloat()
            }
        }
        CompositionLocalProvider(
            LocalBottomCapsulePlateStore provides plate,
        ) {
        if (trackVertical) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = LandscapeIslandBottomMargin)
                    .graphicsLayer { clip = false },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (leadingSibling != null) {
                    leadingSibling()
                }
                CompositionLocalProvider(
                    LocalBottomBarEdgeLightingIslandPunch provides islandEdgeLightingPunch,
                ) {
                    UnifiedBottomToolbarCapsuleShell(
                        capsuleWidth = layout.capsuleWidth,
                        pressScaleProgress = if (showCatalogIsland) islandPressProgress else 0f,
                        suppressPanelPressChrome = chromePolicy.suppressPanelPressChrome,
                        trackVertical = true,
                        islandInteractiveHighlight = null,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            content = verticalContent ?: {},
                        )
                        val tintColumn = verticalHiddenTint
                        if (showCatalogIsland && tintColumn != null) {
                            UnifiedBottomCapsuleIslandOverlay(
                                slotCount = slotCount,
                                selectedIndex = selectedSlotIndex,
                                capsuleWidth = layout.capsuleWidth,
                                islandMode = islandMode,
                                hiddenTintContent = {},
                                verticalHiddenTint = tintColumn,
                                trackVertical = true,
                                onSlotActivated = onIslandSlotActivated,
                                slotKeys = islandSlotKeys,
                                onPressProgress = { islandPressProgress = it },
                                onEdgeLightingPunch = { islandEdgeLightingPunch = it },
                            )
                        }
                    }
                }
            }
        } else {
        Row(
            Modifier.align(Alignment.BottomCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        if (leadingSibling != null) {
            leadingSibling()
        }
        CompositionLocalProvider(
            LocalBottomBarEdgeLightingIslandPunch provides islandEdgeLightingPunch,
        ) {
        UnifiedBottomToolbarCapsuleShell(
            capsuleWidth = layout.capsuleWidth,
            pressScaleProgress = if (showCatalogIsland) islandPressProgress else 0f,
            suppressPanelPressChrome = chromePolicy.suppressPanelPressChrome,
            islandInteractiveHighlight = if (showCatalogIsland) islandEdgeLightingPunch else null,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BottomToolbarCapsuleContentHeight)
                    .padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = horizontalArrangement,
                content = content,
            )
            val tintContent = hiddenTintContent
            if (showCatalogIsland && tintContent != null) {
                UnifiedBottomCapsuleIslandOverlay(
                    slotCount = slotCount,
                    selectedIndex = selectedSlotIndex,
                    capsuleWidth = layout.capsuleWidth,
                    islandMode = islandMode,
                    hiddenTintContent = tintContent,
                    onSlotActivated = onIslandSlotActivated,
                    slotKeys = islandSlotKeys,
                    onPressProgress = { islandPressProgress = it },
                    onEdgeLightingPunch = { islandEdgeLightingPunch = it },
                )
            }
        }
        }
        }
        }
        }
    }
}

/** 胶囊底栏等分槽位热区（TAB 项 / 编辑模式操作栏）。激活只走面板 hitTest，勿加子项 clickable（父级 pointerInput 会吃掉手势）。 */
@Composable
fun UnifiedBottomCapsuleBarHitZoneSlot(
    hitZoneKey: Any,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER")
    activateByDirectClick: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.unifiedInteractiveChromePanelHitZone(
            key = hitZoneKey,
            enabled = enabled,
            onActivate = onActivate,
        ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** 胶囊底栏图标 + 文案操作热区（编辑模式全选/删除等）。 */
@Composable
fun RowScope.UnifiedBottomCapsuleBarLabeledHitZoneItem(
    hitZoneKey: Any,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.unifiedInteractiveChromePanelHitZone(
            key = hitZoneKey,
            enabled = enabled,
            onActivate = onActivate,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}
