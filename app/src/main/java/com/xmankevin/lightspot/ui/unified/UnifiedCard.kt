package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.theme.cardEntryFill
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.theme.opaqueEntryFill
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.chrome.DialogFieldOverflowHost
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeFloatingShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.isPressed
import com.xmankevin.lightspot.ui.unified.chrome.pressStuck
import com.xmankevin.lightspot.ui.unified.glass.LocalOnUnifiedCard
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.LocalUnifiedCardClickGate
import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardClickGate
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeElevatedLayer
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/**
 * 方案 C：卡片不再挂独立 LayerBackdrop。卡内按钮/标签走方案 C 材质、不 live 采样。
 */
@Composable
private fun UnifiedCardContentWithOptionalBackdrop(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalOnUnifiedCard provides true,
        LocalSkipNestedGlassSampling provides true,
    ) {
        content()
    }
}

/**
 * 统一卡片：列表卡片与设置页列表项共用样式（圆角 20.dp、elevation）。
 * 点击缩放/恢复动效与统一按钮一致：150ms 过渡、FastOutSlowInEasing、松手后 120ms 再恢复。
 *
 * 设置页分组规范：组标签与组内第一张卡片上下间距为 6.dp，组标签与卡片左对齐；组内卡片之间无间距。
 *
 * **卡片组圆角规范**（[UnifiedCardGroupPosition]）：
 * - 组内第一张：仅左上、右上圆角（20.dp），无下圆角
 * - 组内中间张：无圆角
 * - 组内最后一张：仅左下、右下圆角（20.dp），无上圆角
 * - 单张或非组内：四角圆角 20.dp
 *
 * **编辑模式过渡规范**：列表项在编辑模式下展示勾选、隐藏右侧操作按钮时，应使用 [AnimatedVisibility]，
 * 约 200ms 淡入淡出 + 水平展开/收起（勾选从左侧、操作按钮从右侧），作为统一卡片在编辑模式下的标准行为。
 *
 * **内容形变过渡规范**：内容变化导致卡片高度变化时，使用 [UnifiedContentSizeAnimationSpec] 做形变过渡；
 * 在卡片组内与组内圆角/位移动画联动，在 Lazy 列表内与 [ListItemPlacementAnimationSpec] 位移动画联动；使用即生效，无需调用方额外配置。
 *
 * **背景色**：使用主题语义色 [LocalCardPanelBackground]（自 1.2.9 固定），与页面背景区分形成层次。
 */
/** 统一卡片圆角；SharedTransition overlay clip 等须与此一致。 */
val UnifiedCardCornerRadius = 20.dp

/** 四角 [UnifiedCardCornerRadius] 的统一卡片形状；正文图片等跟卡片同圆角的内容共用这一份。 */
val UnifiedCardShape = RoundedCornerShape(UnifiedCardCornerRadius)

private val UnifiedCardRadius = UnifiedCardCornerRadius

/** 统一卡片在卡片组中的位置，用于应用组内圆角规范。 */
enum class UnifiedCardGroupPosition {
    /** 单张或非组内：四角圆角 */
    Single,
    /** 组内第一张：仅左上、右上圆角 */
    First,
    /** 组内中间：无圆角 */
    Middle,
    /** 组内最后一张：仅左下、右下圆角 */
    Last
}

/** 根据 index / total 计算统一卡片在组内的位置。 */
fun groupPositionOf(index: Int, total: Int): UnifiedCardGroupPosition =
    when {
        total <= 1 -> UnifiedCardGroupPosition.Single
        index <= 0 -> UnifiedCardGroupPosition.First
        index >= total - 1 -> UnifiedCardGroupPosition.Last
        else -> UnifiedCardGroupPosition.Middle
    }

private fun shapeFor(position: UnifiedCardGroupPosition): RoundedCornerShape =
    when (position) {
        UnifiedCardGroupPosition.Single -> RoundedCornerShape(UnifiedCardRadius)
        UnifiedCardGroupPosition.First -> RoundedCornerShape(
            topStart = UnifiedCardRadius,
            topEnd = UnifiedCardRadius,
            bottomStart = 0.dp,
            bottomEnd = 0.dp
        )
        UnifiedCardGroupPosition.Middle -> RoundedCornerShape(0.dp)
        UnifiedCardGroupPosition.Last -> RoundedCornerShape(
            bottomStart = UnifiedCardRadius,
            bottomEnd = UnifiedCardRadius,
            topStart = 0.dp,
            topEnd = 0.dp
        )
    }

/** 与 [UnifiedContentSizeAnimationSpec] / 列表位移动画同长，避免组内圆角与高度形变、阴影不同步。 */
private val CardRadiusAnimDurationMs: Int = ListItemPlacementDurationMs
private const val CardPressedScale = 0.98f
private const val CardScaleDurationMs = 72
/** 松手回弹与设置页统一卡片一致用 tween，避免 spring 与 LazyColumn/转场同帧时偶发顿挫 */
private const val CardScaleReleaseDurationMs = 120
private const val CardScaleHoldAfterReleaseMs = 28L
/** 未按压时卡片阴影高度；阴影必须带卡片圆角 shape（不带 shape 的 shadowElevation 只在四角出影）。长出层贴回卡片时用同一高度。 */
internal val CardRestingShadowElevation = 2.dp
/** 面板内资讯卡：高于底栏浮动阴影，凸显于半透明面板背板之上。 */
val UnifiedPanelFeedCardShadowElevation = UnifiedChromeFloatingShadowElevation + 4.dp
/** 按压时阴影略增强 */
private val CardPressedShadowElevation = 4.dp
internal val CardShadowAmbientColor = Color(0x20000000)
internal val CardShadowSpotColor = Color(0x33000000)
/** 面板 elevated 资讯卡：略加深 ambient/spot，半透明底板上更易与底板分离。 */
private val PanelElevatedCardShadowAmbientColor = Color(0x38000000)
private val PanelElevatedCardShadowSpotColor = Color(0x52000000)
/** 面板 elevated 资讯卡细描边：与底板再分一层轮廓。 */
private val PanelElevatedCardBorderWidth = 0.5.dp
private val PanelElevatedCardBorderAlpha = 0.28f

/** 面板内 FeedCard 等场景：抬高 resting/pressed 阴影以对齐底栏浮动层次。 */
val LocalUnifiedCardElevatedShadow = compositionLocalOf { false }

/** 统一卡片内主 Row：左侧文案区与右侧开关/箭头等 trailing 固定 8.dp 间距（避免仅用 SpaceBetween 在窄屏贴紧）。 */
val UnifiedCardTextToTrailingSpacing = 8.dp

private val NeverSkipCardMotion: () -> Boolean = { false }

/**
 * 卡片圆角、松手回弹、内容形变是否瞬时完成。组合阶段只读很少翻转的条件；
 * 快速滑动 / 程序化滚动经 [LocalListScrollSignals] 在动画开始、测量或绘制时读取，滑动起停不触发卡片重组。
 */
@Composable
private fun rememberSkipUnifiedCardListMotion(): () -> Boolean {
    val skipHomeColdStart = LocalHomeFeedSkipInitialListAnimations.current
    val paneDrag = LocalAdaptivePaneDrag.current
    val compositionSkip = skipHomeColdStart ||
        LocalAdaptivePaneDragging.current ||
        LocalListUnderOverlayActive.current ||
        (LocalLeftPaneSplitPx.current > 0 && (paneDrag.inProgress() || paneDrag.recentlyIdle())) ||
        LocalPanelOpeningSnapsContentSize.current
    val compositionSkipState = rememberUpdatedState(compositionSkip)
    val scrollSignals = LocalListScrollSignals.current
    return remember(scrollSignals) {
        {
            compositionSkipState.value ||
                scrollSignals.isFastScrolling ||
                scrollSignals.isProgrammaticScrollInProgress
        }
    }
}

@Composable
fun UnifiedCardRow(
    modifier: Modifier = Modifier,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    leading: @Composable RowScope.() -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = verticalAlignment) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = verticalAlignment,
            horizontalArrangement = Arrangement.Start,
            content = leading
        )
        Spacer(Modifier.width(UnifiedCardTextToTrailingSpacing))
        Row(
            verticalAlignment = verticalAlignment,
            horizontalArrangement = Arrangement.End,
            content = trailing
        )
    }
}

@Composable
fun UnifiedCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    /** 可选长按回调；与点击缩放/回弹共用同一套 onPress 驱动，所有使用统一卡片处均有一致的按压缩放与松手回弹效果 */
    onLongClick: (() -> Unit)? = null,
    /** 卡片底色；为 null 时使用 [LocalCardPanelBackground]。在面板内展示时传入页面背景色可与面板底色区分。 */
    containerColor: Color? = null,
    /**
     * 内容高度形变动画；null 时跟随 [LocalHomeFeedSkipInitialListAnimations]（首页冷启动可跳过）。
     * 显式 false 用于首帧落位，true 用于后续内容更新时的平滑高度变化。
     */
    animateContentSize: Boolean? = null,
    /**
     * true：卡片铺满父级给的高度。漂移宫格同一行要等高时用。
     */
    fillIncomingHeight: Boolean = false,
    cliId: String? = null,
    anchorKey: String? = null,
    content: @Composable () -> Unit
) {
    val skipListMotion = rememberSkipUnifiedCardListMotion()
    val entryScope = LocalEntryScope.current
    val rawAnchorKey = anchorKey ?: LocalEntryAnchorKey.current
    val entryAnchorKey = remember(entryScope, rawAnchorKey) {
        rawAnchorKey?.let { EntryAnchorStore.scoped(entryScope, it) }
    }
    val entryAnchorToken = androidx.compose.runtime.remember(entryAnchorKey) {
        entryAnchorKey?.let { EntryAnchorStore.acquire(it) }
    }
    if (entryAnchorKey != null && entryAnchorToken != null) {
        DisposableEffect(entryAnchorKey, entryAnchorToken) {
            onDispose { EntryAnchorStore.scheduleRelease(entryAnchorKey, entryAnchorToken) }
        }
    }
    val radiusSpec = remember(skipListMotion) {
        skippableMotionSpec<androidx.compose.ui.unit.Dp>(
            skip = skipListMotion,
            motion = tween(CardRadiusAnimDurationMs, easing = LinearOutSlowInEasing),
        )
    }
    val topRadius by animateDpAsState(
        targetValue = when (groupPosition) {
            UnifiedCardGroupPosition.Single, UnifiedCardGroupPosition.First -> UnifiedCardRadius
            else -> 0.dp
        },
        animationSpec = radiusSpec,
        label = "cardTopRadius"
    )
    val bottomRadius by animateDpAsState(
        targetValue = when (groupPosition) {
            UnifiedCardGroupPosition.Single, UnifiedCardGroupPosition.Last -> UnifiedCardRadius
            else -> 0.dp
        },
        animationSpec = radiusSpec,
        label = "cardBottomRadius"
    )
    val shape = remember(topRadius, bottomRadius) {
        RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius
        )
    }
    val anchorDensity = androidx.compose.ui.platform.LocalDensity.current
    val dialogTriggerCenter = rememberDialogTriggerCenterHolder()
    // 默认底色是主题里算好的亮/暗入口色。单独传入的底色（选中过渡、面板换底）才在这里混合。
    val entryFill = if (containerColor == null) {
        cardEntryFill()
    } else {
        opaqueEntryFill(containerColor, contentAreaBackground())
    }
    val latestEntryFill = rememberUpdatedState(entryFill)
    var isPressed by remember { mutableStateOf(false) }
    var justClicked by remember { mutableStateOf(false) }
    var wasPressed by remember { mutableStateOf(false) }
    var pressStuck by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(isPressed) {
        if (!isPressed) pressStuck = false
        try {
            if (isPressed) {
                delay(2000)
                pressStuck = true
            }
            if (wasPressed && !isPressed) {
                justClicked = true
                delay(CardScaleHoldAfterReleaseMs)
                justClicked = false
            }
        } catch (e: CancellationException) {
            justClicked = false
            throw e
        } finally {
            wasPressed = isPressed
        }
    }
    val pressing = (isPressed || justClicked) && !pressStuck
    val elevatedShadow = LocalUnifiedCardElevatedShadow.current
    val restingElevation =
        if (elevatedShadow) UnifiedPanelFeedCardShadowElevation else CardRestingShadowElevation
    val pressedElevation =
        if (elevatedShadow) UnifiedPanelFeedCardShadowElevation + 2.dp else CardPressedShadowElevation
    val chromeReleaseSpec = remember(skipListMotion) {
        skippableMotionSpec<Float>(
            skip = skipListMotion,
            motion = tween(CardScaleReleaseDurationMs, easing = FastOutSlowInEasing),
        )
    }
    val chromeDpReleaseSpec = remember(skipListMotion) {
        skippableMotionSpec<androidx.compose.ui.unit.Dp>(
            skip = skipListMotion,
            motion = tween(CardScaleReleaseDurationMs, easing = FastOutSlowInEasing),
        )
    }
    val chromeSpec = when {
        pressing -> tween<Float>(CardScaleDurationMs, easing = FastOutSlowInEasing)
        else -> chromeReleaseSpec
    }
    val chromeDpSpec = when {
        pressing -> tween<androidx.compose.ui.unit.Dp>(CardScaleDurationMs, easing = FastOutSlowInEasing)
        else -> chromeDpReleaseSpec
    }
    val scale by animateFloatAsState(
        targetValue = if (pressing) CardPressedScale else 1f,
        animationSpec = chromeSpec,
        label = "unifiedCardScale"
    )
    val targetShadowElevation = if (pressing) pressedElevation else restingElevation
    // 不用 by：阴影高度只在图层里读，按压 / 回弹期间整张卡（含全部内容）不逐帧重组。
    val shadowElevation = animateDpAsState(
        targetValue = targetShadowElevation,
        animationSpec = chromeDpSpec,
        label = "cardShadowElevation"
    )
    val shadowAmbientColor = if (elevatedShadow) PanelElevatedCardShadowAmbientColor else CardShadowAmbientColor
    val shadowSpotColor = if (elevatedShadow) PanelElevatedCardShadowSpotColor else CardShadowSpotColor
    val latestShadowElevation = rememberUpdatedState(restingElevation)
    val latestShadowAmbient = rememberUpdatedState(shadowAmbientColor)
    val latestShadowSpot = rememberUpdatedState(shadowSpotColor)
    val growSlot = remember { FluxLayoutSlotStore() }
    val anchorRadii = remember { CardAnchorRadiiCache() }
    val cardOrientation = LocalConfiguration.current.orientation
    val entryListId = LocalEntryListId.current
    SideEffect {
        // 底色不等布局：卡片换主题后重新滑进来，首次组合就要登记新色，不能留着上次的旧色。
        if (entryAnchorKey != null) EntryAnchorStore.reportFill(entryAnchorKey, latestEntryFill.value)
        val coords = growSlot.coordinates
        if (entryAnchorKey != null && coords != null && coords.isAttached && cardOrientation != 0) {
            reportCardAnchor(entryAnchorKey, coords, shape, anchorDensity, anchorRadii, entryListId)
        }
    }
    val growView = androidx.compose.ui.platform.LocalView.current
    val cardClickGate = remember { UnifiedCardClickGate() }
    Card(
        modifier = modifier
            .unifiedHitIf(cliId)
            .fillMaxWidth()
            .then(if (fillIncomingHeight) Modifier.fillMaxHeight() else Modifier.wrapContentHeight())
            .then(
                when (animateContentSize) {
                    false -> Modifier
                    true -> Modifier.unifiedSkippableContentSize(UnifiedContentSizeAnimationSpec, NeverSkipCardMotion)
                    null -> Modifier.unifiedSkippableContentSize(UnifiedContentSizeAnimationSpec, skipListMotion)
                }
            )
            // 长出源取卡片静止时的布局位置：在本卡按压缩放 / 抬起之前量，收回才落回真实卡片。
            .onGloballyPositioned { coords ->
                growSlot.coordinates = coords
                reportCardAnchor(entryAnchorKey, coords, shape, anchorDensity, anchorRadii, entryListId)
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                clip = false
            }
            .graphicsLayer {
                // 与 Modifier.shadow 同一套参数：同形状、同颜色、不裁切。
                this.shadowElevation = shadowElevation.value.toPx()
                this.shape = shape
                clip = false
                ambientShadowColor = shadowAmbientColor
                spotShadowColor = shadowSpotColor
            }
            .then(
                if (elevatedShadow) {
                    Modifier.unifiedAntiAliasedBorder(
                        width = PanelElevatedCardBorderWidth,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = PanelElevatedCardBorderAlpha),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .unifiedInteractiveChromeElevatedLayer(pressing)
            .trackDialogTriggerCenter(dialogTriggerCenter)
            // 卡内任何一次点击（卡片自己或卡内按钮接手）都记下整张卡，页从这张卡长出、收回这张卡。
            .pointerInput(shape) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val slop = viewConfiguration.touchSlop
                    val cardAtDown = growSlot.coordinates?.takeIf { it.isAttached }?.positionInWindowByCoordinateChain()
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes
                            .firstOrNull { it.id == down.id } ?: break
                        // 上一页还在长出时卡片自己在动：手指相对卡片的位移要扣掉卡片的位移，才是手指真的滑了多少。
                        val cardNow = growSlot.coordinates?.takeIf { it.isAttached }?.positionInWindowByCoordinateChain()
                        val cardDrift = if (cardAtDown != null && cardNow != null) cardNow - cardAtDown else Offset.Zero
                        if ((change.position + cardDrift - down.position).getDistance() > slop) break
                        if (!change.pressed) {
                            FluxGrowOriginStore.capture(
                                growSlot.coordinates,
                                growView.width.toFloat(),
                                growView.height.toFloat(),
                                shape = shape,
                                density = this@pointerInput,
                                fill = latestEntryFill.value,
                                shadowElevation = latestShadowElevation.value,
                                shadowAmbient = latestShadowAmbient.value,
                                shadowSpot = latestShadowSpot.value,
                            )
                            FluxGrowOriginStore.noteOpenedAnchor(entryAnchorKey)
                            break
                        }
                    }
                }
            }
            .pointerInput(onClick, onLongClick, cardClickGate) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        try { awaitRelease() } finally { isPressed = false }
                    },
                    onTap = {
                        if (!cardClickGate.shouldAllowClick()) return@detectTapGestures
                        dialogTriggerCenter.captureForDialog()
                        scope.launch {
                            delay(CardScaleHoldAfterReleaseMs)
                            withFrameNanos { }
                            if (cardClickGate.shouldAllowClick()) {
                                onClick()
                            }
                        }
                    },
                    onLongPress = {
                        if (cardClickGate.shouldAllowClick()) {
                            onLongClick?.invoke()
                        }
                    },
                )
            },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor ?: LocalCardPanelBackground.current),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (groupPosition == UnifiedCardGroupPosition.Middle || groupPosition == UnifiedCardGroupPosition.Last) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
            UnifiedCardContentWithOptionalBackdrop {
                CompositionLocalProvider(LocalUnifiedCardClickGate provides cardClickGate) {
                    TextFieldHandleOverlayHost(Modifier.fillMaxWidth()) {
                        DialogFieldOverflowHost(Modifier.fillMaxWidth()) {
                            // 卡内多个顶层子项须竖排，宿主是 Box，不得让它们叠在一起。
                            Column { content() }
                        }
                    }
                }
            }
        }
    }
}

/** 带出现/消失动画的统一卡片：使用 [UnifiedEnterTransition] / [UnifiedExitTransition]，与全局淡入淡出一致。用于列表项动态增删时。 */
@Composable
fun UnifiedCardAnimatedVisibility(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    onLongClick: (() -> Unit)? = null,
    cliId: String? = null,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = UnifiedEnterTransition,
        exit = UnifiedExitTransition,
        label = "UnifiedCardAnimatedVisibility"
    ) {
        UnifiedCard(onClick = onClick, modifier = modifier, groupPosition = groupPosition, onLongClick = onLongClick, cliId = cliId, content = content)
    }
}

/**
 * 仅容器样式的统一卡片（无点击），用于需要自定义点击区域的场景（如 FeedCard 内层）。
 * [groupPosition] 用于卡片组圆角规范，默认 [UnifiedCardGroupPosition.Single]。
 * [containerColor] 为 null 时使用 [LocalCardPanelBackground]；在面板内展示时传入页面背景色可与面板底色区分。
 */
@Composable
fun UnifiedCardContainer(
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    containerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val skipListMotion = rememberSkipUnifiedCardListMotion()
    val radiusSpec = remember(skipListMotion) {
        skippableMotionSpec<androidx.compose.ui.unit.Dp>(
            skip = skipListMotion,
            motion = tween(CardRadiusAnimDurationMs, easing = LinearOutSlowInEasing),
        )
    }
    val topRadius by animateDpAsState(
        targetValue = when (groupPosition) {
            UnifiedCardGroupPosition.Single, UnifiedCardGroupPosition.First -> UnifiedCardRadius
            else -> 0.dp
        },
        animationSpec = radiusSpec,
        label = "cardContainerTopRadius"
    )
    val bottomRadius by animateDpAsState(
        targetValue = when (groupPosition) {
            UnifiedCardGroupPosition.Single, UnifiedCardGroupPosition.Last -> UnifiedCardRadius
            else -> 0.dp
        },
        animationSpec = radiusSpec,
        label = "cardContainerBottomRadius"
    )
    val shape = remember(topRadius, bottomRadius) {
        RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius
        )
    }
    val elevatedShadow = LocalUnifiedCardElevatedShadow.current
    val restingElevation =
        if (elevatedShadow) UnifiedPanelFeedCardShadowElevation else CardRestingShadowElevation
    Card(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .unifiedSkippableContentSize(UnifiedContentSizeAnimationSpec, skipListMotion)
            .shadow(
                elevation = restingElevation,
                shape = shape,
                clip = false,
                ambientColor = if (elevatedShadow) PanelElevatedCardShadowAmbientColor else CardShadowAmbientColor,
                spotColor = if (elevatedShadow) PanelElevatedCardShadowSpotColor else CardShadowSpotColor,
            )
            .then(
                if (elevatedShadow) {
                    Modifier.unifiedAntiAliasedBorder(
                        width = PanelElevatedCardBorderWidth,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = PanelElevatedCardBorderAlpha),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            ),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor ?: LocalCardPanelBackground.current),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (groupPosition == UnifiedCardGroupPosition.Middle || groupPosition == UnifiedCardGroupPosition.Last) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
            UnifiedCardContentWithOptionalBackdrop {
                TextFieldHandleOverlayHost(Modifier.fillMaxWidth()) {
                    DialogFieldOverflowHost(Modifier.fillMaxWidth()) {
                        Column { content() }
                    }
                }
            }
        }
    }
}
