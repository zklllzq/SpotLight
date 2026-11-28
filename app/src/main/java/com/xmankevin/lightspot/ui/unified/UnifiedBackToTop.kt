package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import android.util.Log
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity

import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeKeyBackToTop
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromePortal
import com.xmankevin.lightspot.ui.unified.chrome.LocalBackToTopSuppressed
import com.xmankevin.lightspot.ui.unified.chrome.LocalFloatingChromePortalEnabled
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeActive
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCapsuleButtonShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePressGlow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTouchOverlay
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeScreenSizePx
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonUsesEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.resolveBottomToolbarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassChromeEnabled
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromeDeform
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromePressScale
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
import com.xmankevin.lightspot.ui.unified.chrome.unifiedCircleSoftShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeElevatedLayer
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
internal val DefaultBackToTopBottomPadding = 80.dp

/**
 * 统一"回到顶部"按钮 —— LazyListState 版本。
 * 出现逻辑：上划距离超过半屏后出现。
 * @param firstItemScrollOffsetPx 列表有 contentPadding 时，希望首项距离视口顶部的像素偏移（如 16.dp），
 *        传 0 表示首项顶对齐视口顶部。
 */
@Composable
fun UnifiedBackToTop(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = DefaultBackToTopBottomPadding,
    firstItemScrollOffsetPx: Int = 0,
    onShowToolbar: (() -> Unit)? = null,
    onBackToTopScrollInProgressChange: ((Boolean) -> Unit)? = null,
    /**
     * 文章页等长文场景：一次 [scrollToItem] 到顶，避免分帧 scrollBy 偏移。
     */
    useInstantScrollToTop: Boolean = false,
    /** instant 模式下回顶结束后额外抑制列表动效时长（ms）。 */
    instantScrollCooldownMs: Long = 320L,
    /**
     * 回顶滚动动画结束后、清除 programmatic 标记前额外等待（ms）。
     * 用于保留 [animateScrollToTopUnified] 滚动动效，同时抑制正文块收尾 [animateItem] 位移动画。
     */
    postScrollMotionSuppressMs: Long = 0L,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景玻璃采不到 SurfaceView）。 */
    containerColor: Color? = null,
    cliId: String? = null,
    /** 列表身份（普通资讯 / AI 分流 / 搜索）。切换时丢弃记过的 item 高度。 */
    itemSizeLedgerKey: Any = Unit,
) {
    val scope = rememberCoroutineScope()
    val firstItemSizePx = remember(listState, itemSizeLedgerKey) { intArrayOf(0) }
    val itemSizeLedger = remember(listState, itemSizeLedgerKey) { LazyListBackToTopSizeLedger() }
    val rememberedViewportPx = remember(listState, itemSizeLedgerKey) { intArrayOf(0) }
    val visible by remember(listState, itemSizeLedgerKey) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            itemSizeLedger.recordVisible(layoutInfo)
            layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }?.size?.takeIf { it > 0 }?.let {
                firstItemSizePx[0] = it
            }
            val measuredViewport = layoutInfo.viewportSize.height.coerceAtLeast(
                (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(0),
            )
            if (measuredViewport > 0) rememberedViewportPx[0] = measuredViewport
            val viewport = if (measuredViewport > 0) measuredViewport else rememberedViewportPx[0]
            shouldShowBackToTopForLazyList(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                viewportHeightPx = viewport,
                layoutInfo = layoutInfo,
            )
        }
    }
    BackToTopContainer(
        visible = visible,
        bottomPadding = bottomPadding,
        modifier = modifier,
        containerColor = containerColor,
        cliId = cliId,
        onClick = {
            scope.launch {
                BackToTopScrollGuard.setInProgress(true)
                onBackToTopScrollInProgressChange?.invoke(true)
                try {
                    // Lite 标志必须先落到 CompositionLocal，再 scrollToItem(近顶)。
                    // 同协程立刻 preJump 时近顶卡仍按完整方案 C 进树，就是「跳到 idx=8」那一帧 66–124ms。
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                    withFrameNanos { }
                    val plan = buildBackToTopScrollPlan(
                        firstVisibleItemIndex = listState.firstVisibleItemIndex,
                        firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                        targetItemScrollOffsetPx = firstItemScrollOffsetPx
                    )
                    plan.preJumpIndex?.let { preJumpIndex ->
                        listState.scrollToItem(preJumpIndex, plan.preJumpScrollOffsetPx)
                    }
                    if (UnifiedHostHookStore.debugDiagnostics) {
                        Log.d(
                            "BackToTopDebug",
                            "start index=${listState.firstVisibleItemIndex} " +
                                "offset=${listState.firstVisibleItemScrollOffset} " +
                                "viewport=${listState.layoutInfo.viewportStartOffset} " +
                                "target=${plan.targetScrollOffsetPx} instant=$useInstantScrollToTop",
                        )
                    }
                    if (useInstantScrollToTop) {
                        listState.scrollToItem(0, plan.targetScrollOffsetPx)
                    } else {
                        listState.animateScrollToTopUnified(
                            targetScrollOffsetPx = plan.targetScrollOffsetPx,
                            firstItemSizePx = firstItemSizePx[0],
                            recordedItemSizePx = itemSizeLedger::sizePx,
                        )
                    }
                    if (UnifiedHostHookStore.debugDiagnostics) {
                        Log.d(
                            "BackToTopDebug",
                            "end index=${listState.firstVisibleItemIndex} " +
                                "offset=${listState.firstVisibleItemScrollOffset} " +
                                "viewport=${listState.layoutInfo.viewportStartOffset}",
                        )
                    }
                } finally {
                    val motionSuppressMs = when {
                        postScrollMotionSuppressMs > 0L -> postScrollMotionSuppressMs
                        useInstantScrollToTop -> instantScrollCooldownMs
                        else -> 0L
                    }
                    if (motionSuppressMs > 0L) {
                        kotlinx.coroutines.delay(motionSuppressMs)
                    }
                    onBackToTopScrollInProgressChange?.invoke(false)
                    BackToTopScrollGuard.setInProgress(false)
                    onShowToolbar?.invoke()
                }
            }
        }
    )
}

@Composable
fun rememberScrollStateScrolledPx(scroll: ScrollState): Int {
    return remember(scroll) { derivedStateOf { scroll.value } }.value
}

/**
 * 统一"回到顶部"按钮 —— 基于像素滚动距离的版本（适用于 WebView 等）。
 */
@Composable
fun UnifiedBackToTop(
    scrolledPx: Int,
    viewportHeight: Int,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = DefaultBackToTopBottomPadding,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景玻璃采不到 SurfaceView）。 */
    containerColor: Color? = null,
    cliId: String? = null,
    onClick: () -> Unit
) {
    val visible by remember(scrolledPx, viewportHeight) {
        derivedStateOf {
            viewportHeight > 0 && scrolledPx > viewportHeight / 2
        }
    }
    BackToTopContainer(
        visible = visible,
        bottomPadding = bottomPadding,
        modifier = modifier,
        containerColor = containerColor,
        cliId = cliId,
        onClick = onClick
    )
}

/**
 * 回到顶部：登记到最近 [LayerBackdropFloatingChromeHost]（AdaptiveScaffold /
 * PortraitForegroundPageCaptureHost 的 layerBackdrop **外**）。
 * 未选中 TAB 须 [LocalLayerBackdropFloatingChromeActive]=false。
 *
 * 整钮形变：采页玻璃走 Kyant **layerBlock**（LayerBackdrop inverse，页内 HDR 不跟手）；
 * 阴影/光晕/图标用**同源** graphicsLayer。禁止 OuterTransform 包住 preferPageContent 玻璃。
 */
@Composable
internal fun BackToTopContainer(
    visible: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    /** null = frosted chrome 玻璃背景；显式传入则 solid 底色（HDR 局部渲染场景玻璃采不到 SurfaceView）。 */
    containerColor: Color? = null,
    cliId: String? = null,
    onClick: () -> Unit
) {
    if (LocalBackToTopSuppressed.current) return
    // 仅「被 overlay 盖住的」子树为 true。L3 overlay 页与横屏左栏父级须 provides false，
    // 否则 HDR 验证等前台页会把自己的回顶关掉。
    if (com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive.current) return
    val chromeActive = LocalLayerBackdropFloatingChromeActive.current
    if (!chromeActive) return
    val portalEnabled = LocalFloatingChromePortalEnabled.current
    // portal 时 body 在 Host 里组合：会变的值必须读 State，Host 才会订阅到；闭包捕获的值传不过去。
    val visibleState = rememberUpdatedState(visible)
    val onClickState = rememberUpdatedState(onClick)
    val body: @Composable () -> Unit = {
        Column(
            modifier = modifier.padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = visibleState.value,
                enter = fadeIn(tween(BackToTopVisibilityDurationMs, easing = FastOutSlowInEasing)) +
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(BackToTopVisibilityDurationMs, easing = FastOutSlowInEasing),
                    ),
                exit = fadeOut(tween(BackToTopVisibilityDurationMs, easing = FastOutSlowInEasing)) +
                    slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(BackToTopVisibilityDurationMs, easing = FastOutSlowInEasing),
                    ),
            ) {
                BackToTopCircleButton(
                    onClick = { onClickState.value() },
                    containerColor = containerColor,
                    cliId = cliId,
                )
            }
        }
    }
    if (portalEnabled) {
        LayerBackdropFloatingChromePortal(overlayKey = LayerBackdropFloatingChromeKeyBackToTop) {
            body()
        }
    } else {
        body()
    }
}

/**
 * 回顶圆钮：整钮（玻璃+阴影+光晕+图标）跟手。
 * 玻璃 = Kyant layerBlock；阴影在形变 graphicsLayer 内（禁原位残影）。
 * 阴影须 [unifiedCircleSoftShadow]：横屏亮色半透明玻璃下 platform `shadow(clip=true)` 会内切八边形。
 */
@Composable
internal fun BackToTopCircleButton(
    onClick: () -> Unit,
    containerColor: Color? = null,
    cliId: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val visualSize = 40.dp
    val hitSize = UnifiedCircleButtonHitSize
    val iconSize = 24.dp
    val circleShape = RoundedCornerShape(visualSize / 2)
    val useFrostedChrome =
        containerColor == null && unifiedLiquidGlassChromeEnabled()
    val resolvedContainerColor = containerColor ?: scheme.surface
    val resolvedBorderColor = unifiedInteractiveChromeBorderColor()
    val resolvedIconTint = IconScaffolding.toolbarIconTint()
    val pressState = rememberUnifiedInteractiveChromeState()
    val circleSpec = UnifiedInteractiveChromeProfile.CircleButton.resolveSpec()
    val showEdgeLighting = unifiedButtonUsesEdgeLightingOverlay(
        useGradientCardFrosted = false,
        useFrostedChrome = useFrostedChrome,
        onHostSurface = false,
        containerColor = containerColor,
    )
    val screenSizePx = rememberUnifiedInteractiveChromeScreenSizePx()
    val density = LocalDensity.current
    val fallbackVisualPx = with(density) {
        IntSize(visualSize.roundToPx(), visualSize.roundToPx())
    }
    val fallbackHitPx = with(density) {
        IntSize(hitSize.roundToPx(), hitSize.roundToPx())
    }
    var visualSizePx by remember { mutableStateOf(IntSize.Zero) }
    var hitSizePx by remember { mutableStateOf(IntSize.Zero) }
    pressState.AnimateInteractiveChromePressScale(
        enabled = true,
        pressedScaleMin = circleSpec.pressedScaleMin,
        pressedScaleMax = circleSpec.pressedScaleMax,
    )
    pressState.AnimateInteractiveChromeDeform(enabled = true)
    val deformLayerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = remember(pressState) {
        {
            val scale = pressState.currentAnimatedPressScale
            val deform = pressState.currentAnimatedDeform
            translationX = deform.translationX
            translationY = deform.translationY
            scaleX = scale * deform.scaleX
            scaleY = scale * deform.scaleY
        }
    }
    val glassLayerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = remember(deformLayerBlock, circleShape) {
        {
            deformLayerBlock()
            // 只有玻璃层裁成圆：Kyant 采样块是外切正方形，不裁会在 HDR 图上露出方底。
            // 阴影画在圆外，阴影层不得裁。
            this.shape = circleShape
            clip = true
        }
    }
    val elevate = pressState.shouldElevate
    Box(
        modifier = Modifier
            .size(hitSize)
            .onSizeChanged { hitSizePx = it }
            .unifiedHitIf(cliId)
            .unifiedInteractiveChromeElevatedLayer(elevate),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .onSizeChanged { visualSizePx = it },
            contentAlignment = Alignment.Center,
        ) {
            if (useFrostedChrome) {
                FrostedBarBackgroundLayer(
                    barColor = frostedChromeBarColor(),
                    modifier = Modifier.matchParentSize(),
                    scrimAlpha = resolvedFrostedButtonScrimAlpha(),
                    shape = circleShape,
                    preferPageContentBackdrop = true,
                    allowInsidePageSource = false,
                    style = LiquidGlassSolutionCStyle.LiquidButton,
                    backdrop = resolveBottomToolbarBackdrop(),
                    layerBlock = glassLayerBlock,
                )
            } else {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer(deformLayerBlock)
                        .unifiedAntiAliasedClip(circleShape)
                        .background(resolvedContainerColor, circleShape),
                )
            }
            // 阴影+光晕+图标：同源 graphicsLayer；阴影不得留在形变层外
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer(deformLayerBlock)
                    .unifiedCircleSoftShadow(
                        elevation = UnifiedCapsuleButtonShadowElevation,
                    )
                    .unifiedAntiAliasedClipAndBorder(
                        circleShape,
                        UnifiedButtonBorderWidth,
                        resolvedBorderColor,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (showEdgeLighting) {
                    UnifiedButtonEdgeLightingOverlay(
                        shape = circleShape,
                        onGradientChrome = false,
                    )
                }
                UnifiedInteractiveChromePressGlow(
                    state = pressState,
                    shape = circleShape,
                    circularGlow = true,
                    pivotEnabled = false,
                )
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "回到顶部",
                    modifier = Modifier.size(iconSize),
                    tint = resolvedIconTint,
                )
            }
        }
        UnifiedInteractiveChromeTouchOverlay(
            state = pressState,
            spec = circleSpec,
            enabled = true,
            onClick = onClick,
            contentSize = {
                if (visualSizePx.width > 0) visualSizePx else fallbackVisualPx
            },
            screenSizePx = { screenSizePx },
            contentOriginInGesture = {
                val hit = if (hitSizePx.width > 0) hitSizePx else fallbackHitPx
                val visual = if (visualSizePx.width > 0) visualSizePx else fallbackVisualPx
                Offset(
                    x = (hit.width - visual.width) / 2f,
                    y = (hit.height - visual.height) / 2f,
                )
            },
        )
    }
}
