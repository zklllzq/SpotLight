package com.xmankevin.lightspot.ui.unified.glass
import com.xmankevin.lightspot.ui.unified.UnifiedHostHookStore
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.theme.cardPanelBackground
import com.xmankevin.lightspot.ui.theme.contentAreaBackground

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.NestedSkipGlassStrongThemeScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.OverlayChromeStrokeTier
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogChromeBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogEdgeLightingBandHeight
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedDialogEdgeLightingStrength
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuChromeBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuEdgeLightingBandHeight
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuEdgeLightingStrength
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedDialogChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedMenuChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedOverlayChromeScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedOverlaySurfaceScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedChromeFloatingShadow
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedBorder
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClipAndBorder
/**
 * 弹窗 / 面板内容区：标记 overlay chrome host。
 *
 * 不再注入 [LocalOverlayBackdrop] 嵌套采样源。背板仍采页源；
 * 内层标签/输入框/按钮走方案 C 材质、不 live 采样。
 */
@Composable
internal fun UnifiedOverlayChromeScope(
    modifier: Modifier = Modifier,
    glassStyle: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Dialog,
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(
        LocalOverlayChromeHost provides true,
        LocalOverlayGlassStyle provides glassStyle,
        LocalTopBarBackdrop provides null,
        LocalSkipNestedGlassSampling provides true,
    ) {
        Box(modifier = modifier) {
            content()
        }
    }
}

/**
 * 独立 VRI 浮层背板（Dialog / ModalBottomSheet）：
 * 毛玻璃由窗口 [FLAG_BLUR_BEHIND] + 半透明 tint 呈现（无 Backdrop 时）。
 */
@Composable
internal fun UnifiedWindowFrostedOverlayBackground(
    modifier: Modifier = Modifier,
    shape: Shape,
    scrimAlpha: Float? = null,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
) {
    unifiedLiquidGlassPipelineActive()
    val resolvedBorder = borderColor ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val tintColor = if (LocalOverlayChromeHost.current) {
        unifiedOverlayContainerColor()
    } else {
        val baseColor = unifiedOverlayContainerColor()
        val alpha = scrimAlpha ?: unifiedOverlaySurfaceScrimAlpha()
        baseColor.copy(alpha = alpha)
    }
    Box(
        modifier = modifier
            .unifiedAntiAliasedClipAndBorder(shape, borderWidth, resolvedBorder),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(tintColor),
        )
    }
}

internal fun LiquidGlassSolutionCStyle.usesUnifiedOverlayChromeStroke(): Boolean =
    this == LiquidGlassSolutionCStyle.Dialog ||
        this == LiquidGlassSolutionCStyle.Panel ||
        this == LiquidGlassSolutionCStyle.Menu

/** 弹窗 / 面板背板：与顶栏统一按钮同源描边 + 内部顶/底缘光（弹窗档）。 */
@Composable
internal fun BoxScope.UnifiedOverlayDialogChromeOverlays(shape: Shape) {
    UnifiedOverlayChromeOverlays(shape, OverlayChromeStrokeTier.Dialog)
}

/**
 * 浮层背板描边 + 内部缘光。
 * [OverlayChromeStrokeTier.Dialog]：弹窗与统一面板同一套。
 * [OverlayChromeStrokeTier.Menu]：同一套，档位介于按钮与弹窗之间。
 */
@Composable
internal fun BoxScope.UnifiedOverlayChromeOverlays(
    shape: Shape,
    tier: OverlayChromeStrokeTier,
) {
    val strength = when (tier) {
        OverlayChromeStrokeTier.Dialog -> UnifiedDialogEdgeLightingStrength
        OverlayChromeStrokeTier.Menu -> UnifiedMenuEdgeLightingStrength
    }
    val bandHeight = when (tier) {
        OverlayChromeStrokeTier.Dialog -> UnifiedDialogEdgeLightingBandHeight
        OverlayChromeStrokeTier.Menu -> UnifiedMenuEdgeLightingBandHeight
    }
    val borderWidth = when (tier) {
        OverlayChromeStrokeTier.Dialog -> UnifiedDialogChromeBorderWidth
        OverlayChromeStrokeTier.Menu -> UnifiedMenuChromeBorderWidth
    }
    val borderColor = when (tier) {
        OverlayChromeStrokeTier.Dialog -> unifiedDialogChromeBorderColor()
        OverlayChromeStrokeTier.Menu -> unifiedMenuChromeBorderColor()
    }
    UnifiedButtonEdgeLightingOverlay(
        shape = shape,
        strength = strength,
        bandReferenceHeight = bandHeight,
    )
    Spacer(
        Modifier
            .matchParentSize()
            .unifiedAntiAliasedBorder(borderWidth, borderColor, shape),
    )
}

/**
 * 页面 chrome 按钮/输入框底：有 Backdrop 时用 [UnifiedGlassSurface]，否则 solid。
 */
@Composable
internal fun UnifiedChromeGlassOrSolidBackground(
    modifier: Modifier = Modifier,
    shape: Shape,
    solidColor: Color,
    borderColor: Color,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
    scrimAlpha: Float? = null,
) {
    if (LocalOverlayChromeHost.current) {
        UnifiedChromeGlassBackground(
            modifier = modifier,
            shape = shape,
            barColor = solidColor,
            borderColor = borderColor,
            borderWidth = borderWidth,
            scrimAlpha = scrimAlpha,
            style = LiquidGlassSolutionCStyle.LiquidButton,
        )
        return
    }
    UnifiedChromeGlassBackground(
        modifier = modifier,
        shape = shape,
        barColor = solidColor,
        borderColor = borderColor,
        borderWidth = borderWidth,
        scrimAlpha = scrimAlpha,
        style = LiquidGlassSolutionCStyle.LiquidButton,
    )
}

/**
 * 无 live blur 采样的 frosted tint 底（PodcastTransport / DenseTag / 宿主表面）。
 * 保留 scrim token；按压形变/光晕由外层 [UnifiedInteractiveChrome] 负责。
 */
@Composable
internal fun UnifiedTintOnlyChromeBackground(
    modifier: Modifier = Modifier,
    shape: Shape,
    barColor: Color = frostedChromeBarColor(),
    borderColor: Color,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
    scrimAlpha: Float = unifiedButtonScrimAlpha(),
) {
    Box(
        modifier
            .unifiedAntiAliasedClipAndBorder(shape, borderWidth, borderColor)
            .background(barColor.copy(alpha = scrimAlpha), shape)
            // 方案 C 底栏选中岛同系周缘光：弱白描边，不 live blur。
            .unifiedAntiAliasedBorder(
                CatalogBottomIslandRimWidth,
                Color.White.copy(alpha = CatalogBottomIslandRimColorAlpha * 0.55f),
                shape,
            ),
    )
}

/**
 * 与 [UnifiedTag] `enableTagFrostedBlur` 同源：顶栏 frosted 须走 backdrop 采样链，lens 才有上下缘高光。
 */
@Composable
internal fun unifiedTopBarSelectableFrostedBlurChainEnabled(): Boolean =
    !LocalOverlayChromeHost.current &&
        (LocalOnGradientCard.current ||
            !LocalInsidePageHazeSource.current)

/**
 * 顶栏未选 Large 标签与 frosted 圆形/胶囊按钮**唯一**共用玻璃底：
 * 同一 barColor 系、scrim、描边色/宽、方案 C [LiquidGlassSolutionCStyle.Default]（含 lens 高光）。
 * 禁止按钮再走 [LiquidGlassSolutionCStyle.LiquidButton] 或另起 overlay 描边。
 */
@Composable
internal fun UnifiedTopBarSelectableFrostedChromeBackground(
    modifier: Modifier = Modifier,
    shape: Shape,
    barColor: Color,
    scrimAlpha: Float,
    useBackdropHazeChain: Boolean = false,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
) {
    val resolvedBackdropChain =
        useBackdropHazeChain || unifiedTopBarSelectableFrostedBlurChainEnabled()
    UnifiedChromeGlassBackground(
        modifier = modifier,
        shape = shape,
        barColor = barColor,
        borderColor = unifiedInteractiveChromeBorderColor(),
        borderWidth = UnifiedButtonBorderWidth,
        scrimAlpha = scrimAlpha,
        useBackdropHazeChain = resolvedBackdropChain,
        style = style,
    )
}

/** 顶栏可选中 chrome（胶囊 / Large 标签 / 搜索框）：走液态玻璃。 */
@Composable
internal fun unifiedTopBarSelectableUsesLiquidGlassBackground(): Boolean =
    unifiedLiquidGlassPipelineActive()

/**
 * 顶栏可选中 chrome 底：与 [UnifiedCapsuleButton] 顶栏路径同源（液态 / solid 分派一致）。
 */
@Composable
internal fun UnifiedTopBarSelectableChromeBackgroundLayer(
    shape: Shape,
    modifier: Modifier = Modifier,
    barColor: Color,
    scrimAlpha: Float,
    useBackdropHazeChain: Boolean = false,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
    borderColor: Color = unifiedInteractiveChromeBorderColor(),
) {
    if (unifiedTopBarSelectableUsesLiquidGlassBackground()) {
        UnifiedTopBarSelectableFrostedChromeBackground(
            modifier = modifier,
            shape = shape,
            barColor = barColor,
            scrimAlpha = scrimAlpha,
            useBackdropHazeChain = useBackdropHazeChain,
            style = style,
        )
    } else {
        Box(
            modifier
                .unifiedAntiAliasedClipAndBorder(shape, UnifiedButtonBorderWidth, borderColor)
                .background(barColor.copy(alpha = scrimAlpha), shape),
        )
    }
}

/** 顶栏可选中 chrome 前景：缘光 +（方案 B solid 路径）顶层描边，与胶囊按钮一致。 */
@Composable
internal fun BoxScope.UnifiedTopBarSelectableChromeForeground(
    shape: Shape,
    borderColor: Color = unifiedInteractiveChromeBorderColor(),
    onGradientChrome: Boolean = false,
    /** Large 标签等已有 glass lens 缘光者传 false，避免与 overlay 缘光叠厚。 */
    includeEdgeLighting: Boolean = true,
    edgeLightingBandReferenceHeight: Dp = TopBarHomeSearchRowHeight,
    edgeLightingStrength: Float = 1f,
) {
    if (includeEdgeLighting) {
        UnifiedButtonEdgeLightingOverlay(
            shape = shape,
            onGradientChrome = onGradientChrome,
            bandReferenceHeight = edgeLightingBandReferenceHeight,
            strength = edgeLightingStrength,
        )
    }
    if (!unifiedTopBarSelectableUsesLiquidGlassBackground()) {
        Spacer(
            Modifier
                .matchParentSize()
                .unifiedAntiAliasedBorder(UnifiedButtonBorderWidth, borderColor, shape),
        )
    }
}

/**
 * 页面 chrome 按钮/输入框底：Kyant Backdrop 液态玻璃。
 */
@Composable
internal fun UnifiedChromeGlassBackground(
    modifier: Modifier = Modifier,
    shape: Shape,
    barColor: Color,
    borderColor: Color,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
    scrimAlpha: Float? = null,
    /** true = 浮层背板：页内 TopBar Backdrop 优先。 */
    useBackdropHazeChain: Boolean = false,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
    /** HDR 角标等：在页源外采全页（含 HDR 槽）。嵌套 skip 时忽略。 */
    preferPageContentBackdrop: Boolean = false,
) {
    unifiedLiquidGlassPipelineActive()
    val resolvedScrim = when {
        scrimAlpha != null -> scrimAlpha
        LocalOverlayChromeHost.current -> unifiedOverlayChromeScrimAlpha()
        else -> frostedChromeScrimAlpha()
    }
    val inOverlayChrome = LocalOverlayChromeHost.current
    val skipNested = LocalSkipNestedGlassSampling.current
    val overlayChromeBlurOnly = inOverlayChrome && !skipNested && (
        style == LiquidGlassSolutionCStyle.PanelTag ||
            style == LiquidGlassSolutionCStyle.PanelSelectedTag ||
            style == LiquidGlassSolutionCStyle.CompactChrome
        )
    // 嵌套未选 chrome：材质改中性白/深灰，禁止再用 primaryContainer 把主题色涂实。
    val strongThemeScrim = (scrimAlpha ?: 0f) > NestedSkipGlassStrongThemeScrimAlpha
    val glassBarColor = if (skipNested && !strongThemeScrim) {
        frostedChromeBarColor()
    } else {
        barColor
    }
    val isDark = isSystemInDarkTheme()
    val nestedMaterial = if (skipNested) {
        remember(glassBarColor) { SolutionCMaterialBackdrop(glassBarColor) }
    } else {
        null
    }
    // skipNested 材质底：亮暗切换时须 key 整棵 Kyant 层，否则 drawPlainBackdrop 会卡住旧色，
    // 资讯「在 XXX 打开」等页内胶囊要退出再进才恢复。
    key(if (skipNested) glassBarColor else Color.Unspecified, if (skipNested) isDark else false) {
        Box(
            modifier
                .graphicsLayer {
                    this.shape = shape
                    clip = true
                }
                .unifiedAntiAliasedClipAndBorder(shape, borderWidth, borderColor),
        ) {
            FrostedBarBackgroundLayer(
                barColor = glassBarColor,
                modifier = Modifier.matchParentSize(),
                scrimAlpha = resolvedScrim,
                blurRadius = FrostedChromeBlurRadius,
                shape = shape,
                preferTopBarBackdrop = useBackdropHazeChain,
                preferPageContentBackdrop = preferPageContentBackdrop && !skipNested,
                allowInsidePageSource = !inOverlayChrome,
                style = style,
                enableLens = !overlayChromeBlurOnly,
                backdrop = nestedMaterial ?: sanitizeBackdropAgainstSelfSample(
                    LocalTopBarBackdrop.current?.takeUnless { inOverlayChrome }
                        ?: LocalPageContentBackdrop.current?.takeUnless { inOverlayChrome }
                        ?: resolveShellLiquidGlassBackdrop()?.takeUnless { inOverlayChrome },
                ),
            )
        }
    }
}

/**
 * 液态玻璃管线是否激活（始终方案 C，minSdk 31）。
 */
@Composable
internal fun unifiedLiquidGlassPipelineActive(): Boolean = true

/** @see unifiedLiquidGlassPipelineActive */
@Composable
internal fun unifiedLiquidGlassChromeEnabled(): Boolean = unifiedLiquidGlassPipelineActive()

/** Dialog / Panel / Menu 浮层背板：有 Backdrop 走液态玻璃，无则窗口 tint。 */
@Composable
internal fun UnifiedOverlayGlassBackground(
    shape: Shape,
    modifier: Modifier = Modifier,
    /** 显式 Backdrop（Panel/Menu 在独立 VRI 外捕获后传入）。 */
    chromeBackdrop: com.kyant.backdrop.Backdrop? = null,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Dialog,
    /**
     * 菜单弹出缩放等：须走 Kyant layerBlock（采样 inverse）。
     * 禁止外层 Compose scaleIn / graphicsLayer 包住本层。
     */
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
) {
    unifiedLiquidGlassPipelineActive()
    val resolvedBackdropForC = resolveIndependentOverlayBackdrop(chromeBackdrop, style)
    val overlayBackdrop = resolveOverlayGlassBackdropInput(resolvedBackdropForC)
        as? com.kyant.backdrop.Backdrop
    val blurBackend = resolveIndependentOverlayBlurBackend(
        pageOrExplicitBackdrop = resolvedBackdropForC != null,
    )
    checkIndependentOverlayBlurBackendLegal(
        backend = blurBackend,
        pageOrExplicitBackdrop = resolvedBackdropForC != null,
    )
    if (UnifiedHostHookStore.debugDiagnostics) {
        android.util.Log.d(
            "UniDialogFix",
            "UnifiedOverlayGlassBackground: " +
                "blurBackend=$blurBackend " +
                "overlayChromeHost=${LocalOverlayChromeHost.current} " +
                "style=$style",
        )
    }
    val overlayChromeStroke = style.usesUnifiedOverlayChromeStroke()
    val overlayBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    if (blurBackend == IndependentOverlayBlurBackend.TintOnly) {
        UnifiedWindowFrostedOverlayBackground(
            modifier = modifier.then(
                if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier
            ),
            shape = shape,
            borderColor = if (overlayChromeStroke) Color.Transparent else overlayBorderColor,
            borderWidth = if (overlayChromeStroke) 0.dp else 1.dp,
        )
        return
    }
    val barColor = unifiedOverlayContainerColor()
    val scrimAlpha = when (style) {
        LiquidGlassSolutionCStyle.Menu -> frostedChromeScrimAlpha()
        else -> unifiedOverlaySurfaceScrimAlpha()
    }
    val useTint = style == LiquidGlassSolutionCStyle.Panel ||
        style == LiquidGlassSolutionCStyle.Dialog ||
        style == LiquidGlassSolutionCStyle.Menu
    val ancestorTransformHost = remember { OverlayAncestorTransformStore() }
    Box(
        modifier = if (overlayChromeStroke) {
            modifier.unifiedAntiAliasedClip(shape)
        } else {
            modifier.unifiedAntiAliasedClipAndBorder(shape, 1.dp, overlayBorderColor)
        }.onPlaced { ancestorTransformHost.coordinates = it },
    ) {
        CompositionLocalProvider(LocalSkipNestedGlassSampling provides false) {
            LiquidGlassBackgroundLayer(
                barColor = barColor,
                scrimAlpha = scrimAlpha,
                modifier = Modifier.matchParentSize(),
                useTint = useTint,
                shape = shape,
                backdrop = overlayBackdrop,
                style = style,
                exportedBackdrop = null,
                layerBlock = layerBlock,
                ancestorTransformHost = ancestorTransformHost,
            )
        }
    }
}

/**
 * Dialog / Menu 浮层容器：背板走 [UnifiedOverlayGlassBackground]。
 *
 * - Dialog/Panel：背板采页 Backdrop；内部 chrome 不 live 采样，保留方案 C 材质。
 * - Menu：等同 Activity VRI，可走 Kyant；不注入 OverlayChromeScope（避免清空页采样）。
 */
@Composable
internal fun UnifiedOverlaySurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    shadowElevation: androidx.compose.ui.unit.Dp = 0.dp,
    chromeBackdrop: com.kyant.backdrop.Backdrop? = null,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Dialog,
    content: @Composable BoxScope.() -> Unit,
) {
    unifiedLiquidGlassPipelineActive()
    val showShadow = shadowElevation > 0.dp
    val injectOverlayChromeScope = style == LiquidGlassSolutionCStyle.Dialog ||
        style == LiquidGlassSolutionCStyle.Panel
    val surface: @Composable BoxScope.() -> Unit = {
        UnifiedOverlayGlassBackground(
            shape = shape,
            modifier = Modifier
                .matchParentSize()
                .unifiedAntiAliasedClip(shape),
            chromeBackdrop = chromeBackdrop,
            style = style,
        )
        when (style) {
            LiquidGlassSolutionCStyle.Dialog,
            LiquidGlassSolutionCStyle.Panel,
            -> UnifiedOverlayDialogChromeOverlays(shape)
            LiquidGlassSolutionCStyle.Menu ->
                UnifiedOverlayChromeOverlays(shape, OverlayChromeStrokeTier.Menu)
            else -> Unit
        }
        Box(modifier = Modifier.graphicsLayer { clip = false }) {
            content()
        }
    }
    val rootModifier = modifier
        .then(
            if (showShadow) {
                Modifier.unifiedChromeFloatingShadow(shape, shadowElevation)
            } else {
                Modifier
            },
        )
        .graphicsLayer { clip = false }
    if (injectOverlayChromeScope) {
        UnifiedOverlayChromeScope(
            modifier = rootModifier,
            glassStyle = style,
            content = surface,
        )
    } else {
        Box(modifier = rootModifier, content = surface)
    }
}

@Composable
fun UnifiedGlassSurface(
    modifier: Modifier = Modifier,
    barColor: Color = frostedChromeBarColor(),
    scrimAlpha: Float? = null,
    useBackdropHazeChain: Boolean = false,
    shape: Shape = LiquidGlassBarShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val resolvedScrim = scrimAlpha ?: frostedChromeScrimAlpha()
    Box(modifier = modifier) {
        FrostedBarBackgroundLayer(
            barColor = barColor,
            modifier = Modifier.matchParentSize(),
            scrimAlpha = resolvedScrim,
            blurRadius = FrostedChromeBlurRadius,
            shape = shape,
            preferTopBarBackdrop = true,
            allowInsidePageSource = true,
            backdrop = sanitizeBackdropAgainstSelfSample(
                LocalTopBarBackdrop.current
                    ?: LocalPageContentBackdrop.current
                    ?: resolveShellLiquidGlassBackdrop(),
            ),
        )
        content()
    }
}

/** 统一浮层（弹窗 / 面板毛玻璃背板）container tint；与 [contentAreaBackground] 同源，透明度与 B/C 效果不变。 */
@Composable
fun unifiedOverlayContainerColor(): Color {
    val base = contentAreaBackground()
    return base.copy(
        alpha = (base.alpha * 0.72f).coerceIn(0f, 1f),
    )
}
