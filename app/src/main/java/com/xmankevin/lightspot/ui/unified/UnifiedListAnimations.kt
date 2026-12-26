package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
/** 列表/卡片位移动画时长（ms），偏长以体现顺滑、避免「傻快」感。 */
const val ListItemPlacementDurationMs = 320

/**
 * 在 [ListItemPlacementDurationMs] 之后额外保持首页「跳过 Lazy 出现形变」的时长（ms），
 * 使首批 AI 速览、分流角标与卡片内容写入时仍走瞬时布局，减轻冷启动后约 1.5s 内（与最短窗口对齐）的跳变感。
 */
const val HomeFeedColdStartExtraMotionSkipMs = 1200

/** 搜索模式下列表项位移动画时长（ms），在顺滑与性能间折中，使关键词变化时卡片位移效果可见。 */
const val ListItemPlacementDurationMsSearch = 240

internal const val ListItemPlacementDurationMsReduced = 180
internal const val ListItemPlacementDurationMsSearchReduced = 160

val LocalProgrammaticScrollInProgress = compositionLocalOf { false }

/**
 * 首页 LazyColumn 子树内为 **true** 时：应跳过 Lazy 项淡入/位移动画（placement/fade 用 0ms），
 * 且摘要正文区、AI 分流列表区等收起高度与展开钮 alpha 不使用缓动，避免冷启动首屏与首批数据到达叠加大面积 tween 导致掉帧。
 * 默认 **false**（其它页面不受影响）；由 [com.xmankevin.lightspot.ui.screens.HomeScreen] 在首段时窗内置为 true。
 */
val LocalHomeFeedSkipInitialListAnimations = compositionLocalOf { false }

/**
 * 旋转重挂后筛选选中态 settle gate —— 数据未 settled 时禁止把已选项洗成默认值。
 *
 * 横竖屏切换重挂时，页面 Flow 首帧可能仍是空初值（emptyList/emptyMap），此时不应判定
 * 「已选项不在有效集合里」而重置为默认值；须等数据 settled（非空）后再校验。
 *
 * @param currentSelected 当前选中值（null 表示未选 / 默认态）
 * @param validKeys 数据 settled 后的有效键集合
 * @param dataSettled 数据是否已 settled（Flow 已发射且非空）
 * @param defaultValue 默认值（命中时视为无需重置，如「全部」）
 * @return true 表示应重置到 [defaultValue]
 */
fun shouldResetSelection(
    currentSelected: String?,
    validKeys: Set<String>,
    dataSettled: Boolean,
    defaultValue: String? = null,
): Boolean = dataSettled &&
    currentSelected != null &&
    currentSelected != defaultValue &&
    currentSelected !in validKeys

internal fun resolveListItemPlacementDurationMs(
    searchMode: Boolean,
    programmaticScrollInProgress: Boolean,
    manualFlingInProgress: Boolean = false,
): Int = when {
    searchMode && (programmaticScrollInProgress || manualFlingInProgress) -> ListItemPlacementDurationMsSearchReduced
    searchMode -> ListItemPlacementDurationMsSearch
    programmaticScrollInProgress || manualFlingInProgress -> ListItemPlacementDurationMsReduced
    else -> ListItemPlacementDurationMs
}

/** 列表/卡片位移与内容形变统一缓动：末尾减速（LinearOutSlowIn），使落位更顺滑。 */
private val ListItemPlacementEasing = LinearOutSlowInEasing

/** 推理任务卡片高度形变：比筛选 fade 更慢，避免与 UnifiedCard/phase 叠帧。 */
internal const val InferenceTaskListGroupPlacementDurationMs = 520

/** @deprecated 卡片高度形变用 [InferenceTaskListGroupPlacementDurationMs]。 */
internal const val InferenceTaskListPlacementDurationMs = InferenceTaskListGroupPlacementDurationMs

/**
 * 列表项位移/替换过渡动画的统一样式。
 * 用于 LazyColumn / LazyVerticalGrid 等列表中，当数据变化导致项位置改变时的平滑过渡；
 * 时长与缓动兼顾顺滑观感，避免过快的机械感。
 *
 * 在 [androidx.compose.foundation.lazy.LazyItemScope] 或
 * [androidx.compose.foundation.lazy.grid.LazyGridItemScope] 内使用：
 * ```
 * Modifier
 *     .fillMaxWidth()
 *     .animateItem(placementSpec = ListItemPlacementAnimationSpec)
 * ```
 */
val ListItemPlacementAnimationSpec: FiniteAnimationSpec<IntOffset> =
    tween(durationMillis = ListItemPlacementDurationMs, easing = ListItemPlacementEasing)

/** 列表项滑开后收回原位。 */
val SwipeActionCloseSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = 280, easing = FastOutSlowInEasing)

/** 列表项出现时的淡入规格（与位移同时长、同缓动），使新增/替换更顺滑。 */
val ListItemFadeInSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = ListItemPlacementDurationMs, easing = ListItemPlacementEasing)

/** 列表项消失时的淡出规格（与位移同时长、同缓动），使移除/替换更顺滑。 */
val ListItemFadeOutSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = ListItemPlacementDurationMs, easing = ListItemPlacementEasing)

/** 搜索模式下列表项位移规格（略短以减轻卡顿）。 */
val ListItemPlacementAnimationSpecSearch: FiniteAnimationSpec<IntOffset> =
    tween(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)

/** 搜索模式下列表项淡入规格。 */
val ListItemFadeInSpecSearch: FiniteAnimationSpec<Float> =
    tween(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)

/** 搜索模式下列表项淡出规格。 */
val ListItemFadeOutSpecSearch: FiniteAnimationSpec<Float> =
    tween(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)

@Immutable
data class ListItemMotionSpecs(
    val placementSpec: FiniteAnimationSpec<IntOffset>?,
    val fadeInSpec: FiniteAnimationSpec<Float>,
    val fadeOutSpec: FiniteAnimationSpec<Float>,
    val exitScale: Float = 1f,
    val enterOffsetYDp: Float = 0f,
    val enterScaleFrom: Float = 1f,
    val enterAlphaFrom: Float = 1f,
)

@Composable
fun rememberListItemMotionSpecs(
    searchMode: Boolean = false,
): ListItemMotionSpecs {
    val skipMotion =
        LocalHomeFeedSkipInitialListAnimations.current || LocalListUnderOverlayActive.current
    if (skipMotion) {
        return remember {
            ListItemMotionSpecs(
                placementSpec = null,
                fadeInSpec = tween(durationMillis = 0),
                fadeOutSpec = tween(durationMillis = 0),
            )
        }
    }
    val paneDragInProgress = LocalAdaptivePaneDrag.current.inProgress()
    val programmaticScrollInProgress =
        LocalProgrammaticScrollInProgress.current ||
            LocalAdaptivePaneDragging.current ||
            paneDragInProgress
    val manualFlingInProgress =
        LocalFastScrolling.current ||
            LocalAdaptivePaneDragging.current ||
            paneDragInProgress
    val durationMs = remember(searchMode, programmaticScrollInProgress, manualFlingInProgress) {
        resolveListItemPlacementDurationMs(
            searchMode = searchMode,
            programmaticScrollInProgress = programmaticScrollInProgress,
            manualFlingInProgress = manualFlingInProgress
        )
    }
    return remember(durationMs, programmaticScrollInProgress) {
        val instantFade = tween<Float>(durationMillis = 0)
        val fadeTween = tween<Float>(durationMillis = durationMs, easing = ListItemPlacementEasing)
        val placementTween = tween<IntOffset>(durationMillis = durationMs, easing = ListItemPlacementEasing)
        val nullPlacement = programmaticScrollInProgress
        ListItemMotionSpecs(
            placementSpec = if (nullPlacement) null else placementTween,
            fadeInSpec = if (nullPlacement) instantFade else fadeTween,
            fadeOutSpec = if (nullPlacement) instantFade else fadeTween,
        )
    }
}

/** AI 搜索提示/结果块位移动画：略有位移（约 40px），与列表切换衔接。顺序为先淡出再淡入，以便默认搜索结果随 slot 高度变化做位移动画。 */
private const val AiBlockSlideOffsetPx = 40
private val AiBlockTweenFloat = tween<Float>(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)
private val AiBlockTweenOffset = tween<IntOffset>(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)
/** 后一阶段延迟（仅用于 执行中→有结果：先淡出提示再淡入结果），使默认搜索结果随 slot 向下位移。 */
private val AiBlockEnterDelayMs = ListItemPlacementDurationMsSearch
private val AiBlockDelayedTweenFloat = tween<Float>(durationMillis = ListItemPlacementDurationMsSearch, delayMillis = AiBlockEnterDelayMs, easing = ListItemPlacementEasing)
private val AiBlockDelayedTweenOffset = tween<IntOffset>(durationMillis = ListItemPlacementDurationMsSearch, delayMillis = AiBlockEnterDelayMs, easing = ListItemPlacementEasing)
private val AiBlockTweenIntSize = tween<IntSize>(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing)

/** AI 搜索提示组件：先淡出（无位移）；刷新时与结果块淡出同时淡入、自顶展开，无延迟，避免中间空档与默认结果跳动。 */
val AiTipEnterTransition: EnterTransition
    get() = fadeIn(AiBlockTweenFloat) + expandVertically(
        animationSpec = AiBlockTweenIntSize,
        expandFrom = Alignment.Top
    )
val AiTipExitTransition: ExitTransition
    get() = fadeOut(AiBlockTweenFloat)

/** AI 搜索结果块（组标签+卡片）：先等提示淡出，再自上往下略移并淡入（expand 使默认结果向下位移）；刷新时先自下往上略移并淡出（shrink 使默认结果向上位移），再淡入提示。 */
val AiResultsEnterTransition: EnterTransition
    get() = fadeIn(AiBlockDelayedTweenFloat) +
        slideInVertically(
            animationSpec = AiBlockDelayedTweenOffset,
            initialOffsetY = { -kotlin.math.min(it, AiBlockSlideOffsetPx) }
        ) +
        expandVertically(
            animationSpec = tween<IntSize>(durationMillis = ListItemPlacementDurationMsSearch, delayMillis = AiBlockEnterDelayMs, easing = ListItemPlacementEasing),
            expandFrom = Alignment.Top
        )
val AiResultsExitTransition: ExitTransition
    get() = fadeOut(AiBlockTweenFloat) +
        slideOutVertically(
            animationSpec = AiBlockTweenOffset,
            targetOffsetY = { -kotlin.math.min(it, AiBlockSlideOffsetPx) }
        ) +
        shrinkVertically(
            animationSpec = tween<IntSize>(durationMillis = ListItemPlacementDurationMsSearch, easing = ListItemPlacementEasing),
            shrinkTowards = Alignment.Top
        )

/** 统一标签组在 FlowRow 等容器内变化时的内容尺寸动画时长（ms），与列表位移一致。 */
const val TagFlowContentSizeAnimMs: Int = ListItemPlacementDurationMs

/** 统一组标签右侧文案切换过渡动画时长（ms），如「刷新」↔「搜索中...」，纳入统一组件标准。 */
const val TrailingLabelTextTransitionDurationMs: Int = 200

/**
 * 统一内容尺寸形变动画，与列表项位移动画时长和缓动一致。
 * 用于 [UnifiedCard] / [UnifiedCardContainer] 等：内容变化导致高度变化时有形变过渡；
 * 在卡片组内与组内圆角/位移动画联动，在 Lazy 列表内与 [ListItemPlacementAnimationSpec] 位移动画联动。
 */
val UnifiedContentSizeAnimationSpec: FiniteAnimationSpec<IntSize> =
    tween(durationMillis = ListItemPlacementDurationMs, easing = ListItemPlacementEasing)

/** 播客全屏字幕高亮色。 */
val SubtitleHighlightColorSpec: FiniteAnimationSpec<Color> =
    tween(durationMillis = CardListSoftEnterFadeMs, easing = CardListSoftFadeEasing)

/** 播客全屏字幕缩放。 */
val SubtitleHighlightScaleSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = CardListSoftEnterFadeMs, easing = CardListSoftFadeEasing)

// ── 统一内容淡入淡出（所有调用位置适用）────────────────────────────────────────────

/** 统一内容淡入淡出动画时长（ms），与列表项位移一致，保证全局过渡一致。 */
const val UnifiedContentFadeDurationMs: Int = ListItemPlacementDurationMs

/** 统一内容进入过渡：淡入 + 自顶部展开，与列表位移动画时长和缓动一致。 */
val UnifiedEnterTransition: EnterTransition
    get() = fadeIn(animationSpec = tween(UnifiedContentFadeDurationMs, easing = ListItemPlacementEasing)) +
        expandVertically(animationSpec = tween(UnifiedContentFadeDurationMs, easing = ListItemPlacementEasing), expandFrom = Alignment.Top)

/** 统一内容退出过渡：淡出 + 向顶部收起，与列表位移动画时长和缓动一致。 */
val UnifiedExitTransition: ExitTransition
    get() = fadeOut(animationSpec = tween(UnifiedContentFadeDurationMs, easing = ListItemPlacementEasing)) +
        shrinkVertically(animationSpec = tween(UnifiedContentFadeDurationMs, easing = ListItemPlacementEasing), shrinkTowards = Alignment.Top)

/**
 * 带统一淡入淡出效果的可见性容器。对所有需要按条件显示/隐藏的统一组件（UnifiedTip、UnifiedEmptyState、卡片等）均适用，
 * 保证全局一致的进入/退出动画。
 *
 * @param visible 是否显示内容
 * @param modifier 应用在 AnimatedVisibility 上的 Modifier
 * @param label 用于调试的 transition 标签
 * @param content 子内容
 */
@Composable
fun UnifiedAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    label: String = "UnifiedAnimatedVisibility",
    content: @Composable androidx.compose.animation.AnimatedVisibilityScope.() -> Unit
) {
    val snapForPanelOpen = LocalPanelOpeningSnapsContentSize.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (snapForPanelOpen) EnterTransition.None else UnifiedEnterTransition,
        exit = if (snapForPanelOpen) ExitTransition.None else UnifiedExitTransition,
        label = label,
        content = content
    )
}

/**
 * 统一面板拉起完成前为 true：面板内容里的高度过渡（卡片内容形变、显隐、嵌套跟高容器）直接到终值。
 * 面板按终态高度一次拉起；否则拉起前量到的是过渡起点，拉起途中内容继续长高，末尾再补拉一段。
 * 拉起完成后恢复为 false，之后的内容变化照常过渡。
 */
val LocalPanelOpeningSnapsContentSize = compositionLocalOf { false }

/**
 * 跟高分页登记「高度此刻正被手指驱动」。为真时所在的 [UnifiedAnimateUnclippedContentHeight] 直接用实测高：
 * 分页插值本身就是动画，再缓动会滞后，把下移的指示器裁掉。
 * 不滑时照常过渡（切主题等内容变化）。在 measure 里读取，滑动开始/结束当帧生效；布局仍受调用方 heightIn 上限约束。
 * 嵌套宿主逐层转发给 [parent]，外层壳同样立即跟高。
 */
@Stable
internal class UnclippedContentHeightFollowGate(private val parent: UnclippedContentHeightFollowGate?) {
    private val sources = mutableStateListOf<() -> Boolean>()

    val immediate: Boolean get() = sources.any { it() }

    fun register(source: () -> Boolean) {
        sources += source
        parent?.register(source)
    }

    fun unregister(source: () -> Boolean) {
        sources -= source
        parent?.unregister(source)
    }
}

internal val LocalUnclippedContentHeightFollowGate =
    staticCompositionLocalOf<UnclippedContentHeightFollowGate?> { null }

/**
 * 统一面板拉起的内容高度门闩，只挂在面板外壳那一层高度容器上，不往内容子树传。
 * 1. 拉起前：等内容高度连续两帧不变再 show()；短内容保持自身高度。
 * 2. 拉起中：外壳高度锁在开始拉起那一刻，期间内容再变高（异步标题、摘要后到）也不改 BottomSheet 锚点，
 *    拉起动画一次走完，不会被一段段改目标。
 * 3. 拉起后：解锁，期间新增的高度走同一条高度过渡补上。
 */
@Stable
class PanelOpenHeightGate {
    var ready by mutableStateOf(false)
        private set

    /** 拉起动画期间外壳锁定的高度；-1 表示不锁。 */
    var heldHeightPx by mutableIntStateOf(-1)
        private set
    private var lastHeightPx = -1
    private var armed = false
    private val pendingTokens = mutableStateListOf<Any>()

    /** 内容里还有异步、会改高度的部分没到位。 */
    val hasPendingContent: Boolean get() = pendingTokens.isNotEmpty()

    /** 拉起前调用：开始观察内容高度。 */
    fun arm() {
        lastHeightPx = -1
        ready = false
        heldHeightPx = -1
        armed = true
    }

    /** 开始拉起：停止观察，锁住当前高度。 */
    fun beginShow() {
        armed = false
        heldHeightPx = lastHeightPx.takeIf { it > 0 } ?: -1
    }

    /** 拉起结束（含被取消）：解锁。 */
    fun endShow() {
        armed = false
        heldHeightPx = -1
    }

    fun observe(heightPx: Int) {
        if (!armed || heightPx <= 0) return
        if (heightPx != lastHeightPx) {
            lastHeightPx = heightPx
            if (ready) ready = false
        } else if (!ready) {
            ready = true
        }
    }

    internal fun setPending(token: Any, pending: Boolean) {
        val changed = if (pending) {
            if (token in pendingTokens) false else pendingTokens.add(token)
        } else {
            pendingTokens.remove(token)
        }
        // 待定内容刚到位时高度还没重新测过，必须重新等稳定，不能用旧高度放行。
        if (changed && armed) ready = false
    }
}

/** 只给面板内容登记「待定」用；高度观察只认外壳那一层，不经这里。 */
val LocalPanelContentReadiness = staticCompositionLocalOf<PanelOpenHeightGate?> { null }

/**
 * 面板内容里异步才到位、到位后会改变高度的部分（例如卡片展示标题）调用：
 * [pending] 为 true 期间统一面板不拉起，到位后按最终高度一次拉起。不在统一面板里时什么都不做。
 */
@Composable
fun ReportPanelContentPending(pending: Boolean) {
    val gate = LocalPanelContentReadiness.current ?: return
    val token = remember { Any() }
    DisposableEffect(gate, pending) {
        gate.setPending(token, pending)
        onDispose { gate.setPending(token, false) }
    }
}

/** 这些情况下布局高度必须等于这一帧实测高，不能等 [animateIntAsState] 追。 */
internal fun unclippedContentHeightUseMeasuredHeight(
    skipHomeInitialMotion: Boolean,
    heightSettled: Boolean,
    releaseSkipSnap: Boolean,
    followImmediately: Boolean,
): Boolean = skipHomeInitialMotion || !heightSettled || releaseSkipSnap || followImmediately

/**
 * 内容固有高度变化时做垂直形变过渡，且 **不 clip** 子级（按压 chrome / tip 形变可穿出）。
 *
 * 与 [Modifier.animateContentSize] 的差异：后者在形变期会裁切子布局，不可用于可按压 tip/标签宿主。
 * 冷启动 [LocalHomeFeedSkipInitialListAnimations] 或首帧未 settle 时用 0ms，避免 Lazy 滚入视口叠缓动。
 * 子树里跟高分页（[UnifiedHorizontalPager] `heightFollowsCurrentPage`）横滑期间同样用实测高，
 * 见 [UnclippedContentHeightFollowGate]；调用方无需接线。
 *
 * 典型用法：AI 分流卡 tip 区（异常条 / 回退 banner）、可展开 tip 列表宿主、统一面板壳、关注主题标签区。
 */
@Composable
fun UnifiedAnimateUnclippedContentHeight(
    modifier: Modifier = Modifier,
    animationSpec: AnimationSpec<Int> = tween(
        durationMillis = UnifiedContentFadeDurationMs,
        easing = ListItemPlacementEasing,
    ),
    /**
     * true：布局高度就是可见高度，子内容不能画到动画高度外面。
     * 面板用这个，避免内容先跳到终态、壳再慢慢跟上。
     */
    clipToAnimatedHeight: Boolean = false,
    /** 仅 [com.xmankevin.lightspot.ui.components.UnifiedPanel] 外壳传入；内容里的同类容器不传。 */
    openHeightGate: PanelOpenHeightGate? = null,
    content: @Composable () -> Unit,
) {
    val skipHomeInitialMotion = LocalHomeFeedSkipInitialListAnimations.current
    // 面板外壳自身由 [openHeightGate] 管；只有面板内容里的嵌套容器在拉起完成前直接到终值。
    val snapForPanelOpen = openHeightGate == null && LocalPanelOpeningSnapsContentSize.current
    val parentFollowGate = LocalUnclippedContentHeightFollowGate.current
    val followGate = remember(parentFollowGate) { UnclippedContentHeightFollowGate(parentFollowGate) }
    var contentHeightPx by remember { mutableIntStateOf(0) }
    var heightSettled by remember { mutableStateOf(false) }
    var wasSkippingMotion by remember { mutableStateOf(skipHomeInitialMotion) }
    val releaseSkipSnap = wasSkippingMotion && !skipHomeInitialMotion
    androidx.compose.runtime.SideEffect { wasSkippingMotion = skipHomeInitialMotion }
    // 跟高期间缓动值也要零时长追着实测高走；停手当帧布局改用它，正好等于上一帧铺出的高度，不会回跳。
    val effectiveSpec: AnimationSpec<Int> = if (
        unclippedContentHeightUseMeasuredHeight(
            skipHomeInitialMotion = skipHomeInitialMotion,
            heightSettled = heightSettled,
            releaseSkipSnap = releaseSkipSnap,
            followImmediately = followGate.immediate || snapForPanelOpen,
        )
    ) {
        tween(durationMillis = 0)
    } else {
        animationSpec
    }
    val heldHeightPx = openHeightGate?.heldHeightPx ?: -1
    val animatedHeightPx by animateIntAsState(
        targetValue = if (heldHeightPx > 0) heldHeightPx else contentHeightPx,
        animationSpec = effectiveSpec,
        label = "unifiedUnclippedContentHeight",
    )
    SubcomposeLayout(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { clip = clipToAnimatedHeight },
    ) { constraints ->
        val measurable = subcompose("unified_unclipped_height") {
            CompositionLocalProvider(LocalUnclippedContentHeightFollowGate provides followGate) {
                content()
            }
        }.first()
        // 内容里可能有 BoxWithConstraints / 嵌套 SubcomposeLayout，禁止问 intrinsic。
        val looseConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeable = measurable.measure(looseConstraints)
        val targetHeightPx = placeable.height
        if (targetHeightPx != contentHeightPx) {
            contentHeightPx = targetHeightPx
        }
        openHeightGate?.observe(targetHeightPx)
        val useMeasuredHeight = unclippedContentHeightUseMeasuredHeight(
            skipHomeInitialMotion = skipHomeInitialMotion,
            heightSettled = heightSettled,
            releaseSkipSnap = releaseSkipSnap,
            followImmediately = followGate.immediate || snapForPanelOpen,
        )
        // 首帧/跳过入场/分页跟高：必须用实测高。animateIntAsState 初值是 0，若当 layout
        // 高度会先收成 0 再撑开，摘要卡「后加载」把下方列表顶下去。
        // 高度对齐到实测之后才算 settled，之后的内容变高变矮才走过渡。
        val layoutH = if (heldHeightPx > 0) {
            heldHeightPx
        } else if (useMeasuredHeight) {
            targetHeightPx
        } else {
            animatedHeightPx.coerceAtLeast(0)
        }.let { raw ->
            val cap = constraints.maxHeight
            if (cap == Constraints.Infinity) raw else raw.coerceAtMost(cap)
        }
        if (!heightSettled && targetHeightPx > 0 && animatedHeightPx == targetHeightPx) {
            heightSettled = true
        }
        layout(constraints.maxWidth, layoutH) {
            placeable.place(0, 0)
        }
    }
}
