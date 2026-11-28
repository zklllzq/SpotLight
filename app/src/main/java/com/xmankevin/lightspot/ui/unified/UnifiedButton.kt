package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity

import com.xmankevin.lightspot.ui.unified.chrome.GradientCardChromeFrostedBackground
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardGlassBorder
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChipPressedScale
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCapsuleButtonShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeDeformKind
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePressGlow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTouchOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.onTopBarSelectableChromeSurface
import com.xmankevin.lightspot.ui.unified.chrome.rememberStableInteractionHandlers
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeScreenSizePx
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonUsesEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableFrostedBarColor
import com.xmankevin.lightspot.ui.unified.glass.LocalOnGradientCard
import com.xmankevin.lightspot.ui.unified.glass.LocalSampleExistingTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarButtonFrostedScrim
import com.xmankevin.lightspot.ui.unified.glass.LocalUnifiedCardClickGate
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTintOnlyChromeBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeForeground
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassChromeEnabled
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromeDeform
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromePressScale
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedCircleSoftShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeElevatedLayer
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeTapGestures
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableChromeShadow
import com.xmankevin.lightspot.ui.unified.chrome.usesLiveBlurSampling
import com.xmankevin.lightspot.ui.unified.observe.screenControl
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/** 点击热区边长，大于视觉按钮直径，便于整块区域可点 */
internal val UnifiedCircleButtonHitSize = 48.dp

/** 按下时缩放比例（放大效果） */
private const val PressedScale = InteractiveChipPressedScale

/** 不可用时的整体透明度：亮色 0.20f、暗色 0.15f，使置灰与可点击状态对比更明显 */
private fun disabledIconButtonAlpha(isDark: Boolean) = 0.45f

@Composable
internal fun resolvedFrostedButtonScrimAlpha(): Float =
    LocalTopBarButtonFrostedScrim.current ?: unifiedButtonScrimAlpha()

/** 圆形 / 胶囊按钮统一顶层描边（edge lighting 之上、按压光晕之下），避免阴影路径造成描边观感不一致。 */
@Composable
private fun BoxScope.UnifiedButtonChromeBorderOverlay(
    shape: Shape,
    borderColor: Color,
) {
    Spacer(
        Modifier
            .matchParentSize()
            .unifiedAntiAliasedBorder(UnifiedButtonBorderWidth, borderColor, shape),
    )
}

/**
 * 是否位于「已自带背板模糊/底色」的宿主表面（顶栏 / 面板 / 弹窗 / 卡片）。
 * 顶栏 / 卡片 / 面板按钮一律走液态玻璃（[resolveLiquidGlassBackdrop] 防自采样），不强制 solid。
 */
@Composable
private fun onUnifiedButtonHostSurface(): Boolean {
    // 渐变摘要/分流卡：须采卡片 Backdrop，不得走宿主 solid scrim。
    if (LocalOnGradientCard.current) return false
    // 始终方案 C：顶栏 / 卡片 / 面板按钮一律走液态玻璃
    return false
}

/**
 * 页内（非顶栏、非卡/面板、无显式底色）胶囊与卡内同一套 skipNested 材质。
 * 禁止 live 采正文 / 封面 / 视频，否则颜色对不上卡内胶囊（播客语速、资讯「在 XXX 打开」同一情况）。
 */
@Composable
internal fun shouldUseInCardNestedChromeForPageBodyCapsule(
    explicitContainerColor: Boolean,
): Boolean {
    if (explicitContainerColor) return false
    if (LocalOnGradientCard.current) return false
    if (LocalSkipNestedGlassSampling.current) return false
    if (LocalSampleExistingTopBarBackdrop.current) return false
    if (onTopBarSelectableChromeSurface()) return false
    return true
}

/** 同一颗圆钮换图标时的溶解时长。搜索、添加标签、退出搜索都走这里，业务不再自写过渡。 */
internal const val UnifiedCircleButtonIconCrossfadeMs = 280

/** 统一圆形按钮：顶栏/工具栏（containerColor=null → frosted chrome）与摘要卡等浮层（显式半透明白底）共用。 */
@Composable
fun UnifiedCircleButton(
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    /** 为 true 且不在加载中时，图标经过渡换成对勾。 */
    showResult: Boolean = false,
    contentDescription: String? = null,
    enabled: Boolean = true,
    /** null = frosted chrome 工具栏样式；显式传入则 solid 底色（摘要卡、视频浮层等）。 */
    containerColor: Color? = null,
    borderColor: Color? = null,
    iconTint: Color? = null,
    enableHoverEffect: Boolean = true,
    /** null 时：frosted/半透明不画 shadow，不透明 solid 画 shadow。 */
    useShadow: Boolean? = null,
    /** 紧凑 28dp 圆钮 + 16dp 图标（如异常条关闭钮）。 */
    compact: Boolean = false,
    /** 大号 48dp 圆钮 + 28dp 图标（播客全页主播放键）。 */
    large: Boolean = false,
    /** 仅旋转图标/content，不影响按压缩放/拖出形变（摘要卡「收起」箭头等）。 */
    iconRotationZ: Float = 0f,
    /** [UnifiedChromeProfile.PodcastTransport]：tint-only，不 live blur 采样；按压形变/光晕不变。 */
    chromeProfile: UnifiedChromeProfile = UnifiedChromeProfile.Default,
    cliId: String? = null,
    content: @Composable (() -> Unit)? = null,
) {
    val isDark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val onHostSurface = onUnifiedButtonHostSurface()
    val onGradientCardHost = LocalOnGradientCard.current
    val useGradientCardFrosted = onGradientCardHost
    val sampleExistingBackdrop = LocalSampleExistingTopBarBackdrop.current
    val useFrostedChrome =
        containerColor == null &&
            unifiedLiquidGlassChromeEnabled() &&
            !onHostSurface &&
            !useGradientCardFrosted &&
            (chromeProfile.usesLiveBlurSampling() || sampleExistingBackdrop)
    val useTintOnlyChrome =
        containerColor == null &&
            unifiedLiquidGlassChromeEnabled() &&
            !useGradientCardFrosted &&
            !chromeProfile.usesLiveBlurSampling() &&
            !sampleExistingBackdrop
    val resolvedContainerColor = containerColor ?: scheme.surface
    val defaultBorderColor = unifiedInteractiveChromeBorderColor()
    val resolvedBorderColor = borderColor ?: defaultBorderColor
    val resolvedIconTint = iconTint ?: if (useGradientCardFrosted) {
        Color.White
    } else {
        IconScaffolding.toolbarIconTint()
    }
    val visualSize = when {
        compact -> 28.dp
        large -> 48.dp
        else -> 40.dp
    }
    // 用 Dp 角径（=visualSize/2）走 RoundedRect 平滑路径，避免 CircleShape/百分制 RoundedCornerShape
    // 走 Generic 圆形路径被 tessellate 成八边形（与胶囊按钮 RoundedCornerShape(24.dp) 同路径）。
    val circleShape = RoundedCornerShape(visualSize / 2)
    val hitSize = when {
        compact -> 40.dp
        large -> 48.dp
        else -> UnifiedCircleButtonHitSize
    }
    val iconSize = when {
        compact -> 16.dp
        large -> 28.dp
        else -> 24.dp
    }
    val dropShadow = useShadow ?: !useGradientCardFrosted
    val showEdgeLighting = unifiedButtonUsesEdgeLightingOverlay(
        useGradientCardFrosted = useGradientCardFrosted,
        useFrostedChrome = useFrostedChrome,
        onHostSurface = onHostSurface,
        containerColor = containerColor,
    )
    val pressState = rememberUnifiedInteractiveChromeState()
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
    // 外层 hitSize 仅作点击热区，透明；背景/阴影/内容都画在内层 visualSize 圆上，
    // 避免 48dp 热区阴影套在 40dp 视觉圆外形成「大圆晕+内多边形」。
    // 缩放与形变由 Host 的 OuterTransform 唯一驱动，这里不再另起一套逐帧动画。
    val circleSpec = UnifiedInteractiveChromeProfile.CircleButton.resolveSpec()
    val circleTuning = UnifiedInteractiveChromeTuning.Default.copy(
        disabledAlpha = if (enabled) null else disabledIconButtonAlpha(isDark),
    )
    UnifiedInteractiveChromeHost(
        profile = UnifiedInteractiveChromeProfile.CircleButton,
        enabled = enableHoverEffect && enabled && !loading,
        onClick = onClick,
        modifier = modifier
            .screenControl(cliId, contentDescription ?: "按钮")
            .unifiedHitIf(cliId)
            .onSizeChanged { hitSizePx = it },
        shape = circleShape,
        tuning = circleTuning,
        hitSize = hitSize,
        visualSize = visualSize,
        overlays = { },
        state = pressState,
        spec = circleSpec,
        pivotEnabled = false,
        shadowModifier = if (enableHoverEffect && dropShadow) {
            when {
                onTopBarSelectableChromeSurface() && containerColor == null ->
                    Modifier.unifiedTopBarSelectableChromeShadow(circleShape, clip = true)
                // 半透明 tint（播客传输钮）：平台 shadow 把圆 tessellate 成八边形，ambient 透过 scrim 填在圆内。
                // 顶栏液态玻璃底不透，同一阴影看不见。这里改径向软阴影，圆内透明。
                useTintOnlyChrome ->
                    Modifier.unifiedCircleSoftShadow(
                        elevation = UnifiedCapsuleButtonShadowElevation,
                        isDark = isDark,
                    )
                else ->
                    Modifier.unifiedButtonShadow(
                        shape = circleShape,
                        elevation = UnifiedCapsuleButtonShadowElevation,
                        clip = true,
                    )
            }
        } else {
            Modifier
        },
        touchOverlay = {
            if (enableHoverEffect && enabled && !loading) {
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
                        // 父布局已按 visual 占位，手势层 requiredSize(hit) 均溢；origin 须按 hit/visual Dp 换算，
                        // 不能再用 Host 外层 onSizeChanged（现为 visual 宽）。
                        val visual = if (visualSizePx.width > 0) visualSizePx else fallbackVisualPx
                        val hit = fallbackHitPx
                        Offset(
                            x = (hit.width - visual.width) / 2f,
                            y = (hit.height - visual.height) / 2f,
                        )
                    },
                )
            }
        },
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .onSizeChanged { visualSizePx = it }
                .graphicsLayer { clip = false },
            contentAlignment = Alignment.Center,
        ) {
            if (useGradientCardFrosted) {
                GradientCardChromeFrostedBackground(
                    shape = circleShape,
                    modifier = Modifier.matchParentSize(),
                    borderColor = GradientCardGlassBorder,
                    borderWidth = UnifiedButtonBorderWidth,
                )
            } else if (useFrostedChrome || (onHostSurface && containerColor == null)) {
                UnifiedTopBarSelectableChromeBackgroundLayer(
                    modifier = Modifier.matchParentSize(),
                    shape = circleShape,
                    barColor = unifiedTopBarSelectableFrostedBarColor(),
                    scrimAlpha = unifiedTagFrostedScrimAlpha(selected = false),
                )
            } else if (useTintOnlyChrome) {
                // PodcastTransport 等：tint-only，不 live blur 采样
                UnifiedTintOnlyChromeBackground(
                    modifier = Modifier.matchParentSize(),
                    shape = circleShape,
                    borderColor = resolvedBorderColor,
                    borderWidth = 0.dp,
                    scrimAlpha = resolvedFrostedButtonScrimAlpha(),
                )
            } else {
                Box(
                    Modifier
                        .matchParentSize()
                        .unifiedAntiAliasedClip(circleShape)
                        .background(resolvedContainerColor, circleShape),
                )
            }
            when {
                useGradientCardFrosted -> {
                    UnifiedButtonEdgeLightingOverlay(
                        shape = circleShape,
                        onGradientChrome = true,
                    )
                }
                useFrostedChrome || (onHostSurface && containerColor == null) -> {
                    UnifiedTopBarSelectableChromeForeground(
                        shape = circleShape,
                        borderColor = resolvedBorderColor,
                    )
                }
                showEdgeLighting -> {
                    UnifiedButtonEdgeLightingOverlay(shape = circleShape)
                }
            }
            if (!useGradientCardFrosted && !useFrostedChrome && !(onHostSurface && containerColor == null)) {
                UnifiedButtonChromeBorderOverlay(circleShape, resolvedBorderColor)
            }
            if (enableHoverEffect && enabled && !loading) {
                UnifiedInteractiveChromePressGlow(
                    state = pressState,
                    shape = circleShape,
                    onGradientChrome = useGradientCardFrosted,
                    circularGlow = true,
                    pivotEnabled = false,
                )
            }
            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = Alignment.Center,
            ) {
                val iconLayerModifier = if (iconRotationZ != 0f) {
                    Modifier.graphicsLayer { rotationZ = iconRotationZ }
                } else {
                    Modifier
                }
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier
                            .then(iconLayerModifier)
                            .size(if (compact) 16.dp else 22.dp),
                        strokeWidth = 2.dp,
                        color = resolvedIconTint,
                    )
                    showResult -> Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = contentDescription,
                        modifier = Modifier
                            .then(iconLayerModifier)
                            .size(iconSize),
                        tint = resolvedIconTint,
                    )
                    content != null -> Box(modifier = iconLayerModifier) { content() }
                    else -> Crossfade(icon, Modifier, tween(UnifiedCircleButtonIconCrossfadeMs, easing = FastOutSlowInEasing), label = "circleButtonIcon") { shown ->
                        Icon(shown, contentDescription, Modifier.then(iconLayerModifier).size(iconSize), resolvedIconTint)
                    }
                }
            }
        }
    }
}

/** 与首页筛选器一致的胶囊样式：24.dp 圆角、surface 底色、outlineVariant 描边。 */
private val CapsuleShape = RoundedCornerShape(24.dp)

/**
 * 统一胶囊按钮：与首页筛选器一致样式（surface 底色、outlineVariant 描边、24.dp 圆角）。
 *
 * 1.4.7.02 起统一规范：
 * - **高度**：固定 [heightDp] 默认 40dp，所有调用点一致；不再按场景传 26/32/36。
 * - **内容**：`icon? + text` 单行结构；文字 `maxLines = 1` 不换行，宽度按内容自适应（wrap）。
 * - **宿主表面**（顶栏 / 面板 / 弹窗 / 卡片）上：不额外做 Haze blur，使用 [unifiedButtonScrimAlpha] 统一 scrim + 弱阴影。
 * - **阴影**：[UnifiedButtonShadowElevation]（2dp，弱于底栏 6dp）。
 *
 * [containerColor]/[borderColor]/[iconTint]/[textColor] 可覆盖以适配特殊背景（如摘要卡片渐变）。
 * [clickHandledByParent] 为 true 时按钮内部不添加 clickable，由父布局统一点击。
 * [clickableWhenLoading] 为 true 时，loading 状态下仍可点击（用于摘要卡「生成中...」点击停止）。
 */
@Composable
fun UnifiedCapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    text: String,
    enabled: Boolean = true,
    /** 只转图标，不转按压缩放和光晕。在绘制层读取，转动时不重组按钮。 */
    iconRotationZ: (() -> Float)? = null,
    trailingIcon: ImageVector? = null,
    trailingIconTint: Color? = null,
    loading: Boolean = false,
    /** 为 true 时 loading 状态下仍可点击，用于「生成中...」点击停止 */
    clickableWhenLoading: Boolean = false,
    loadingText: String? = null,
    /** 调用方给出的短时结果文案。非空且不在加载中时，经过渡显示这段文案。 */
    resultText: String? = null,
    /** 筛选胶囊整段交换。进行中或结果文案也整段交换，其余文案保持小幅交换。 */
    fullHeightLabelSwap: Boolean = false,
    containerColor: Color? = null,
    borderColor: Color? = null,
    iconTint: Color? = null,
    textColor: Color? = null,
    clickHandledByParent: Boolean = false,
    /** 固定高度（dp）；1.4.7.02 起统一为 40dp，所有调用点一致。 */
    heightDp: Int = 40,
    /** 当 clickHandledByParent 为 true 时，可传入父级 interactionSource 以驱动 scale 动效 */
    interactionSource: MutableInteractionSource? = null,
    /** 是否启用悬浮感（阴影 + 缩放）。部分卡片内按钮可关闭以减弱视觉重量。 */
    enableHoverEffect: Boolean = true,
    /** null 时：渐变卡 frosted 不画 shadow；其它场景画 shadow（与 [UnifiedCircleButton] 一致）。 */
    useShadow: Boolean? = null,
    cliId: String? = null,
) {
    if (shouldUseInCardNestedChromeForPageBodyCapsule(explicitContainerColor = containerColor != null)) {
        CompositionLocalProvider(LocalSkipNestedGlassSampling provides true) {
            UnifiedCapsuleButton(
                onClick = onClick,
                modifier = modifier,
                icon = icon,
                text = text,
                enabled = enabled,
                iconRotationZ = iconRotationZ,
                trailingIcon = trailingIcon,
                trailingIconTint = trailingIconTint,
                loading = loading,
                clickableWhenLoading = clickableWhenLoading,
                loadingText = loadingText,
                resultText = resultText,
                fullHeightLabelSwap = fullHeightLabelSwap,
                containerColor = containerColor,
                borderColor = borderColor,
                iconTint = iconTint,
                textColor = textColor,
                clickHandledByParent = clickHandledByParent,
                heightDp = heightDp,
                interactionSource = interactionSource,
                enableHoverEffect = enableHoverEffect,
                useShadow = useShadow,
                cliId = cliId,
            )
        }
        return
    }
    val scheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val onHostSurface = onUnifiedButtonHostSurface()
    val onGradientCardHost = LocalOnGradientCard.current
    val useGradientCardFrosted = onGradientCardHost
    // 默认 surface 底色；描边与内容页背景色一致（细线）。
    val resolvedContainer = containerColor ?: scheme.surface
    val defaultBorderColor = unifiedInteractiveChromeBorderColor()
    val resolvedBorder = borderColor ?: defaultBorderColor
    val gradientIconTint = Color.White
    val resolvedIconTint = iconTint ?: if (useGradientCardFrosted) gradientIconTint else scheme.onSurface
    val resolvedTextColor = textColor ?: if (useGradientCardFrosted) gradientIconTint else scheme.onSurface
    val canClick = enabled && (!loading || clickableWhenLoading)
    val pressState = rememberUnifiedInteractiveChromeState()
    val screenSizePx = rememberUnifiedInteractiveChromeScreenSizePx()
    var buttonSizePx by remember { mutableStateOf(IntSize.Zero) }
    val baseModifier = Modifier.heightIn(min = heightDp.dp)
    val verticalPadding = when (heightDp) {
        26 -> 4.dp
        32 -> 6.dp
        36 -> 8.dp
        40 -> 10.dp
        else -> 10.dp
    }
    val bgColor = if (containerColor != null) resolvedContainer else resolvedContainer.copy(alpha = 0.92f)
    val bdColor = borderColor ?: defaultBorderColor
    val displayText = when {
        loading && loadingText != null -> loadingText
        !loading && resultText != null -> resultText
        else -> text
    }
    val fullLabelTravel = fullHeightLabelSwap ||
        resultText != null ||
        (loading && loadingText != null)
    val labelTravel: (Int) -> Int = if (fullLabelTravel) {
        { distance -> distance }
    } else {
        { distance -> distance / 6 }
    }
    val contentTransitionDurationMs = 200
    val sizeAnimationSpec = tween<IntSize>(durationMillis = contentTransitionDurationMs, easing = FastOutSlowInEasing)
    val useFrostedChrome =
        containerColor == null && unifiedLiquidGlassChromeEnabled() && !onHostSurface && !useGradientCardFrosted
    val dropShadow = useShadow ?: !useGradientCardFrosted
    val showEdgeLighting = unifiedButtonUsesEdgeLightingOverlay(
        useGradientCardFrosted = useGradientCardFrosted,
        useFrostedChrome = useFrostedChrome,
        onHostSurface = onHostSurface,
        containerColor = containerColor,
    )
    val capsuleSpec = UnifiedInteractiveChromeProfile.CapsuleButton.resolveSpec()
    val capsuleTuning = UnifiedInteractiveChromeTuning.Default.copy(
        disabledAlpha = if (enabled) null else 0.45f,
    )
    UnifiedInteractiveChromeHost(
        profile = UnifiedInteractiveChromeProfile.CapsuleButton,
        enabled = enableHoverEffect && enabled,
        onClick = onClick,
        modifier = modifier
            .screenControl(cliId, text, text)
            .unifiedHitIf(cliId)
            .wrapContentHeight()
            .wrapContentWidth()
            .onSizeChanged { buttonSizePx = it }
            .then(baseModifier)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (canClick) onClick(label = text, action = { onClick(); true })
            },
        shape = CapsuleShape,
        tuning = capsuleTuning,
        state = pressState,
        spec = capsuleSpec,
        pivotEnabled = false,
        shadowModifier = if (enableHoverEffect && dropShadow) {
            if (onTopBarSelectableChromeSurface() && containerColor == null) {
                Modifier.unifiedTopBarSelectableChromeShadow(CapsuleShape)
            } else {
                Modifier.unifiedButtonShadow(
                    shape = CapsuleShape,
                    elevation = UnifiedCapsuleButtonShadowElevation,
                )
            }
        } else {
            Modifier
        },
        overlays = { },
        touchOverlay = {
            if (canClick && !clickHandledByParent) {
                UnifiedInteractiveChromeTouchOverlay(
                    state = pressState,
                    spec = capsuleSpec,
                    enabled = true,
                    onClick = onClick,
                    contentSize = { buttonSizePx },
                    screenSizePx = { screenSizePx },
                )
            }
        },
    ) {
        if (useGradientCardFrosted) {
            GradientCardChromeFrostedBackground(
                shape = CapsuleShape,
                modifier = Modifier.matchParentSize(),
                borderColor = GradientCardGlassBorder,
                borderWidth = UnifiedButtonBorderWidth,
            )
        } else if (useFrostedChrome || (onHostSurface && containerColor == null)) {
            UnifiedTopBarSelectableChromeBackgroundLayer(
                modifier = Modifier.matchParentSize(),
                shape = CapsuleShape,
                barColor = unifiedTopBarSelectableFrostedBarColor(),
                scrimAlpha = unifiedTagFrostedScrimAlpha(selected = false),
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .unifiedAntiAliasedClip(CapsuleShape)
                    .background(bgColor, CapsuleShape),
            )
        }
        when {
            useGradientCardFrosted -> {
                UnifiedButtonEdgeLightingOverlay(
                    shape = CapsuleShape,
                    onGradientChrome = true,
                )
            }
            useFrostedChrome || (onHostSurface && containerColor == null) -> {
                UnifiedTopBarSelectableChromeForeground(
                    shape = CapsuleShape,
                    borderColor = bdColor,
                )
            }
            showEdgeLighting -> {
                UnifiedButtonEdgeLightingOverlay(shape = CapsuleShape)
            }
        }
        if (!useGradientCardFrosted && !useFrostedChrome && !(onHostSurface && containerColor == null)) {
            UnifiedButtonChromeBorderOverlay(CapsuleShape, bdColor)
        }
        if (enableHoverEffect && canClick) {
            UnifiedInteractiveChromePressGlow(
                state = pressState,
                shape = CapsuleShape,
                onGradientChrome = useGradientCardFrosted,
            )
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = verticalPadding)
                .wrapContentHeight()
                .wrapContentWidth()
                .animateContentSize(animationSpec = sizeAnimationSpec),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = resolvedIconTint
                    )
                } else {
                    icon?.let {
                        Icon(
                            it,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).then(
                                if (iconRotationZ != null) Modifier.graphicsLayer { rotationZ = iconRotationZ() } else Modifier,
                            ),
                            tint = resolvedIconTint
                        )
                    }
                }
                AnimatedContent(
                    targetState = displayText,
                    transitionSpec = {
                        (fadeIn(tween(contentTransitionDurationMs, easing = FastOutSlowInEasing)) + slideInVertically(
                            initialOffsetY = labelTravel,
                            animationSpec = tween(contentTransitionDurationMs, easing = FastOutSlowInEasing)
                        )).togetherWith(
                            fadeOut(tween(contentTransitionDurationMs, easing = FastOutSlowInEasing)) + slideOutVertically(
                                targetOffsetY = { -labelTravel(it) },
                                animationSpec = tween(contentTransitionDurationMs, easing = FastOutSlowInEasing)
                            )
                        )
                    },
                    label = "capsuleButtonText"
                ) { text ->
                    Text(
                        text = displayCopyForUi(text, DisplayTextKind.Button),
                        style = MaterialTheme.typography.labelLarge,
                        color = resolvedTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                trailingIcon?.let {
                    Icon(
                        it,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = trailingIconTint ?: resolvedIconTint,
                    )
                }
            }
        }
    }
}

/**
 * 统一文字操作按钮：用于播客卡片「阅读文章」、AI 搜索组标签右侧「刷新」等。
 * 样式：labelMedium、primary 色，可选尾部 icon（16.dp），可选 loading 态。
 */
@Composable
fun UnifiedTextActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    showLoading: Boolean = false,
    cliId: String? = null,
) {
    val isDark = isSystemInDarkTheme()
    val color = MaterialTheme.colorScheme.primary
    val contentColor = if (enabled) color else color.copy(alpha = 0.45f)
    val canClick = enabled && !showLoading
    val pressState = rememberUnifiedInteractiveChromeState()
    val screenSizePx = rememberUnifiedInteractiveChromeScreenSizePx()
    var buttonSizePx by remember { mutableStateOf(IntSize.Zero) }
    pressState.AnimateInteractiveChromePressScale(enabled = canClick)
    pressState.AnimateInteractiveChromeDeform(enabled = canClick)
    val elevateTextAction = canClick && pressState.shouldElevate
    val (stableOnClick, _) = rememberStableInteractionHandlers(onClick)
    val dialogTriggerCenter = rememberDialogTriggerCenterHolder()
    val anchoredClick = remember(stableOnClick, dialogTriggerCenter) {
        {
            dialogTriggerCenter.captureForDialog()
            stableOnClick()
        }
    }
    Box(
        modifier = modifier
            .screenControl(cliId, text, text)
            .unifiedHitIf(cliId)
            .trackDialogTriggerCenter(dialogTriggerCenter)
            .onSizeChanged { buttonSizePx = it }
            .unifiedInteractiveChromeElevatedLayer(elevateTextAction)
            .graphicsLayer {
                val scale = pressState.currentAnimatedPressScale
                val deform = pressState.currentAnimatedDeform
                clip = false
                translationX = deform.translationX
                translationY = deform.translationY
                scaleX = scale * deform.scaleX
                scaleY = scale * deform.scaleY
            }
            .unifiedInteractiveChromeTapGestures(
                state = pressState,
                enabled = canClick,
                onClick = anchoredClick,
                contentSize = { buttonSizePx },
                screenSizePx = { screenSizePx },
                deformKind = UnifiedInteractiveChromeDeformKind.TextAction,
                cardClickGate = LocalUnifiedCardClickGate.current,
            )
            .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Text(
                text = displayCopyForUi(text, DisplayTextKind.Button),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}
