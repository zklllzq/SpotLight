package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.abs

import com.xmankevin.lightspot.ui.unified.chrome.BottomBarEdgeLightingIslandPunch
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromePanelHitRegistry
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromePreviewedHitKey
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedBottomCapsuleIslandChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedInteractiveChromePreviewHaptic
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.glass.CatalogBottomIslandPressedScale
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.catalogBottomIslandVisualScale
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidContainerColor
import com.xmankevin.lightspot.ui.unified.glass.resolveLiquidGlassBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidBottomIsland
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidBottomTabsHiddenLayer
import com.xmankevin.lightspot.ui.unified.glass.OverlayAncestorScaleBackdropEngine
import com.xmankevin.lightspot.ui.unified.glass.OverlayAncestorTransformStore

/**
 * 底栏选中岛相对外条的模式。
 * [PressOnly] 仅保留枚举兼容，[resolveBottomCapsuleBarChromePolicy] 与 overlay 均不出岛，
 * 避免编辑栏再误接 Catalog 滑块。
 */
enum class BottomCapsuleIslandMode {
    None,
    Persistent,
    PressOnly,
}

val BottomCapsuleIslandHeight = 56.dp
internal val BottomCapsuleIslandInset = 4.dp

/** Catalog LiquidBottomTabs 松手吸附：spring(dampingRatio=1, stiffness=1000)。 */
internal val CatalogBottomIslandSettleSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 1000f,
    visibilityThreshold = 0.001f,
)

/** Catalog LiquidBottomTabs 越界回弹：spring(1, 300, 0.5)。 */
internal val CatalogBottomIslandOverscrollSettleSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 300f,
    visibilityThreshold = 0.5f,
)

internal class BottomCapsuleIslandDragSession {
    var layout: LayoutCoordinates? = null
    var startDragIndex: Float = 0f
    var startFingerX: Float = 0f
    var lastFingerX: Float = 0f
    var hasAnchor: Boolean = false
}

private val IslandShape = RoundedCornerShape(BottomCapsuleIslandHeight / 2)

/**
 * Catalog [LiquidBottomTabs] 三层：隐藏染色行录进 tabsBackdrop；
 * 岛 `Combined(页面, tabsBackdrop)` + `layerBlock` 78/56 缩放。禁止把可见底板 exported 进 Combined。
 */
@Composable
internal fun UnifiedBottomCapsuleIslandOverlay(
    slotCount: Int,
    selectedIndex: Int,
    capsuleWidth: Dp,
        islandMode: BottomCapsuleIslandMode,
    hiddenTintContent: @Composable RowScope.() -> Unit,
    verticalHiddenTint: (@Composable ColumnScope.() -> Unit)? = null,
    trackVertical: Boolean = false,
    onSlotActivated: (Int) -> Unit = {},
    slotKeys: List<Any> = emptyList(),
    onPressProgress: (Float) -> Unit = {},
    onPanelOffsetPx: (Float) -> Unit = {},
    onEdgeLightingPunch: (BottomBarEdgeLightingIslandPunch?) -> Unit = {},
) {
    if (slotCount <= 0) return
    val count = slotCount.coerceAtLeast(1)
    val previewed = LocalUnifiedInteractiveChromePreviewedHitKey.current
    val previewIndex = slotKeys.indexOf(previewed).takeIf { it >= 0 }
    val index = (previewIndex ?: selectedIndex).coerceIn(0, count - 1)
    val visible = when (islandMode) {
        BottomCapsuleIslandMode.None -> false
        BottomCapsuleIslandMode.Persistent -> true
        BottomCapsuleIslandMode.PressOnly -> false
    }
    val tabsBackdrop = rememberLayerBackdrop()
    val ancestorTransformHost = remember { OverlayAncestorTransformStore() }
    val resolvedPageBackdrop = resolveLiquidGlassBackdrop()
    // 外条按压整条缩放包住岛：页采样须乘回外层缩放的逆，否则页内 HDR Surface 跟着缩放位移露黑。
    // tabsBackdrop 与岛同在外条缩放内，Kyant 换算已对齐，不另包。
    val pageBackdrop = resolvedPageBackdrop?.let { base ->
        remember(base, ancestorTransformHost) {
            OverlayAncestorScaleBackdropEngine(base, ancestorTransformHost)
        }
    }
    val mode = LiquidGlassDispatch.resolveMode()
    val density = LocalDensity.current
    val context = LocalContext.current
    val hitRegistry = LocalUnifiedInteractiveChromePanelHitRegistry.current
    val scope = rememberCoroutineScope()
    val onActivated by rememberUpdatedState(onSlotActivated)
    val slotWidth = (capsuleWidth - BottomCapsuleIslandInset * 2) / count
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val insetPx = with(density) { BottomCapsuleIslandInset.toPx() }
    val lightTheme = !isSystemInDarkTheme()
    val containerColor = catalogLiquidContainerColor()
    val accent = adaptiveTabSelectedColor()
    var lastSnapIndex by remember { mutableIntStateOf(index) }
    val useCatalogIsland =
        islandMode == BottomCapsuleIslandMode.Persistent &&
            mode == LiquidGlassRenderMode.SolutionC &&
            pageBackdrop != null
    val chromeState = rememberUnifiedInteractiveChromeState()
    var dragIndex by remember { mutableFloatStateOf(index.toFloat()) }
    var overscrollPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val overscrollMaxPx = with(density) { CatalogBottomIslandOverscrollMax.toPx() }
    val animation = remember(scope, count, useCatalogIsland) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = index.toFloat(),
            valueRange = 0f..(count - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = CatalogBottomIslandPressedScale.takeIf { useCatalogIsland } ?: 1f,
            onDragStarted = { position ->
                isDragging = true
                overscrollPx = 0f
                chromeState.scaleState.isPressed = true
                val size = chromeState.contentSizePx
                if (size.width > 0 && size.height > 0) {
                    chromeState.updateTouchNormalized(
                        bottomCapsuleIslandGlowNormalized(position, size),
                        clampToUnit = false,
                    )
                    chromeState.syncGlowCenterToTouch()
                }
            },
            onDragStopped = {
                isDragging = false
                chromeState.scaleState.isPressed = false
                chromeState.triggerReleaseRipple()
                val snapped = dragIndex.fastRoundToInt().coerceIn(0, count - 1)
                lastSnapIndex = snapped
                hitRegistry?.previewedKey = null
                val start = dragIndex
                val settleVelocity = velocity
                val overscrollStart = overscrollPx
                scope.launch {
                    Animatable(start).animateTo(
                        targetValue = snapped.toFloat(),
                        animationSpec = CatalogBottomIslandSettleSpring,
                        initialVelocity = settleVelocity,
                    ) {
                        dragIndex = value
                    }
                }
                if (overscrollStart != 0f) {
                    scope.launch {
                        Animatable(overscrollStart).animateTo(
                            targetValue = 0f,
                            animationSpec = CatalogBottomIslandOverscrollSettleSpring,
                        ) {
                            overscrollPx = value
                        }
                    }
                } else {
                    overscrollPx = 0f
                }
                animateToValue(snapped.toFloat())
                onActivated(snapped)
            },
            onDrag = { _, _ ->
                // 跟手改走窗口坐标，见 [bottomCapsuleIslandFollowFingerPointer]。
            },
        )
    }
    val dragSession = remember { BottomCapsuleIslandDragSession() }
    val followFingerModifier = Modifier.bottomCapsuleIslandFollowFingerPointer(
        animation = animation,
        session = dragSession,
        slotWidthPx = slotWidthPx,
        maxIndex = (count - 1).toFloat(),
        currentDragIndex = { dragIndex },
        trackVertical = trackVertical,
        onFollow = { follow, fingerDeltaX, localPosition ->
            dragIndex = follow.dragIndex
            overscrollPx = follow.overscrollPx
            animation.snapToValue(dragIndex)
            if (follow.overscrollPx != 0f && slotWidthPx > 0f) {
                animation.sampleDragDelta(fingerDeltaX / slotWidthPx)
            }
            val snapped = dragIndex.fastRoundToInt().coerceIn(0, count - 1)
            if (snapped != lastSnapIndex) {
                lastSnapIndex = snapped
                hitRegistry?.previewedKey = "bottom_tab_$snapped"
                performUnifiedInteractiveChromePreviewHaptic(context)
            }
            val size = chromeState.contentSizePx
            if (size.width > 0 && size.height > 0) {
                chromeState.updateTouchNormalized(
                    bottomCapsuleIslandGlowNormalized(localPosition, size),
                    clampToUnit = false,
                )
                chromeState.syncGlowCenterToTouch()
            }
        },
    )
    val pressProgress = animation.pressProgress
    val overscrollTranslationPx = catalogBottomIslandOverscrollTranslationPx(
        overscrollPx = overscrollPx,
        rangePx = slotWidthPx,
        maxTranslationPx = overscrollMaxPx,
    )
    val islandHeightPx = with(density) { BottomCapsuleIslandHeight.toPx() }
    val visualScale = catalogBottomIslandVisualScale(animation)
    val plate = LocalBottomCapsulePlateStore.current
    SideEffect {
        plate.dragIndex = dragIndex
        onPressProgress(pressProgress)
        onPanelOffsetPx(0f)
        onEdgeLightingPunch(
            if (visible && useCatalogIsland) {
                BottomBarEdgeLightingIslandPunch(
                    leftPx = insetPx + slotWidthPx * dragIndex + overscrollTranslationPx,
                    widthPx = slotWidthPx,
                    heightPx = islandHeightPx,
                    scaleX = visualScale.scaleX,
                    scaleY = visualScale.scaleY,
                    pressProgress = pressProgress,
                )
            } else {
                null
            },
        )
    }
    val combinedBackdrop = rememberCombinedBackdrop(
        pageBackdrop ?: tabsBackdrop,
        tabsBackdrop,
    )
    LaunchedEffect(selectedIndex) {
        val target = selectedIndex.coerceIn(0, count - 1)
        if (isDragging) return@LaunchedEffect
        if (lastSnapIndex == target) return@LaunchedEffect
        lastSnapIndex = target
        if (abs(dragIndex - target.toFloat()) < 0.01f) return@LaunchedEffect
        val start = dragIndex
        launch {
            Animatable(start).animateTo(
                targetValue = target.toFloat(),
                animationSpec = CatalogBottomIslandSettleSpring,
            ) {
                dragIndex = value
            }
        }
        animation.animateToValue(target.toFloat())
    }

    Box(
        Modifier
            .then(
                if (trackVertical) {
                    Modifier.width(BottomToolbarCapsuleContentHeight).height(capsuleWidth)
                } else {
                    Modifier.fillMaxWidth().height(BottomToolbarCapsuleContentHeight)
                },
            )
            .graphicsLayer { clip = false }
            .onPlaced { ancestorTransformHost.coordinates = it },
    ) {
        val hiddenTintLayer = Modifier
            .align(Alignment.Center)
            .clearAndSetSemantics { }
            .alpha(0f)
            .layerBackdrop(tabsBackdrop)
            .then(
                if (pageBackdrop != null && mode == LiquidGlassRenderMode.SolutionC) {
                    Modifier.catalogLiquidBottomTabsHiddenLayer(
                        backdrop = pageBackdrop,
                        animation = animation,
                        shape = IslandShape,
                        containerColor = containerColor,
                    )
                } else {
                    Modifier
                },
            )
        if (trackVertical) {
            Column(
                hiddenTintLayer
                    .width(BottomCapsuleIslandHeight)
                    .fillMaxHeight()
                    .padding(vertical = BottomCapsuleIslandInset)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accent)),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = verticalHiddenTint ?: {},
            )
        } else {
            Row(
                hiddenTintLayer
                    .fillMaxWidth()
                    .height(BottomCapsuleIslandHeight)
                    .padding(horizontal = BottomCapsuleIslandInset)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accent)),
                verticalAlignment = Alignment.CenterVertically,
                content = hiddenTintContent,
            )
        }
        if (visible) {
            val islandChromeTuning = UnifiedBottomCapsuleIslandChromeTuning.copy(
                confineGlowToHostShape = false,
                suppressPressTransform = useCatalogIsland,
                pressGlow = true,
                edgeLighting = false,
            )
            val alongPx = insetPx + slotWidthPx * dragIndex + overscrollTranslationPx
            val islandModifier = Modifier
                .align(if (trackVertical) Alignment.TopCenter else Alignment.CenterStart)
                .onSizeChanged { chromeState.updateContentSize(it) }
                .graphicsLayer {
                    if (trackVertical) translationY = alongPx else translationX = alongPx
                    clip = false
                }
            val islandSize = if (trackVertical) {
                Modifier.width(BottomCapsuleIslandHeight).height(slotWidth)
            } else {
                Modifier.width(slotWidth).height(BottomCapsuleIslandHeight)
            }
            if (useCatalogIsland) {
                UnifiedInteractiveChromeHost(
                    profile = UnifiedInteractiveChromeProfile.CapsuleButton,
                    enabled = true,
                    onClick = {},
                    modifier = islandModifier
                        .then(islandSize)
                        .catalogLiquidBottomIsland(
                            backdrop = combinedBackdrop,
                            animation = animation,
                            shape = IslandShape,
                            lightTheme = lightTheme,
                        ),
                    shape = IslandShape,
                    transformEnabled = false,
                    tuning = islandChromeTuning,
                    state = chromeState,
                    touchModifier = followFingerModifier,
                ) {
                    Box(Modifier.fillMaxSize())
                }
            } else {
                UnifiedInteractiveChromeHost(
                    profile = UnifiedInteractiveChromeProfile.CapsuleButton,
                    enabled = true,
                    onClick = {},
                    modifier = islandModifier
                        .padding(vertical = if (trackVertical) 0.dp else BottomCapsuleIslandInset)
                        .then(islandSize),
                    shape = IslandShape,
                    tuning = islandChromeTuning,
                    state = chromeState,
                    touchModifier = followFingerModifier,
                ) {
                    FrostedBarBackgroundLayer(
                        barColor = frostedChromeBarColor(),
                        modifier = Modifier.fillMaxSize(),
                        shape = IslandShape,
                        style = LiquidGlassSolutionCStyle.CompactChrome,
                        ancestorTransformHost = ancestorTransformHost,
                    )
                }
            }
        }
    }
}
