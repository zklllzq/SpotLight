package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.chrome.GradientCardChromeFrostedBackground
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardGlassBorder
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromePressGlowComposition
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeClipEscapeState
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeActive
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeOverlays
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedTopBarSelectableChromeShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedTopBarUnselectedChromeTintLight
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.gradientCardFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.onTopBarSelectableChromeSurface
import com.xmankevin.lightspot.ui.unified.chrome.rememberStableInteractionHandlers
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeLayout
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagInteractiveChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagOwnsClipEscapeVisual
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagShouldPublishClipEscape
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableFrostedBarColor
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalOnGradientCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeForeground
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
import com.xmankevin.lightspot.ui.unified.chrome.trackUnifiedInteractiveChromeLayout
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeElevatedLayer
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableChromeShadow
import com.xmankevin.lightspot.ui.unified.chrome.usesLiveBlurSampling
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeTapGestures
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/** 统一标签尺寸：Normal 为默认，Large 为关注主题等场景的大尺寸。 */
enum class UnifiedTagSize(
    val radius: Dp,
    val paddingH: Dp,
    val paddingV: Dp,
    val iconSize: Dp,
    val trailingIconExtra: Dp
) {
    Normal(12.dp, 8.dp, 4.dp, 12.dp, 4.dp),
    // Large 标签整体保持 1.3.1 的高度与留白，但 trailing icon 使用略小尺寸，避免在搜索历史等场景过于抢眼
    Large(24.dp, 16.dp, 8.dp, 18.dp, 4.dp)
}

internal val UnifiedTagSpacing = 4.dp

/**
 * 页内可交互标签走液态玻璃（须在 layerBackdrop 外，非页采样源内）。
 *
 * 弹窗 / 面板 [LocalOverlayChromeHost] 内禁止 frosted（方案 C 材质会洗白选中态）。
 * 浮层内 Large 筛选标签用实色 + 顶栏同高/描边/阴影，不改全局玻璃材质。
 */
@Composable
internal fun unifiedTagUsesFrostedChrome(isInteractive: Boolean): Boolean {
    if (!isInteractive) return false
    if (LocalOverlayChromeHost.current) return false
    return unifiedLiquidGlassPipelineActive()
}

/**
 * 顶栏筛选 Large 标签选中色：与 [UnifiedTopBarFilterTagRow] 同源。
 * 选中 primary / onPrimary；未选 primaryContainer 0.9 + onPrimaryContainer（亮色 Large 再走组件内未选 tint）。
 */
@Composable
fun unifiedTopBarFilterLargeTagColors(selected: Boolean): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return if (selected) {
        scheme.primary to scheme.onPrimary
    } else {
        scheme.primaryContainer.copy(alpha = 0.9f) to scheme.onPrimaryContainer
    }
}

/** 标签毛玻璃 scrim：保留 frosted；选中态提高 scrim（低透明度/高不透明度）使主题色更实。 */
@Composable
internal fun unifiedTagFrostedScrimAlpha(selected: Boolean = false): Float =
    if (selected) {
        // 选中标签（primary 底）：高 scrim 保持主题色饱满，blur/lens 在边缘仍可见
        if (isSystemInDarkTheme()) 0.88f else 0.92f
    } else {
        if (isSystemInDarkTheme()) 0.18f else 0.26f
    }

/** 同一行并排多个 [UnifiedTag] 时的间距。 */
val UnifiedTagRowSpacing = UnifiedTagSpacing

/** 统一标签显示/消失动画时长，与列表位移动画一致（TagFlowContentSizeAnimMs） */
private val TagVisibilityAnimMs: Int get() = TagFlowContentSizeAnimMs
/** 进入动画延迟（ms），与退出重叠形成交叉淡入淡出，减轻替换时的闪变 */
private const val TagVisibilityEnterDelayMs = 80

/**
 * 为统一标签提供显示/消失及布局位移的动画包装。用于 FlowRow 等动态标签列表：子项进入时淡入+缩放，容器需配合 [Modifier.animateContentSize] 使移除时其余项平滑位移。
 * 进入动画略延迟以与退出重叠，替换时呈现交叉淡入淡出而非闪变。
 * [key] 用于稳定标识该项，列表变化时新项播进入动画。
 */
@Composable
fun UnifiedTagWithVisibilityAnimation(
    key: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.animation.AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        modifier = modifier,
        visible = true,
        enter = fadeIn(
            animationSpec = tween(TagVisibilityAnimMs, delayMillis = TagVisibilityEnterDelayMs, easing = LinearOutSlowInEasing),
        ),
        exit = fadeOut(animationSpec = tween(TagVisibilityAnimMs, easing = LinearOutSlowInEasing)),
        content = content
    )
}

/**
 * 统一标签：用于列表卡片「已读」「已收藏」、历史搜索词、文章页收藏后生成的标签等。
 * 支持可选 leading icon、可选 trailing icon（如删除）、点击区域。支持 Normal / Large 尺寸。
 * [trailingCount] 若非 null，在主题文字右侧显示「 +N」，字体更小、颜色参考卡片描述（onSurfaceVariant）。
 * [trailingIconTint]、[trailingIconSize] 可选，不传则与主文字同色、使用尺寸规范中的 icon 大小。
 * [displayOnly] 为 true 时仅静态展示：无按压缩放，颜色与尺寸变化不使用过渡动画（用于文章页 AI 速览元信息等纯展示位）。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun UnifiedTag(
    text: String,
    modifier: Modifier = Modifier,
    size: UnifiedTagSize = UnifiedTagSize.Normal,
    /** 非 null 时用 [unifiedTopBarFilterLargeTagColors]，调用方不必再传 container/content。 */
    selected: Boolean? = null,
    trailingCount: Int? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    trailingIconTint: Color? = null,
    trailingIconSize: Dp? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onTrailingClick: (() -> Unit)? = null,
    displayOnly: Boolean = false,
    /** 渐变摘要/分流卡未选标签：与按钮同链方案 C 材质，不 live 采样。 */
    useGradientCardFrostedBackground: Boolean = false,
    /** [UnifiedChromeProfile.DenseTag]：Large 标签 tint-only，不 live blur 采样。 */
    chromeProfile: UnifiedChromeProfile = UnifiedChromeProfile.Default,
    cliId: String? = null,
    trailingCliId: String? = null,
    /**
     * 宫格选项：铺满父级给定的宽高，文字居中，整面可点。
     * 弹窗里的 ClipEscape 占位默认只包住文字，单字会缩成很难点的小钮。
     */
    fillCell: Boolean = false,
) {
    val skipHomeListAppearMotion = LocalHomeFeedSkipInitialListAnimations.current
    val skipAppearMotion = skipDenseTagColorAndSizeMotion(
        homeFeedSkipInitial = skipHomeListAppearMotion,
        denseTagAppearHold = LocalDenseTagAppearMotionHold.current,
    )
    val effectiveDisplayOnly = displayOnly
    val scheme = MaterialTheme.colorScheme
    val isLight = !isSystemInDarkTheme()
    val overlayFilterLarge = selected != null && LocalOverlayChromeHost.current
    val (requestedContainerColor, requestedContentColor) = when {
        selected == true -> unifiedTopBarFilterLargeTagColors(true)
        selected == false && overlayFilterLarge ->
            // 浮层未选：中性 frosted 底，去掉 primaryContainer / #D6E0F0 主题罩
            frostedChromeBarColor() to scheme.onSurface
        selected == false -> unifiedTopBarFilterLargeTagColors(false)
        else -> containerColor to contentColor
    }
    val defaultUnselectedPrimary = scheme.primaryContainer.copy(alpha = 0.9f)
    val defaultUnselectedSecondary = scheme.secondaryContainer.copy(alpha = 0.9f)
    val defaultContentPrimary = scheme.onPrimaryContainer
    val defaultContentSecondary = scheme.onSecondaryContainer
    // 大尺寸亮色未选：使用 #D6E0F0 与页面背景/顶栏区分；暗色使用 primaryContainer/secondaryContainer（与关注主题设置页一致）
    // 非大尺寸：亮色 #D6E0F0；暗色与图中大尺寸未选（如「AI竞赛」）一致，使用 secondaryContainer，使小标签与分页下方大标签底色统一
    val effectiveContainerColor = when {
        size == UnifiedTagSize.Normal && requestedContainerColor == defaultUnselectedPrimary ->
            if (isLight) Color(0xFFD6E0F0) else defaultUnselectedSecondary
        size == UnifiedTagSize.Normal && requestedContainerColor == defaultUnselectedSecondary ->
            if (isLight) Color(0xFFD6E0F0) else defaultUnselectedSecondary
        size == UnifiedTagSize.Large && isLight &&
            (requestedContainerColor == defaultUnselectedPrimary || requestedContainerColor == defaultUnselectedSecondary) ->
            UnifiedTopBarUnselectedChromeTintLight
        else -> requestedContainerColor
    }
    val effectiveContentColor = when {
        size == UnifiedTagSize.Normal && requestedContainerColor == defaultUnselectedPrimary && requestedContentColor == defaultContentPrimary ->
            if (isLight) scheme.onSurface else defaultContentSecondary
        size == UnifiedTagSize.Normal && requestedContainerColor == defaultUnselectedSecondary && requestedContentColor == defaultContentSecondary -> scheme.onSurface
        size == UnifiedTagSize.Large && requestedContainerColor != scheme.primary &&
            (requestedContainerColor == defaultUnselectedPrimary || requestedContainerColor == defaultUnselectedSecondary) -> scheme.onSurface
        else -> requestedContentColor
    }
    val colorAnimSpec = if (effectiveDisplayOnly || skipAppearMotion) {
        TweenSpec<Color>(durationMillis = 0, easing = FastOutSlowInEasing)
    } else {
        tween(200, easing = FastOutSlowInEasing)
    }
    val animatedContainerColor by animateColorAsState(
        targetValue = effectiveContainerColor,
        animationSpec = colorAnimSpec,
        label = "tagContainer"
    )
    val animatedContentColor by animateColorAsState(
        targetValue = effectiveContentColor,
        animationSpec = colorAnimSpec,
        label = "tagContent"
    )
    val isPrimarySelection =
        requestedContainerColor == scheme.primary && requestedContentColor == scheme.onPrimary
    val useGradientCardFrostedBg =
        useGradientCardFrostedBackground && LocalOnGradientCard.current
    val chromeTuning = remember(size, useGradientCardFrostedBg) {
        unifiedTagInteractiveChromeTuning(
            size = size,
            gradientCardFrosted = useGradientCardFrostedBg,
        )
    }
    val chromeSpec = remember(chromeTuning) {
        UnifiedInteractiveChromeProfile.SelectableTag.resolveSpec(chromeTuning)
    }
    val pressState = rememberUnifiedInteractiveChromeState()
    val chromeLayout = rememberUnifiedInteractiveChromeLayout()
    val isInteractive = !effectiveDisplayOnly && (onClick != null || onLongClick != null)
    val (stableTagOnClick, stableTagOnLongClick) = rememberStableInteractionHandlers(
        onClick = onClick ?: {},
        onLongClick = onLongClick,
    )
    val dialogTriggerCenter = rememberDialogTriggerCenterHolder()
    val anchoredTagClick = remember(stableTagOnClick, dialogTriggerCenter) {
        {
            dialogTriggerCenter.captureForDialog()
            stableTagOnClick()
        }
    }
    val isTopBarFilterLargeTag = selected != null && size == UnifiedTagSize.Large
    val useFrostedTagChrome = unifiedTagUsesFrostedChrome(isInteractive) &&
        chromeProfile.usesLiveBlurSampling()
    val shape = RoundedCornerShape(size.radius)
    val onTopBarSelectableChrome = onTopBarSelectableChromeSurface()
    val filterLargeSolidChrome = isTopBarFilterLargeTag && !useFrostedTagChrome
    val resolvedModifier = if (isTopBarFilterLargeTag) {
        modifier.height(TopBarHomeSearchRowHeight)
    } else {
        modifier
    }
    val topBarChromeBorderColor = unifiedInteractiveChromeBorderColor()
    // 阴影挂在标签自己身上，和筛选胶囊同一条。外置到列表外会晚一帧，横滑时阴影拖在标签后面。
    val tagShadowModifier = when {
        !isInteractive || useGradientCardFrostedBg -> Modifier
        size == UnifiedTagSize.Large && (onTopBarSelectableChrome || filterLargeSolidChrome) ->
            Modifier.unifiedTopBarSelectableChromeShadow(shape)
        else -> {
            val shadowElevation = if (size == UnifiedTagSize.Large) {
                UnifiedTopBarSelectableChromeShadowElevation
            } else {
                3.dp
            }
            Modifier.shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color(0x20000000),
                spotColor = Color(0x33000000),
            )
        }
    }
    val chromeTransformModifier = if (isInteractive) Modifier
        .unifiedInteractiveChromeOuterTransform(pressState, enabled = true, spec = chromeSpec, elevateEnabled = false)
        else Modifier
    // settle 窗口替代 scale 阈值：松手后保持 elevated 覆盖 underdamped spring 全程，
    // 避免 spring 尾声 scale 多次振荡跨越阈值 → elevate 多次翻转 → zIndex 闪。
    // 同时 settle 期间提高未选中 scrim 增强遮挡被覆盖组件。
    var isSettling by remember { mutableStateOf(false) }
    LaunchedEffect(pressState.isFingerDown, isInteractive) {
        if (!isInteractive) return@LaunchedEffect
        if (pressState.isFingerDown) {
            isSettling = true
        } else if (isSettling) {
            delay(UnifiedInteractiveChromeGlowReleaseMs.toLong())
            isSettling = false
        }
    }
    val elevated = isInteractive && (pressState.isFingerDown || isSettling)
    // elevatedLayer 分离到 TagVisualRow 外层：zIndex 变化不触发 frosted Box 内 glass 重组（防闪动）
    val elevateTag = elevated
    val clipEscapeState = LocalUnifiedInteractiveChromeClipEscapeState.current
    val clipEscapeId = remember { Any() }
    // 须含松手 spring 回弹全程（scale/位移未归零），否则 Host 被拆掉后占位无 OuterTransform → 无回弹
    val ownsClipEscape = unifiedTagOwnsClipEscapeVisual(
        activeEscapeId = clipEscapeState?.active?.id,
        selfEscapeId = clipEscapeId,
    )
    val shouldPublishClipEscape = unifiedTagShouldPublishClipEscape(
        elevated = elevated,
        isFingerDown = pressState.isFingerDown,
        activeEscapeId = clipEscapeState?.active?.id,
        selfEscapeId = clipEscapeId,
    )
    // 仅「占有逃逸层」时 hideVisual；settle 中被后手抢走则内联继续画光晕，禁止空窗闪
    val hideForClipEscape = ownsClipEscape
    fun tagSurfaceModifier(frostedChrome: Boolean): Modifier = Modifier
        .then(
            if (!frostedChrome) {
                if (isInteractive) {
                    Modifier.background(animatedContainerColor, shape)
                } else {
                    Modifier.unifiedAntiAliasedClip(shape).background(animatedContainerColor)
                }
            } else {
                Modifier.unifiedAntiAliasedClip(shape)
            },
        )
        .then(
            if (size == UnifiedTagSize.Large && isInteractive && !frostedChrome) {
                if (onTopBarSelectableChrome || filterLargeSolidChrome) {
                    Modifier.unifiedAntiAliasedBorder(
                        UnifiedButtonBorderWidth,
                        topBarChromeBorderColor,
                        shape,
                    )
                } else {
                    Modifier.unifiedAntiAliasedBorder(1.dp, Color.White.copy(alpha = 0.18f), shape)
                }
            } else {
                Modifier
            },
        )
        .padding(
            horizontal = if (fillCell) 8.dp else size.paddingH,
            vertical = if (fillCell) 0.dp else size.paddingV,
        )
        .then(
            when {
                effectiveDisplayOnly -> Modifier
                skipAppearMotion -> Modifier.animateContentSize(animationSpec = tween(durationMillis = 0))
                else -> Modifier.animateContentSize(animationSpec = tween(TagFlowContentSizeAnimMs, easing = FastOutSlowInEasing))
            },
        )
    val mainModifier = if (!isInteractive) {
        Modifier.unifiedHitIf(cliId)
    } else {
        Modifier.unifiedHitIf(cliId)
            .trackUnifiedInteractiveChromeLayout(chromeLayout)
            .trackDialogTriggerCenter(dialogTriggerCenter)
            .unifiedInteractiveChromeTapGestures(
                state = pressState,
                spec = chromeSpec,
                enabled = true,
                onClick = anchoredTagClick,
                layout = chromeLayout,
                onLongClick = stableTagOnLongClick,
            )
    }

    @Composable
    fun TagVisualRow(
        hideVisual: Boolean,
        applyScale: Boolean,
        receiveInput: Boolean,
        rowModifier: Modifier = Modifier,
        elevateModifier: Modifier = Modifier,
    ) {
        // 占位层 / 浮层内：overlay 走窗口 blur + tint；页内走 Haze 采样。
        val showTagFrosted = when {
            useGradientCardFrostedBg -> true
            else -> useFrostedTagChrome
        }
        val enableTagFrostedBlur = showTagFrosted &&
            !LocalOverlayChromeHost.current &&
            (useGradientCardFrostedBg || !LocalInsidePageHazeSource.current)
        // 渐变卡 frosted 分支已有 GradientCardChromeFrostedBackground 作背景，
        // tagRow 不需额外 animatedContainerColor solid background（否则选中/未选中切换时动画中间色透出）。
        val surfaceModifier = tagSurfaceModifier(showTagFrosted || useGradientCardFrostedBg)
        val visualModifier = when {
            hideVisual -> Modifier.graphicsLayer { alpha = 0f; clip = false }
            applyScale -> chromeTransformModifier
            else -> Modifier
        }
        val showChromeOverlays = isInteractive && !hideVisual && applyScale
        val outerModifier = rowModifier.then(visualModifier)
        // 外层 Box 含 elevatedLayer（zIndex 变化隔离在此层，不触发分支 Box 内 frosted glass 重组 → 防闪动）
        Box(
            modifier = elevateModifier
                .graphicsLayer { clip = false },
        ) {
        val tagRow: @Composable (Modifier) -> Unit = { rowMod ->
            // 宫格：整格是热区，文字居中；普通标签：热区只包文字与 leading icon（trailing 另有删除热区）。
            val cellWidth = if (fillCell) Modifier.fillMaxWidth() else Modifier
            val hit = if (receiveInput) mainModifier else Modifier
            val arrangement = if (fillCell) Arrangement.Center else Arrangement.spacedBy(UnifiedTagSpacing)
            // fillMaxHeight：父级若固定行高（顶栏 40dp），底板铺满与 Capsule 同高，避免内容顶对齐导致底边距偏大
            Row(
                modifier = rowMod
                    .fillMaxHeight()
                    .then(cellWidth)
                    .then(if (fillCell) hit else Modifier)
                    .then(surfaceModifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = arrangement,
            ) {
                Row(
                    modifier = (if (fillCell) Modifier else hit).then(cellWidth),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = arrangement,
                ) {
                    leadingIcon?.let { icon ->
                        val leadingIconSize = when (size) {
                            UnifiedTagSize.Large -> 16.dp
                            else -> size.iconSize
                        }
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(leadingIconSize),
                            tint = animatedContentColor,
                        )
                    }
                    Text(
                        text = displayCopyForUi(text, DisplayTextKind.Tag),
                        style = if (size == UnifiedTagSize.Large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                        color = animatedContentColor,
                        textAlign = TextAlign.Center,
                        maxLines = if (fillCell) 1 else Int.MAX_VALUE,
                        softWrap = !fillCell,
                    )
                    if (trailingCount != null) {
                        if (skipAppearMotion) {
                            Text(
                                text = " +$trailingCount",
                                style = if (size == UnifiedTagSize.Large) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                                color = animatedContentColor.copy(alpha = 0.88f),
                                modifier = Modifier.padding(start = UnifiedTagSpacing),
                            )
                        } else {
                            AnimatedContent(
                                targetState = trailingCount,
                                transitionSpec = {
                                    (slideInVertically { h -> h / 4 } + fadeIn()).togetherWith(slideOutVertically { h -> -h / 4 } + fadeOut())
                                },
                                label = "tagTrailingCount",
                            ) { count ->
                                Text(
                                    text = " +$count",
                                    style = if (size == UnifiedTagSize.Large) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                                    color = animatedContentColor.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(start = UnifiedTagSpacing),
                                )
                            }
                        }
                    }
                }
                if (receiveInput) {
                    trailingIcon?.let { icon ->
                        val trailTint = trailingIconTint ?: animatedContentColor
                        val trailSize = trailingIconSize ?: (size.iconSize + size.trailingIconExtra)
                        Icon(
                            icon,
                            contentDescription = "删除",
                            modifier = Modifier
                                .unifiedHitIf(trailingCliId)
                                .size(trailSize)
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = { onTrailingClick?.invoke() },
                                ),
                            tint = trailTint,
                        )
                    }
                } else {
                    trailingIcon?.let { icon ->
                        val trailTint = trailingIconTint ?: animatedContentColor
                        val trailSize = trailingIconSize ?: (size.iconSize + size.trailingIconExtra)
                        Icon(
                            icon,
                            contentDescription = "删除",
                            modifier = Modifier.size(trailSize),
                            tint = trailTint,
                        )
                    }
                }
            }
        }
        if (useGradientCardFrostedBg) {
            // 选中态：primary barColor + 高 scrim 保留识别度；未选中：白罩透渐变
            val frostedBarColor = if (isPrimarySelection) scheme.primary else Color.White
            val frostedScrimAlpha = if (isPrimarySelection) {
                if (isSystemInDarkTheme()) 0.88f else 0.92f
            } else {
                gradientCardFrostedScrimAlpha()
            }
            Box(
                modifier = outerModifier
                    .graphicsLayer { clip = false },
            ) {
                GradientCardChromeFrostedBackground(
                    shape = shape,
                    modifier = Modifier.matchParentSize(),
                    borderColor = GradientCardGlassBorder,
                    barColor = frostedBarColor,
                    scrimAlpha = frostedScrimAlpha,
                )
                if (showChromeOverlays) {
                    UnifiedInteractiveChromeOverlays(
                        state = pressState,
                        shape = shape,
                        spec = chromeSpec,
                        onGradientChrome = true,
                        pressGlowComposition = InteractiveChromePressGlowComposition.WhenActive,
                    )
                }
                tagRow(Modifier)
            }
        } else if (showTagFrosted) {
            // 已选必须走 SelectedTag / PanelSelectedTag：Default 的 scrimFactor 会压淡主题色
            Box(
                modifier = outerModifier
                    .then(tagShadowModifier)
                    .graphicsLayer { clip = false },
            ) {
                if (onTopBarSelectableChrome) {
                    UnifiedTopBarSelectableChromeBackgroundLayer(
                        modifier = Modifier.matchParentSize(),
                        shape = shape,
                        barColor = if (isPrimarySelection) {
                            animatedContainerColor
                        } else {
                            unifiedTopBarSelectableFrostedBarColor()
                        },
                        scrimAlpha = unifiedTagFrostedScrimAlpha(selected = isPrimarySelection),
                        useBackdropHazeChain = enableTagFrostedBlur,
                        style = if (isPrimarySelection) {
                            LiquidGlassSolutionCStyle.SelectedTag
                        } else {
                            LiquidGlassSolutionCStyle.Default
                        },
                        borderColor = topBarChromeBorderColor,
                    )
                    UnifiedTopBarSelectableChromeForeground(
                        shape = shape,
                        borderColor = topBarChromeBorderColor,
                        // 标签 glass 底已有 lens 缘光；勿再叠 capsule 级 overlay，否则会过厚。
                        includeEdgeLighting = false,
                    )
                } else {
                    UnifiedChromeGlassBackground(
                        modifier = Modifier.matchParentSize(),
                        shape = shape,
                        barColor = animatedContainerColor,
                        borderColor = scheme.outlineVariant.copy(alpha = 0.7f),
                        scrimAlpha = unifiedTagFrostedScrimAlpha(selected = isPrimarySelection),
                        useBackdropHazeChain = enableTagFrostedBlur,
                        style = when {
                            isPrimarySelection && LocalOverlayChromeHost.current ->
                                LiquidGlassSolutionCStyle.PanelSelectedTag
                            isPrimarySelection -> LiquidGlassSolutionCStyle.SelectedTag
                            LocalOverlayChromeHost.current -> LiquidGlassSolutionCStyle.PanelTag
                            else -> LiquidGlassSolutionCStyle.Default
                        },
                    )
                }
                if (showChromeOverlays) {
                    UnifiedInteractiveChromeOverlays(
                        state = pressState,
                        shape = shape,
                        spec = chromeSpec,
                        pressGlowComposition = InteractiveChromePressGlowComposition.WhenActive,
                    )
                }
                tagRow(modifier)
            }
        } else {
            Box(modifier = outerModifier.then(tagShadowModifier)) {
                tagRow(Modifier)
                if (showChromeOverlays) {
                    UnifiedInteractiveChromeOverlays(
                        state = pressState,
                        shape = shape,
                        spec = chromeSpec,
                        pressGlowComposition = InteractiveChromePressGlowComposition.WhenActive,
                    )
                }
            }
        }
        } // 外层 elevate Box 闭合
    }

    if (!isInteractive) {
        TagVisualRow(
            hideVisual = false,
            applyScale = false,
            receiveInput = false,
            rowModifier = resolvedModifier,
            elevateModifier = Modifier,
        )
    } else if (clipEscapeState != null) {
        // 树内裁切逃逸：占位手势 + 内联 OuterTransform（同一套底层积木）；逃逸可见层由 ClipEscapeHost 外画。
        // 单槽所有权：仅占有者 hideVisual；光晕 settle 未完点下一个时，上一个退回内联，禁止空窗闪。
        var tagCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        Box(
            modifier = resolvedModifier
                .unifiedInteractiveChromeElevatedLayer(elevated)
                .onGloballyPositioned { tagCoordinates = it },
            contentAlignment = Alignment.CenterStart,
        ) {
            TagVisualRow(
                hideVisual = hideForClipEscape,
                applyScale = !hideForClipEscape,
                receiveInput = true,
                rowModifier = if (fillCell) Modifier.fillMaxSize() else Modifier.fillMaxHeight(),
                elevateModifier = Modifier,
            )
        }
        val density = LocalDensity.current
        SideEffect {
            val coords = tagCoordinates
            if (shouldPublishClipEscape && coords != null && coords.isAttached) {
                val placeholderWidthPx = coords.size.width
                val placeholderHeightPx = coords.size.height
                clipEscapeState.publish(
                    UnifiedInteractiveChromeClipEscapeActive(
                        id = clipEscapeId,
                        tagCoordinates = coords,
                        content = {
                            TagVisualRow(
                                hideVisual = false,
                                applyScale = true,
                                receiveInput = false,
                                rowModifier = if (fillCell) {
                                    Modifier.size(
                                        width = with(density) { placeholderWidthPx.toDp() },
                                        height = with(density) { placeholderHeightPx.toDp() },
                                    )
                                } else {
                                    Modifier.height(with(density) { placeholderHeightPx.toDp() })
                                },
                                elevateModifier = Modifier.unifiedInteractiveChromeElevatedLayer(elevateTag),
                            )
                        },
                    ),
                )
            } else if (!elevated && clipEscapeState.active?.id == clipEscapeId) {
                clipEscapeState.publish(null)
            }
        }
        DisposableEffect(clipEscapeId, clipEscapeState) {
            onDispose {
                if (clipEscapeState.active?.id == clipEscapeId) {
                    clipEscapeState.publish(null)
                }
            }
        }
    } else {
        // 无 ClipEscape：内联 OuterTransform（同一套底层积木）。
        // Tag 无外层 Box 壳，Host Composable 多一层 Box 改变 layout/重组结构导致闪/颜色/高度；
        // Tag 统一架构 = 用同一套底层积木（OuterTransform/TapGestures/Overlays），非必须调 Host Composable。
        TagVisualRow(
            hideVisual = false,
            applyScale = true,
            receiveInput = true,
            rowModifier = resolvedModifier,
            elevateModifier = Modifier.unifiedInteractiveChromeElevatedLayer(elevateTag),
        )
    }
}
