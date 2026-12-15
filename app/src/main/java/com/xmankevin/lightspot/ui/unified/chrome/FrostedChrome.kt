package com.xmankevin.lightspot.ui.unified.chrome
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.theme.cardPanelBackground
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import kotlin.math.pow
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawscope.Stroke

import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBarShape
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayGlassStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarButtonFrostedScrim
import com.xmankevin.lightspot.ui.unified.glass.OverlayAncestorTransformStore
import com.xmankevin.lightspot.ui.unified.glass.checkFadeMustNotUseHazeBackend
import com.xmankevin.lightspot.ui.unified.glass.resolveShellLiquidGlassBackdrop
import com.xmankevin.lightspot.ui.unified.glass.scaleSolutionCScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.unifiedOverlayContainerColor
import com.xmankevin.lightspot.ui.unified.glass.liquidGlassBackdropEffect
/** 亮色 frosted tint 基色。 */
private val FrostedChromeBarColorLight = Color.White

/** 顶栏未选 Large 标签 / frosted 圆形·胶囊按钮共用亮色 tint（与 [UnifiedTag] #D6E0F0 一致）。 */
internal val UnifiedTopBarUnselectedChromeTintLight = Color(0xFFD6E0F0)

/** 暗色 frosted tint 基色（中性深灰，避免纯白 scrim 在暗底上过亮）。 */
private val FrostedChromeBarColorDark = Color(0xFF242424)

/** 顶栏 / 底栏 / 横屏 Rail frosted tint 基色（亮白 / 暗深灰 + scrim alpha + blur）。 */
@Composable
internal fun frostedChromeBarColor(): Color =
    if (isSystemInDarkTheme()) FrostedChromeBarColorDark else FrostedChromeBarColorLight

/**
 * 嵌套 skip 材质仍用高 scrim 时视为选中/实色主题（须保留 primary）。
 * 未选按钮/输入框/标签低于此值，改走中性 [frostedChromeBarColor]。
 */
internal const val NestedSkipGlassStrongThemeScrimAlpha = 0.5f

/** 顶栏 frosted 按钮 / 未选 Large 标签对齐的 barColor（非顶栏通用白/深灰 tint）。 */
@Composable
internal fun unifiedTopBarSelectableFrostedBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        scheme.primaryContainer.copy(alpha = 0.9f)
    } else {
        UnifiedTopBarUnselectedChromeTintLight
    }
}

/** frosted 统一 scrim 透明度（顶栏 / 底栏 / 横屏 Rail / Dialog / Panel / Menu 浮层背板）。 */
internal const val FrostedChromeScrimAlphaLight = 0.50f
internal const val FrostedChromeScrimAlphaDark = 0.35f

/**
 * 顶栏均匀背板 scrim（B/C 同源）：tint 色为 [contentAreaBackground]，本 alpha 均匀铺满。
 * 高于通用 frosted / 旧 progressive，使栏面更贴页底色，仍透出底层 blur。
 */
internal const val TopBarUniformScrimAlphaLight = 0.62f
internal const val TopBarUniformScrimAlphaDark = 0.50f

@Composable
internal fun topBarUniformScrimAlpha(): Float =
    if (isSystemInDarkTheme()) TopBarUniformScrimAlphaDark else TopBarUniformScrimAlphaLight

/**
 * 统一按钮（圆形 / 胶囊）在宿主表面（顶栏 / 面板 / 弹窗 / 卡片）上的 frosted tint。
 *
 * - 1.4.7.02 起统一：所有宿主表面上的按钮不再额外做 Haze blur 渲染（宿主背板已有一层 blur），
 *   仅以本 scrim 半透明色 + 描边 + 弱阴影呈现，提升与宿主底色的对比度。
 * - 取值高于早期 [FrostedChromeScrimAlphaLight]（宿主背板 0.50/0.35）以让按钮明显可辨。
 */
internal const val UnifiedButtonScrimAlphaLight = 0.62f
internal const val UnifiedButtonScrimAlphaDark = 0.45f

@Composable
internal fun unifiedButtonScrimAlpha(): Float =
    if (isSystemInDarkTheme()) UnifiedButtonScrimAlphaDark else UnifiedButtonScrimAlphaLight

/** 顶栏内 [UnifiedCircleButton] / [UnifiedCapsuleButton] 等 frosted 按钮 tint（1.4.7.02 起与浮层/卡片统一）。 */
internal const val TopBarButtonScrimAlphaLight = UnifiedButtonScrimAlphaLight
internal const val TopBarButtonScrimAlphaDark = UnifiedButtonScrimAlphaDark

/** 弹窗 / 面板背后统一暗色遮罩最大 alpha（窗口 [dimAmount] 与页内 scrim 同源 token）。 */
const val UnifiedOverlayBackdropScrimAlpha = 0.52f

/** 弹窗 / 面板**底板** frosted tint 透明度（低于顶栏 chrome，便于透出窗口 blur）；暗色/亮色统一。 */
internal const val UnifiedOverlaySurfaceScrimAlphaLight = 0.80f
internal const val UnifiedOverlaySurfaceScrimAlphaDark = 0.80f

/** 浮层内 chip / 胶囊按钮 frosted tint（独立 VRI 无 Compose Haze 采样，靠窗口 blur + 低 alpha tint）。 */
internal const val UnifiedOverlayChromeScrimAlphaLight = 0.20f
internal const val UnifiedOverlayChromeScrimAlphaDark = 0.14f

@Composable
internal fun unifiedOverlaySurfaceScrimAlpha(): Float =
    if (isSystemInDarkTheme()) UnifiedOverlaySurfaceScrimAlphaDark else UnifiedOverlaySurfaceScrimAlphaLight

@Composable
internal fun unifiedOverlayChromeScrimAlpha(): Float =
    if (isSystemInDarkTheme()) UnifiedOverlayChromeScrimAlphaDark else UnifiedOverlayChromeScrimAlphaLight

/** frosted 统一 backdrop blur 半径（回退 1.4.6.22 验证值；方案 B 升级待方案 C 定型后再调）。 */
internal val FrostedChromeBlurRadius = 20.dp

/**
 * Task 3.5：统一面板/弹窗背板 token（STOP_3 用户本轮明确选择统一背板色/透明度/模糊）。
 * - [UnifiedPanelDialogBackdropScrimAlphaLight/Dark]：与 [UnifiedOverlaySurfaceScrimAlphaLight/Dark] 同源
 * - [UnifiedPanelDialogBackdropBlurRadius]：背板毛玻璃模糊半径（与 FrostedChromeBlurRadius 一致 20dp）
 * UnifiedPanel/UnifiedDialog 背板 SHALL 统一引用本组 token，禁止各分支自定义。
 */
internal const val UnifiedPanelDialogBackdropScrimAlphaLight = UnifiedOverlaySurfaceScrimAlphaLight
internal const val UnifiedPanelDialogBackdropScrimAlphaDark = UnifiedOverlaySurfaceScrimAlphaDark
internal val UnifiedPanelDialogBackdropBlurRadius: Dp = FrostedChromeBlurRadius

@androidx.compose.runtime.Composable
internal fun unifiedPanelDialogBackdropScrimAlpha(): Float =
    if (isSystemInDarkTheme()) UnifiedPanelDialogBackdropScrimAlphaDark else UnifiedPanelDialogBackdropScrimAlphaLight


/** 浮动 frosted chrome（底栏胶囊 / 菜单面板等）统一阴影高度，与 [UnifiedBottomToolbar] 一致。 */
val UnifiedChromeFloatingShadowElevation = 6.dp

/**
 * 顶栏可选中 chrome（圆形按钮 / 筛选胶囊 / 搜索框 / Large 标签）resting 阴影；
 * 较 [UnifiedChromeFloatingShadowElevation] 略弱，避免顶栏行高内阴影过重。
 */
val UnifiedTopBarSelectableChromeShadowElevation = 2.dp

/** 统一按钮（圆形 / 胶囊）细描边宽度。 */
val UnifiedButtonBorderWidth = 0.5.dp

/**
 * 浮层背板描边 / 缘光档位：按钮 < 菜单 < 弹窗=面板。
 * 面板与弹窗同一套；菜单对齐同一套但取中间档。
 */
internal enum class OverlayChromeStrokeTier {
    Dialog,
    Menu,
}

/** 统一弹窗 / 面板背板描边：同源按钮色相，略宽（卡片比按钮大）。 */
val UnifiedDialogChromeBorderWidth = 1.dp

/** 菜单背板描边：宽于按钮 0.5dp、窄于弹窗 1dp。 */
val UnifiedMenuChromeBorderWidth = 0.75.dp

/** 弹窗 / 面板内部缘光带高度：按钮基准 40dp，大面加大。 */
val UnifiedDialogEdgeLightingBandHeight = 64.dp

/** 菜单缘光带高度：介于按钮 40dp 与弹窗 64dp。 */
val UnifiedMenuEdgeLightingBandHeight = 52.dp

/** 弹窗 / 面板缘光强度：按钮默认 1，大面略强。 */
internal const val UnifiedDialogEdgeLightingStrength = 1.38f

/** 菜单缘光强度：大于按钮 1、小于弹窗 1.38。 */
internal const val UnifiedMenuEdgeLightingStrength = 1.19f

/** 缘光强度上限（按钮 1；弹窗等大面可超过 1）。 */
internal const val UnifiedEdgeLightingStrengthMax = 1.6f

/**
 * 圆形按钮 / 胶囊按钮 / 顶栏 Large 标签共用描边色：
 * 禁止用 [contentAreaBackground]（亮色≈底、暗色≈黑）或纯白（暗色可见、亮色消失）；
 * 基于 onSurface 低 alpha，亮暗均可辨且略弱。
 */
@Composable
fun unifiedInteractiveChromeBorderColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        // 暗色白边：与顶栏 frosted Large 标签观感对齐
        Color.White.copy(alpha = 0.22f)
    } else {
        scheme.onSurface.copy(alpha = 0.11f)
    }
}

/**
 * 统一弹窗 / 面板背板描边色：与 [unifiedInteractiveChromeBorderColor] 同色相，alpha 略高。
 */
@Composable
fun unifiedDialogChromeBorderColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        Color.White.copy(alpha = 0.34f)
    } else {
        scheme.onSurface.copy(alpha = 0.17f)
    }
}

/**
 * 菜单背板描边色：同色相，alpha 介于按钮（暗 0.22 / 亮 0.11）与弹窗（暗 0.34 / 亮 0.17）。
 */
@Composable
fun unifiedMenuChromeBorderColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (isSystemInDarkTheme()) {
        Color.White.copy(alpha = 0.28f)
    } else {
        scheme.onSurface.copy(alpha = 0.14f)
    }
}

/** 顶栏筛选行 / 工具栏（含方案 C）：须用 [unifiedTopBarSelectableChromeShadow]；不得用 [onUnifiedButtonHostSurface]（方案 C 会误判 false）。 */
@Composable
internal fun onTopBarSelectableChromeSurface(): Boolean =
    LocalTopBarButtonFrostedScrim.current != null

/** 顶栏 Large 标签 / 按钮 / 搜索框阴影：[unifiedChromeFloatingShadow] + [UnifiedTopBarSelectableChromeShadowElevation]。
 * 圆钮须 [clip]=true，避免平台阴影把圆 tessellate 成八边形并填满圆内。 */
fun Modifier.unifiedTopBarSelectableChromeShadow(shape: Shape, clip: Boolean = false): Modifier =
    unifiedChromeFloatingShadow(shape, UnifiedTopBarSelectableChromeShadowElevation, clip)

/** @deprecated 改用 [unifiedTopBarSelectableChromeShadow]（与底栏 6dp 浮动阴影同源）。 */
fun Modifier.unifiedInteractiveChromeSoftShadow(
    shape: Shape,
    @Suppress("UNUSED_PARAMETER") elevation: Dp = UnifiedChromeFloatingShadowElevation,
): Modifier = unifiedTopBarSelectableChromeShadow(shape)

/** 统一胶囊 / 圆形按钮弱阴影（卡内等同；顶栏改走 [unifiedTopBarSelectableChromeShadow]）。 */
val UnifiedCapsuleButtonShadowElevation = 0.5.dp

/** 与胶囊同一 token；圆钮禁止再另起 2dp 径向软阴影。 */
val UnifiedCircleButtonShadowElevation = UnifiedCapsuleButtonShadowElevation

/** @deprecated 通用按钮阴影请分胶囊/圆形 token；保留兼容非 Host 路径。 */
val UnifiedButtonShadowElevation = UnifiedCapsuleButtonShadowElevation

/** 浮动 frosted 表面阴影；[elevation] 可随弹出缩放动画联动（菜单弹出时 0.7×→1×）。
 * 圆钮传 [clip]=true，避免 ambient 阴影填满圆内显出八边形。 */
fun Modifier.unifiedChromeFloatingShadow(
    shape: Shape,
    elevation: Dp = UnifiedChromeFloatingShadowElevation,
    clip: Boolean = false,
    /** 宿主弹出动画里阴影的额外倍率（菜单 0.7×→1×）；同样只在图层阶段读。 */
    elevationScale: () -> Float = FullyVisibleHostAlpha,
): Modifier = composed {
    val hostAlpha = LocalUnifiedInteractiveChromeHostAlpha.current
    hostAlphaShadowLayer(shape, clip) { elevation * (hostAlpha().coerceIn(0f, 1f) * elevationScale()) }
}

/** 统一按钮弱阴影：与 [unifiedChromeFloatingShadow] 同实现，默认 [UnifiedButtonShadowElevation]。
 * @param clip 圆形按钮传 true：clipToOutline 让平台阴影只画外圈，不在圆内填充多边形（八边形）阴影透出。 */
fun Modifier.unifiedButtonShadow(
    shape: Shape,
    elevation: Dp = UnifiedButtonShadowElevation,
    clip: Boolean = false,
): Modifier = composed {
    val hostAlpha = LocalUnifiedInteractiveChromeHostAlpha.current
    hostAlphaShadowLayer(shape, clip) { elevation * hostAlpha().coerceIn(0f, 1f) }
}

/**
 * 与 [Modifier.shadow] 同一组图层参数（阴影高度、形状、裁切、默认阴影色），
 * 只是阴影高度在图层阶段现算：宿主淡入淡出时只更新图层，不让组件逐帧重组。
 * 阴影高度为 0 时不裁切，与 [Modifier.shadow] 在 0 高度时不挂图层一致。
 */
private fun Modifier.hostAlphaShadowLayer(
    shape: Shape,
    clip: Boolean,
    effectiveElevation: () -> Dp,
): Modifier = graphicsLayer {
    val elevationPx = effectiveElevation().toPx()
    shadowElevation = elevationPx.coerceAtLeast(0f)
    this.shape = shape
    this.clip = clip && elevationPx > 0f
}

/**
 * 圆形按钮自绘软阴影：径向渐变光晕，**内部透明不填充**（仅外圈光晕），真圆无多边形。
 *
 * 用以替代 [Modifier.shadow] 对 CircleShape tessellate 成八边形的问题：平台 elevation 阴影会把
 * 圆形轮廓降采样成低分辨率多边形，ambient 阴影填充圆内，透过半透明 scrim 显出八边形。
 * 本方法自绘径向渐变（DrawScope 原生圆，无 tessellate），圆内完全透明，半透明底不会被污染。
 */
fun Modifier.unifiedCircleSoftShadow(
    elevation: Dp = UnifiedButtonShadowElevation,
    shadowColor: Color = Color.Black,
    @Suppress("UNUSED_PARAMETER") isDark: Boolean = false,
): Modifier = composed {
    val hostAlphaProvider = LocalUnifiedInteractiveChromeHostAlpha.current
    Modifier
        .drawWithContent {
            val hostAlpha = hostAlphaProvider().coerceIn(0f, 1f)
            if (hostAlpha > 0.01f && elevation > 0.dp) {
                val density = density
                val blurPx = with(density) { elevation.toPx() }.coerceAtLeast(1.5f)
                val radius = size.minDimension / 2f
                // 轻微向下偏移模拟 spot shadow。
                val cx = size.width / 2f
                val cy = size.height / 2f + blurPx * 0.18f
                val outer = radius + blurPx
                val edgeStop = (radius / outer).coerceIn(0f, 1f)
                // 比原先更弱；并乘宿主 alpha，弹窗退场时与背板同步消失。
                val alpha = (if (isDark) 0.20f else 0.11f) * hostAlpha
                val brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        edgeStop to shadowColor.copy(alpha = alpha),
                        1f to Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = outer,
                )
                drawCircle(
                    brush = brush,
                    radius = outer,
                    center = Offset(cx, cy),
                )
            }
            drawContent()
        }
}

/** 液态玻璃 blur 半径别名。 */
internal val LiquidGlassBlurRadius = FrostedChromeBlurRadius

/** API 31+ 毛玻璃噪点（0–1，回退 1.4.6.22 验证值 0.15）。 */
internal const val TopBarFrostedNoiseFactor = 0.15f

@Composable
internal fun frostedChromeScrimAlpha(): Float =
    if (isSystemInDarkTheme()) FrostedChromeScrimAlphaDark else FrostedChromeScrimAlphaLight

@Composable
internal fun topBarButtonFrostedScrimAlpha(): Float = unifiedButtonScrimAlpha()

/** Dialog / Panel 独立 VRI 时窗口级 backdrop blur（与 [UnifiedDialog] 一致）。 */
internal const val FrostedChromeWindowBlurBehindRadius = 64

@Composable
internal fun FrostedBarBackgroundLayer(
    barColor: Color,
    modifier: Modifier = Modifier,
    scrimAlpha: Float? = null,
    blurRadius: Dp = FrostedChromeBlurRadius,
    shape: Shape = LiquidGlassBarShape,
    preferTopBarBackdrop: Boolean = false,
    preferPageContentBackdrop: Boolean = false,
    allowInsidePageSource: Boolean = false,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
    backdrop: com.kyant.backdrop.Backdrop? = null,
    exportedBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    enableLens: Boolean = true,
    /** 顶栏：仅上扩高度（statusBars+blur）；均匀玻璃，无渐进。 */
    progressiveVisibleTopInset: Dp = 0.dp,
    /** 已废弃：顶栏不再下扩/渐进，忽略。 */
    progressiveBottomFade: Dp = 0.dp,
    /**
     * 采页玻璃跟手形变（Kyant layerBlock + inverse）。回顶等禁止改用外层 OuterTransform 包本层。
     */
    layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = null,
    /** 本层被外层缩放包住（底栏按压整条缩放）时传入：页采样乘回外层缩放的逆，页内 HDR Surface 不被拖。 */
    ancestorTransformHost: OverlayAncestorTransformStore? = null,
) {
    LiquidGlassBackgroundLayer(
        barColor = barColor,
        modifier = modifier,
        scrimAlpha = scrimAlpha,
        blurRadius = blurRadius,
        shape = shape,
        backdrop = backdrop,
        preferTopBarBackdrop = preferTopBarBackdrop,
        preferPageContentBackdrop = preferPageContentBackdrop,
        allowInsidePageSource = allowInsidePageSource,
        style = style,
        exportedBackdrop = exportedBackdrop,
        enableLens = enableLens,
        progressiveVisibleTopInset = progressiveVisibleTopInset,
        progressiveBottomFade = progressiveBottomFade,
        layerBlock = layerBlock,
        ancestorTransformHost = ancestorTransformHost,
    )
}

/** chip / 顶栏 frosted 采样：与 [TopBarFrostedBackdropHost] 页内 [LocalTopBarBackdrop] 一致。 */
@Composable
internal fun resolveChipEdgeFrostedBackdrop(): com.kyant.backdrop.Backdrop? =
    LocalTopBarBackdrop.current
        ?: LocalPageContentBackdrop.current
        ?: resolveShellLiquidGlassBackdrop()

/**
 * 顶栏 chip 横滑渐隐：Backdrop + DstIn mask（与顶栏 frosted 同材质），禁止 hazeEffect。
 */
@Composable
internal fun TopBarFrostedHorizontalEdgeFade(
    barColor: Color,
    fadeFromOpaqueStart: Boolean,
    modifier: Modifier = Modifier,
) {
    checkFadeMustNotUseHazeBackend(fadeUsesHazeEffect = false)
    val backdrop = resolveChipEdgeFrostedBackdrop() ?: return
    val scrimAlpha = frostedChromeScrimAlpha()
    val mask = if (fadeFromOpaqueStart) {
        Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent)
    } else {
        Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black)
    }
    Box(
        modifier = modifier
            .pointerInteropFilter { false }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .liquidGlassBackdropEffect(
                    backdrop = backdrop,
                    shape = RectangleShape,
                    barColor = barColor,
                    scrimAlpha = scrimAlpha,
                    style = LiquidGlassSolutionCStyle.TopBar,
                    enableLens = false,
                    onDrawSurface = {
                        drawRect(barColor.copy(alpha = scrimAlpha))
                    },
                ),
        )
    }
}

/**
 * 页内 chrome 纵向滚动渐隐：Backdrop + DstIn mask。
 * 浮层内不另画玻璃，由滚动容器把内容边缘透掉，露出面板/弹窗底板。
 */
@Composable
internal fun TopBarFrostedVerticalEdgeFade(
    barColor: Color,
    fadeFromOpaqueStart: Boolean,
    modifier: Modifier = Modifier,
) {
    checkFadeMustNotUseHazeBackend(fadeUsesHazeEffect = false)
    val backdrop = resolveChipEdgeFrostedBackdrop() ?: return
    val scrimAlpha = frostedChromeScrimAlpha()
    val mask = if (fadeFromOpaqueStart) {
        Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent)
    } else {
        Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black)
    }
    Box(
        modifier = modifier
            .pointerInteropFilter { false }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .liquidGlassBackdropEffect(
                    backdrop = backdrop,
                    shape = RectangleShape,
                    barColor = barColor,
                    scrimAlpha = scrimAlpha,
                    style = LiquidGlassSolutionCStyle.TopBar,
                    enableLens = false,
                    onDrawSurface = {
                        drawRect(barColor.copy(alpha = scrimAlpha))
                    },
                ),
        )
    }
}

/** 滚动渐隐遮罩底色对齐 frosted 顶栏/底栏（Dialog / Panel 浮层内与 chrome 一致）。 */
@Composable
fun unifiedOverlayScrollFadeBackgroundColor(fallback: Color): Color {
    if (LocalOverlayChromeHost.current) {
        val baseScrim = unifiedOverlaySurfaceScrimAlpha()
        val scrimAlpha = scaleSolutionCScrimAlpha(baseScrim, LocalOverlayGlassStyle.current)
        return unifiedOverlayContainerColor().copy(alpha = scrimAlpha)
    }
    val hasBackdrop = LocalTopBarBackdrop.current != null ||
        LocalPageContentBackdrop.current != null
    return if (hasBackdrop) frostedChromeBarColor() else fallback
}

/** 统一面板 scroll 渐隐 Canvas 回退色；frosted 时与 [UnifiedOverlayGlassBackground] 背板可见色一致。 */
@Composable
fun unifiedPanelScrollFadeBackgroundColor(): Color =
    unifiedOverlayScrollFadeBackgroundColor(contentAreaBackground())

/** 统一弹窗 scroll 渐隐 Canvas 回退色；frosted 时与弹窗背板 [unifiedOverlayContainerColor] 一致。 */
@Composable
fun unifiedOverlayDialogScrollFadeBackgroundColor(): Color =
    unifiedOverlayScrollFadeBackgroundColor(unifiedOverlayContainerColor())

