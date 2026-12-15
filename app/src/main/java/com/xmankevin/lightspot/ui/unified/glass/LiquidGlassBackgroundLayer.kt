package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.ui.unified.hdr.withHdrGlassSampleBackdrops

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowBlockHeightCompact
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.LiquidGlassBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeScrimAlpha
import com.xmankevin.lightspot.ui.unified.drawUnifiedShapeFill
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
/**
 * 液态玻璃统一渲染入口。`FrostedBarBackgroundLayer` 委托给本层。
 *
 * 仅 Kyant Backdrop；无 Backdrop 时**仅 tint**，禁止回落 Haze。
 *
 * 顶栏 [LiquidGlassSolutionCStyle.TopBar]：均匀 blur + 页底色 scrim（无渐进）；
 * 仅上扩绘制（状态栏上沿采样），不下扩、不做 strength mask。
 */
@Composable
internal fun LiquidGlassBackgroundLayer(
    barColor: Color,
    modifier: Modifier = Modifier,
    scrimAlpha: Float? = null,
    blurRadius: Dp = LiquidGlassBlurRadius,
    useTint: Boolean = true,
    shape: Shape = RectangleShape,
    backdrop: Backdrop? = null,
    preferTopBarBackdrop: Boolean = false,
    preferPageContentBackdrop: Boolean = false,
    useFrostedBackdropChain: Boolean = false,
    /** 顶栏 overlay / 宿主 chrome：允许在 InsidePage 标记下仍采 Backdrop。 */
    allowInsidePageSource: Boolean = false,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
    /** 面板背板等：导出给子 chrome 的 LayerBackdrop（glass-on-glass）。 */
    exportedBackdrop: LayerBackdrop? = null,
    /** false 时关闭 lens/色散（如顶栏直角条策略由 style 控制；调用方可显式关闭）。 */
    enableLens: Boolean = true,
    /**
     * 顶栏仅上扩高度（statusBars+blur）。满强度均匀玻璃；0 = 不上扩。
     * 兼容旧参数名；不再表示 progressive 曲线。
     */
    progressiveVisibleTopInset: Dp = 0.dp,
    /** @deprecated 顶栏已取消下扩/渐进；保留参数以免调用方编译断，忽略。 */
    progressiveBottomFade: Dp = 0.dp,
    /**
     * 采页玻璃跟手形变：须走 Kyant layerBlock（采样 inverse），
     * 禁止外层 OuterTransform 包住本层（会拖页内 HDR Surface）。
     */
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    /** 浮层背板被外层缩放包住时传入（见 [OverlayAncestorScaleBackdropEngine]）。 */
    ancestorTransformHost: OverlayAncestorTransformStore? = null,
) {
    @Suppress("UNUSED_PARAMETER")
    val ignoredBottomFade = progressiveBottomFade
    val baseScrim = scrimAlpha ?: frostedChromeScrimAlpha()
    val isTopBar = style == LiquidGlassSolutionCStyle.TopBar
    val topBarBlur = if (isTopBar) FrostedChromeBlurRadius else blurRadius
    val topBarScrim = if (isTopBar && useTint) {
        baseScrim
    } else {
        baseScrim
    }
    val skipNested = LocalSkipNestedGlassSampling.current
    val sanitizedExplicit = if (skipNested && backdrop is SolutionCMaterialBackdrop) {
        backdrop
    } else {
        sanitizeBackdropAgainstSelfSample(backdrop)
    }
    val nestedMaterialFallback = remember(barColor) { SolutionCMaterialBackdrop(barColor) }
    val hdrAugmentedBackdrop = when {
        // skipNested 只禁嵌套 LayerBackdrop，须仍合并 HDR 挖洞槽，否则卡内 HDR 静图角标采空
        skipNested && sanitizedExplicit != null -> withHdrGlassSampleBackdrops(sanitizedExplicit)
        skipNested -> withHdrGlassSampleBackdrops(nestedMaterialFallback)
        sanitizedExplicit != null -> withHdrGlassSampleBackdrops(sanitizedExplicit)
        preferPageContentBackdrop && !LocalInsidePageBackdropSource.current ->
            withHdrGlassSampleBackdrops(
                LocalPageContentBackdrop.current
                    ?: LocalTopBarBackdrop.current
                    ?: resolveShellLiquidGlassBackdrop(),
            )
        preferPageContentBackdrop && LocalInsidePageBackdropSource.current -> {
            val page = LocalPageContentBackdrop.current
            val top = LocalTopBarBackdrop.current
            val safeTop = top?.takeUnless {
                LocalInsideTopBarBackdropSource.current || it === page
            }
            withHdrGlassSampleBackdrops(safeTop)
        }
        else -> resolveLiquidGlassBackdrop(
            preferTopBar = preferTopBarBackdrop,
            useFrostedBackdropChain = useFrostedBackdropChain,
            allowInsidePageSource = allowInsidePageSource || preferTopBarBackdrop,
        )
    }
    val resolvedBackdrop = if (hdrAugmentedBackdrop != null && ancestorTransformHost != null) {
        remember(hdrAugmentedBackdrop, ancestorTransformHost) {
            OverlayAncestorScaleBackdropEngine(hdrAugmentedBackdrop, ancestorTransformHost)
        }
    } else {
        hdrAugmentedBackdrop
    }
    val cBackend = resolveIndependentOverlayBlurBackend(
        pageOrExplicitBackdrop = resolvedBackdrop != null,
    )
    checkIndependentOverlayBlurBackendLegal(
        backend = cBackend,
        pageOrExplicitBackdrop = resolvedBackdrop != null,
    )
    val solutionCScrim = if (isTopBar) {
        topBarScrim
    } else {
        scaleSolutionCScrimAlpha(baseScrim, style)
    }
    if (resolvedBackdrop != null) {
        if (isTopBar) {
            TopBarUniformGlassShell(
                modifier = modifier,
                topExtend = progressiveVisibleTopInset,
            ) {
                BackdropLiquidGlassLayer(
                    backdrop = resolvedBackdrop,
                    barColor = barColor,
                    scrimAlpha = if (useTint) solutionCScrim else 0f,
                    shape = shape,
                    useTint = useTint,
                    style = style,
                    modifier = Modifier.fillMaxSize(),
                    exportedBackdrop = exportedBackdrop,
                    enableLens = enableLens,
                    blurRadiusOverride = topBarBlur,
                    layerBlock = layerBlock,
                )
            }
        } else {
            BackdropLiquidGlassLayer(
                backdrop = resolvedBackdrop,
                barColor = barColor,
                scrimAlpha = solutionCScrim,
                shape = shape,
                useTint = useTint,
                style = style,
                modifier = modifier,
                exportedBackdrop = exportedBackdrop,
                enableLens = enableLens,
                layerBlock = layerBlock,
            )
        }
    } else if (isTopBar) {
        TopBarUniformGlassShell(
            modifier = modifier,
            topExtend = progressiveVisibleTopInset,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (useTint) barColor.copy(alpha = topBarScrim) else Color.Transparent,
                    ),
            )
        }
    } else {
        // 无 Backdrop：仅 tint，禁止回落 Haze
        Box(
            modifier = modifier.then(
                if (useTint && solutionCScrim > 0f) {
                    Modifier
                        .unifiedAntiAliasedClip(shape)
                        .background(barColor.copy(alpha = solutionCScrim))
                } else {
                    Modifier
                },
            ),
        )
    }
}

/**
 * 顶栏均匀玻璃绘制壳：外层占栏槽（不撑内容）；仅上扩绘制高度。
 *
 * **铁律**：外层 [matchParentSize] 时 maxHeight=栏高；内层须先
 * [wrapContentHeight](unbounded=true) 再 [height]，否则上扩被钳死。
 */
@Composable
private fun TopBarUniformGlassShell(
    modifier: Modifier,
    topExtend: Dp,
    content: @Composable () -> Unit,
) {
    if (topExtend <= 0.dp) {
        Box(modifier.graphicsLayer { clip = false }) {
            content()
        }
        return
    }
    val density = LocalDensity.current
    var barHPx by remember { mutableFloatStateOf(0f) }
    val minBarHeightPx = with(density) { TopBarHomeSearchRowBlockHeightCompact.toPx() }
    val effectiveBarHPx = if (barHPx > 1f) barHPx else minBarHeightPx
    val drawHeightDp = with(density) {
        effectiveBarHPx.toDp() + topExtend
    }
    Box(modifier.graphicsLayer { clip = false }) {
        Box(
            Modifier
                .matchParentSize()
                .onSizeChanged { barHPx = it.height.toFloat() },
        )
        if (effectiveBarHPx > 1f) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .wrapContentHeight(unbounded = true, align = Alignment.Top)
                    .height(drawHeightDp)
                    .offset(y = -topExtend)
                    .graphicsLayer { clip = false },
            ) {
                content()
            }
        }
    }
}

@Composable
private fun BackdropLiquidGlassLayer(
    backdrop: Backdrop,
    barColor: Color,
    scrimAlpha: Float,
    shape: Shape,
    useTint: Boolean,
    style: LiquidGlassSolutionCStyle,
    modifier: Modifier,
    exportedBackdrop: LayerBackdrop? = null,
    enableLens: Boolean = true,
    blurRadiusOverride: Dp? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
) {
    val surface: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? =
        if (useTint && scrimAlpha > 0f) {
            { drawUnifiedShapeFill(barColor.copy(alpha = scrimAlpha), shape) }
        } else {
            null
        }
    Box(
        modifier = modifier.liquidGlassBackdropEffect(
            backdrop = backdrop,
            shape = shape,
            barColor = barColor,
            scrimAlpha = scrimAlpha,
            style = style,
            enableLens = enableLens,
            exportedBackdrop = exportedBackdrop,
            blurRadiusOverride = blurRadiusOverride,
            layerBlock = layerBlock,
            onDrawSurface = surface,
        ),
    )
}

/** 顶栏全宽背板：直角（不再强制底角圆角）。 */
internal val LiquidGlassBarShape: Shape = RectangleShape
