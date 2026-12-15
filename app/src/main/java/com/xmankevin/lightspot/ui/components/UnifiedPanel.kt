package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.LocalPanelContentReadiness
import com.xmankevin.lightspot.ui.unified.LocalPanelOpeningSnapsContentSize
import com.xmankevin.lightspot.ui.unified.PanelOpenHeightGate
import com.xmankevin.lightspot.ui.unified.UnifiedAnimateUnclippedContentHeight
import com.xmankevin.lightspot.ui.unified.LocalUnifiedCardElevatedShadow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelLazyColumnWithFadeEdge
import com.xmankevin.lightspot.ui.unified.ProvideFastScrolling
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedHorizontalPager
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.LocalUnifiedDialogOverlayState
import com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayLayer
import com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayZIndex
import com.xmankevin.lightspot.ui.unified.LocalUnifiedMenuOverlayState
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.shouldComposeTagChipMenu
import com.xmankevin.lightspot.ui.unified.UnifiedPagerIndicator
import com.xmankevin.lightspot.ui.unified.UnifiedPanelMaxBackgroundBlurRadius
import com.xmankevin.lightspot.ui.unified.UnifiedPanelMaxScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayDialogChromeOverlays
import com.xmankevin.lightspot.ui.unified.glass.UnifiedPanelFullWidthToleranceDp
import com.xmankevin.lightspot.ui.unified.asSdfVisibleClipShape
import com.xmankevin.lightspot.ui.unified.glass.rememberUnifiedPanelSheetShape
import com.xmankevin.lightspot.ui.unified.glass.unifiedPanelSheetShouldUseSystemBottomCorners
import com.xmankevin.lightspot.ui.theme.ProvideUiWidthDensity
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayChromeScope
import com.xmankevin.lightspot.ui.unified.unifiedOverlayBelowTopBarDeadZone
import com.xmankevin.lightspot.ui.unified.glass.unifiedOverlayContainerColor
import com.xmankevin.lightspot.ui.unified.glass.unifiedPanelUsesGlassChrome
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.ListItemFadeInSpec
import com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities
import com.xmankevin.lightspot.ui.unified.LocalUiPerformanceGate
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.resolvePanelLiquidGlassBackdrop
import com.xmankevin.lightspot.ui.unified.glass.resolvePanelPageBackdropCaptureAtCallSite
import androidx.compose.runtime.rememberUpdatedState
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.DenseTagPagerBeyondViewportPageCount
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.DenseTagItemHost
import com.xmankevin.lightspot.ui.unified.denseTagFlowContentSize
import com.xmankevin.lightspot.ui.unified.paginateTagsByMaxRows
import com.xmankevin.lightspot.ui.unified.unifiedPanelScrimAlpha
import com.xmankevin.lightspot.ui.unified.hdr.hdrGlowSurfaceStableHeight
import android.annotation.SuppressLint
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.Icon
import kotlinx.coroutines.Dispatchers
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.Animatable
import android.util.Log
import android.view.View
import android.view.Window
import com.xmankevin.lightspot.BuildConfig
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.window.SecureFlagPolicy
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeRowElevate
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.panel.GlobalPanelType
import com.xmankevin.lightspot.ui.business.panel.TagSelectionPanelContent
import com.xmankevin.lightspot.ui.business.panel.InfoSelectionPanelContent
import com.xmankevin.lightspot.ui.business.panel.AiInsightScopePanelContent
import com.xmankevin.lightspot.ui.business.panel.HiddenTagsPanelContent
import com.xmankevin.lightspot.ui.business.panel.HeapIndexPanelContent
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import androidx.compose.foundation.pager.rememberPagerState

/** 横滑判定触发的位移阈值：超过该距离且横向分量大于纵向则视为横滑，吸收垂直偏移以防误触收起/上拉面板。降低以提高横滑响应、减轻卡顿。 */
private val PanelHorizontalGestureSlopDp: Dp = 12.dp

/** 拉起/收起统一时长；与遮罩渐变同长同曲线。 */
const val UnifiedPanelExpandAnimationDurationMs: Long = 380L

/** 平板面板宽度。手机仍贴底占满可用宽度。 */
const val UnifiedPanelTabletWidthDp: Int = 440

/**
 * 面板 sheet 位移拉起/收起共用规格（同时长同曲线，收起即拉起的时间反演）。
 *
 * Material3 [ModalBottomSheet] 默认 show=`DefaultSpatial`、hide=`FastEffects`，遮罩点击收起会明显偏快且非反向；
 * 须在其 SideEffect 之后覆写 [SheetState] 的 show/hide motion（见 [applyUnifiedPanelSymmetricMotionSpecs]）。
 */
val UnifiedPanelSheetMotionSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
    tween(
        durationMillis = UnifiedPanelExpandAnimationDurationMs.toInt(),
        easing = FastOutSlowInEasing,
    )

/** 跟手时的短插值时长，稍柔和但跟手。 */
const val UnifiedPanelFollowAnimationDurationMs: Int = 120

/** 拉起前最多等内容到位的时长；超时仍拉起，拉起中锁高、拉起后补高。 */
private const val UnifiedPanelOpenContentWaitMs: Long = 600L

/**
 * 将 [SheetState] 的拉起/收起 motion 统一为 [UnifiedPanelSheetMotionSpec]。
 * M3 的 showMotionSpec/hideMotionSpec 为 internal，经 [UnifiedPanelSheetInternals] 覆写；须排在 [ModalBottomSheet] 自身 SideEffect 之后执行。
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun SheetState.applyUnifiedPanelSymmetricMotionSpecs() {
    UnifiedPanelSheetInternals.setMotionSpecs(this, UnifiedPanelSheetMotionSpec)
}

/**
 * 展开比例按 Hidden/Expanded 锚点计算。
 * 观测到的 min 在拉起过程中会跟着当前 offset 走，(max-offset)/(max-min) 会全程是 1，暗色和模糊会闪满。
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun SheetState.unifiedPanelVisibleFraction(containerHeightPx: Float): Float {
    val expanded = UnifiedPanelSheetInternals.anchorPosition(this, SheetValue.Expanded)
    val hidden = UnifiedPanelSheetInternals.anchorPosition(this, SheetValue.Hidden)
    val offset = runCatching { requireOffset() }.getOrElse { containerHeightPx }
    return unifiedPanelOffsetToFraction(
        offsetPx = offset,
        minObservedOffsetPx = expanded.takeUnless { it.isNaN() },
        maxObservedOffsetPx = if (hidden.isNaN()) containerHeightPx else hidden,
        containerHeightPx = containerHeightPx,
    )
}

/** 选择主题/添加标签面板的最大高度占屏比例。播客页与资讯首页拉起的添加标签面板必须共用此常量，禁止单独改高度。 */
const val TagSelectionPanelMaxHeightFraction: Float = 0.75f

/** 短内容面板最小高度（把手 + 标题 + 内容）；STOP_3 / v14703 明确 200dp。 */
val UnifiedPanelMinContentHeight: Dp = 200.dp

private val UnifiedPanelContentTopPadding: Dp = 16.dp
private val UnifiedPanelHeaderBarHeight: Dp = 40.dp
private val UnifiedPanelScrollBelowHeaderSpacing: Dp = 16.dp
private val UnifiedPanelBelowHeaderTightSpacing: Dp = 8.dp
private val UnifiedPanelHiddenTagsHintBlockHeight: Dp = 8.dp + 20.dp + 16.dp
private val UnifiedPanelScopeMissingHintBlockHeight: Dp = 8.dp + 20.dp + 8.dp

/** 各 PanelContent 标题区占位；scroll 渐隐视口由 [rememberUnifiedPanelScrollableMaxHeight] 统一减算。 */
internal object UnifiedPanelScrollMetrics {
    val contentTopPadding: Dp = UnifiedPanelContentTopPadding
    val headerBarHeight: Dp = UnifiedPanelHeaderBarHeight
    val belowHeaderSpacing: Dp = UnifiedPanelScrollBelowHeaderSpacing
    val belowHeaderTightSpacing: Dp = UnifiedPanelBelowHeaderTightSpacing
    val hiddenTagsHintBlockHeight: Dp = UnifiedPanelHiddenTagsHintBlockHeight
    val scopeMissingHintBlockHeight: Dp = UnifiedPanelScopeMissingHintBlockHeight

    fun standardHeaderFixedHeight(): Dp =
        contentTopPadding + headerBarHeight + belowHeaderSpacing

    fun hiddenTagsHeaderFixedHeight(): Dp =
        contentTopPadding + headerBarHeight + belowHeaderTightSpacing + hiddenTagsHintBlockHeight

    fun heapIndexFilterHeaderFixedHeight(): Dp =
        contentTopPadding + headerBarHeight + belowHeaderTightSpacing +
            TopBarHomeSearchRowHeight + belowHeaderTightSpacing

    fun aiInsightScopeHeaderFixedHeight(hasMissingHint: Boolean): Dp =
        contentTopPadding + headerBarHeight + belowHeaderTightSpacing +
            if (hasMissingHint) scopeMissingHintBlockHeight else 0.dp
}

internal const val UNIFIED_PANEL_LOG_TAG = "UnifiedPanel"
internal val UnifiedPanelHeaderSideMinWidth: Dp = 72.dp

/** 标题栏等 chrome 区挂载的 sheet 拖拽手势；由 [UnifiedPanel] 提供，按钮子组件仍可点击。 */
val LocalUnifiedPanelSheetChromeGestureModifier = staticCompositionLocalOf<Modifier> { Modifier }

/**
 * 正文区吸收垂直拖拽，避免列表区误触收起；须包在标题栏之下（见 [UnifiedPanelBody]）。
 */
val LocalUnifiedPanelBodyAbsorbModifier = staticCompositionLocalOf<Modifier> { Modifier }

/**
 * 面板标题栏以下的正文容器：自动施加 [LocalUnifiedPanelBodyAbsorbModifier]，
 * 使跟手收起热区仅限把手 + 标题栏非按钮区。
 */
@Composable
fun UnifiedPanelBody(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val absorb = LocalUnifiedPanelBodyAbsorbModifier.current
    val parentElevate = LocalUnifiedInteractiveChromeRowElevate.current
    var bodyElevated by remember { mutableStateOf(false) }
    CompositionLocalProvider(
        LocalUnifiedInteractiveChromeRowElevate provides { next ->
            bodyElevated = next
            parentElevate?.invoke(next)
        },
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer { clip = false }
                .zIndex(if (bodyElevated) UnifiedInteractiveChromeElevatedZIndex else 0f)
                .then(absorb),
            content = content,
        )
    }
}

/**
 * 统一底部面板：使用 Material3 ModalBottomSheet，在当前界面之上一层级（独立窗口），从屏幕底部往上拉起。
 * - 跟手手势、顶部拖拽把手（跟手下滑收起、拖拽时颜色激活）、半透明遮罩；面板颜色默认 [LocalCardPanelBackground]（与统一卡片一致，自 1.2.9 固定），可通过 [containerColor] 覆盖。
 * - 点击遮罩或把手跟手下滑收起触发 [onDismiss]；收起途中在把手上向上拖/fling 后松手则拉回完全展开。正文区滚动/滑动不跟手改变面板高度或收起。完全展开或完全隐藏（skipPartiallyExpanded）。
 * - [onSheetFractionChange]：可选，面板可见度 0f~1f。调用方应按统一规范：
 *   API 31+ 背景模糊半径 `fraction * [UnifiedPanelMaxBackgroundBlurRadius]`，
 *   背景暗色遮罩透明度 `fraction * [UnifiedPanelMaxScrimAlpha]`，并覆盖整个页面（含顶部栏）。
 * - [maxHeightFraction]：面板内容区最大高度占屏幕比例，默认 0.75f。
 * - [dismissRequested]：由调用方在「点击遮罩」时设为 true，面板会先播收起动画再调用 [onDismiss]，避免直接设 [visible]=false 导致动画被跳过。收起完成后调用方应在 [onDismiss] 里将 visible 与 dismissRequested 置回 false。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedPanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onSheetFractionChange: ((Float) -> Unit)? = null,
    maxHeightFraction: Float = 0.75f,
    containerColor: Color = LocalCardPanelBackground.current,
    /** 为 true 时执行收起动画并在完成后调用 onDismiss；调用方在遮罩点击时设 true，在 onDismiss 里置 false */
    dismissRequested: Boolean = false,
    /** window 级暗色遮罩透明度（与 Dialog 的 dimAmount 同源）；Panel 背板 Haze 采到被 dim 的 activity，无 Compose scrim 叠加 */
    backdropScrimAlpha: Float = 0f,
    /** 打开瞬间捕获的页 Backdrop（Dialog 同源）；null 时回落 [resolvePanelLiquidGlassBackdrop]。 */
    pageContentBackdropCapture: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var suppressHideForHandleExpand by remember { mutableStateOf(false) }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { newValue ->
            if (newValue == SheetValue.Hidden && suppressHideForHandleExpand) {
                suppressHideForHandleExpand = false
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "confirmValueChange: block hide, snap back to expanded")
                false
            } else {
                true
            }
        },
    )
    var sheetInComposition by remember { mutableStateOf(visible) }
    var isDismissing by remember { mutableStateOf(false) }
    val offsetRangeTracker = remember { UnifiedPanelOffsetRangeTracker() }
    val openFraction = remember { UnifiedPanelOpenFractionGate() }
    val windowDimApplier = remember { UnifiedPanelWindowDimApplier() }
    val openHeightGate = remember { PanelOpenHeightGate() }
    var panelOpening by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val containerHeightPx = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    // 面板窗口自己的返回分发（Dialog）；面板窗口不取焦点，宿主收到的返回键转交给它。
    val panelBackDispatcher = remember { arrayOfNulls<OnBackPressedDispatcher>(1) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnSheetFractionChange by rememberUpdatedState(onSheetFractionChange)

    val dismissSheetAnimated: () -> Unit = dismiss@{
        com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate.accelerateDismissGlow()
        if (isDismissing && !sheetState.isVisible && !sheetInComposition) return@dismiss
        isDismissing = true
        scope.launch {
            // 遮罩点击走 M3 animateToDismiss 时可能已 hide 完；若仍可见则先覆写 motion 再 hide
            sheetState.applyUnifiedPanelSymmetricMotionSpecs()
            try {
                if (sheetState.isVisible) sheetState.hide()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
            windowDimApplier.apply(0f)
            windowDimApplier.reset()
            latestOnSheetFractionChange?.invoke(0f)
            sheetInComposition = false
            offsetRangeTracker.reset()
            latestOnDismiss()
        }
    }

    LaunchedEffect(visible) {
        if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): visible=$visible sheetInComposition=$sheetInComposition")
        if (visible) {
            isDismissing = false
            sheetInComposition = true
            // 先以「收起位」播种 max，避免空内容首帧 min≈max 导致遮罩 fraction 退化
            if (containerHeightPx > 0f) {
                offsetRangeTracker.reset()
                offsetRangeTracker.observe(containerHeightPx)
            }
            if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): show path, wait decor then sheetState.expand()")
            panelOpening = true
            var expandFinished = false
            try {
                // 窗口先以 0×0 挂上。先等真实尺寸，再锁内容高度。锁早了只会锁住上沿那一截，
                // 动画先把上沿送到位再停住，解锁后才继续拉起。
                withTimeoutOrNull(500) {
                    snapshotFlow { windowDimApplier.decorLaidOut }.first { it }
                }
                windowDimApplier.revealIfStillHidden()
                withFrameNanos { }
                openHeightGate.arm()
                val contentSettled = withTimeoutOrNull(UnifiedPanelOpenContentWaitMs) {
                    snapshotFlow { openHeightGate.ready && !openHeightGate.hasPendingContent }.first { it }
                }
                if (contentSettled == null) {
                    Log.i(
                        UNIFIED_PANEL_LOG_TAG,
                        "open wait timeout ${UnifiedPanelOpenContentWaitMs}ms " +
                            "pending=${openHeightGate.hasPendingContent} heightStable=${openHeightGate.ready}",
                    )
                }
                openHeightGate.beginShow()
                sheetState.applyUnifiedPanelSymmetricMotionSpecs()
                // show() 在半高锚点存在时会停在半高。内容高的面板要直接拉到完全展开。
                sheetState.expand()
                expandFinished = true
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): sheetState.expand() completed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                expandFinished = true
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): sheetState.expand() exception=${e.message}")
            } finally {
                if (expandFinished) {
                    openHeightGate.endShow()
                    panelOpening = false
                }
            }
        } else {
            // 收起时只调 sheetState.hide()，fraction 完全由 snapshotFlow 驱动，遮罩与面板同长同曲线
            if (sheetInComposition) {
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): hide path (visible=false), sheetState.hide() only")
                isDismissing = true
                try {
                    sheetState.applyUnifiedPanelSymmetricMotionSpecs()
                    if (sheetState.isVisible) sheetState.hide()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(visible): hide done, cleanup")
            }
            windowDimApplier.apply(0f)
            windowDimApplier.reset()
            latestOnSheetFractionChange?.invoke(0f)
            sheetInComposition = false
            offsetRangeTracker.reset()
            latestOnDismiss()
        }
    }

    // 面板窗口不取焦点，返回键落在宿主：原样转交面板窗口的返回分发（先关面板内菜单，再收面板）。
    UnifiedBackHandler(enabled = sheetInComposition) {
        val dispatcher = panelBackDispatcher[0]
        if (dispatcher != null && dispatcher.hasEnabledCallbacks()) {
            dispatcher.onBackPressed()
        } else {
            dismissSheetAnimated()
        }
    }

    LaunchedEffect(dismissRequested) {
        if (!dismissRequested || !sheetInComposition) return@LaunchedEffect
        if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "LaunchedEffect(dismissRequested): dismissRequested=true, sheetState.hide() only (scrim click path)")
        dismissSheetAnimated()
    }

    // M3 ModalBottomSheet 子树重组时会把 hideMotionSpec 写回 FastEffects，且不经过本组件 SideEffect。
    // 掉帧优化后父级不再每帧重组，必须在可见期持续覆写，否则遮罩点击 hide() 会再次变成快速非对称收起。
    LaunchedEffect(sheetInComposition, sheetState) {
        if (!sheetInComposition) return@LaunchedEffect
        while (true) {
            sheetState.applyUnifiedPanelSymmetricMotionSpecs()
            delay(32)
        }
    }

    // 弹窗在上方等导致窗口失焦时 sheet 可能被重置为隐藏；visible 仍为 true 时需再次 show()。
    // 展开动画中 isVisible 仍为 false；收起过程/dismiss 中禁止二次 show。
    LaunchedEffect(visible, sheetInComposition, sheetState) {
        if (!visible || !sheetInComposition) return@LaunchedEffect
        var sawExpandedOrExpanding = false
        snapshotFlow {
            Triple(sheetState.isVisible, sheetState.isAnimationRunning, sheetState.targetValue)
        }.collect { (isVisible, isAnimationRunning, targetValue) ->
            if (
                panelOpening &&
                isVisible &&
                !isAnimationRunning &&
                targetValue == SheetValue.Expanded
            ) {
                openHeightGate.endShow()
                panelOpening = false
            }
            if (isDismissing) return@collect
            if (isVisible || targetValue != SheetValue.Hidden) {
                sawExpandedOrExpanding = true
            }
            if (!sawExpandedOrExpanding) return@collect
            if (!unifiedPanelSheetNeedsReshowWhileHostVisible(
                    isVisible = isVisible,
                    isAnimationRunning = isAnimationRunning,
                    targetValue = targetValue,
                )
            ) {
                return@collect
            }
            if (BuildConfig.DEBUG) {
                Log.d(
                    UNIFIED_PANEL_LOG_TAG,
                    "LaunchedEffect(sheetState): sheet truly reset while visible, show() after layout delay",
                )
            }
            delay(150)
            if (isDismissing) return@collect
            if (unifiedPanelSheetNeedsReshowWhileHostVisible(
                    isVisible = sheetState.isVisible,
                    isAnimationRunning = sheetState.isAnimationRunning,
                    targetValue = sheetState.targetValue,
                )
            ) {
                offsetRangeTracker.reset()
                try {
                    sheetState.applyUnifiedPanelSymmetricMotionSpecs()
                    sheetState.expand()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    val dialogOverlayForDim = LocalUnifiedDialogOverlayState.current
    LaunchedEffect(sheetInComposition, sheetState, containerHeightPx, dialogOverlayForDim) {
        if (!sheetInComposition) return@LaunchedEffect
        snapshotFlow {
            val fraction = sheetState.unifiedPanelVisibleFraction(containerHeightPx)
            val sink = dialogOverlayForDim?.abovePanelBackdropProgress ?: 0f
            fraction to sink
        }.collect { (normalizedFraction, sink) ->
            // 仅更新非 Snapshot 追踪器 + 回调；禁止写 Compose State（避免每帧重组 glass）
            val offset = runCatching { sheetState.requireOffset() }.getOrElse { Float.NaN }
            offsetRangeTracker.observe(if (offset.isNaN()) containerHeightPx else offset)
            val shown = openFraction.displayed(
                offsetPx = offset,
                expandedAnchorPx = UnifiedPanelSheetInternals.anchorPosition(sheetState, SheetValue.Expanded),
                hiddenAnchorPx = UnifiedPanelSheetInternals.anchorPosition(sheetState, SheetValue.Hidden),
                containerHeightPx = containerHeightPx,
                rawFraction = normalizedFraction,
            )
            // 页上的暗色遮罩保持面板自己的 dim。弹窗不另铺一层；面板像素按同一进度沉到这层下面。
            windowDimApplier.apply(unifiedPanelScrimAlpha(shown))
            windowDimApplier.applyUnderBackdrop(sink)
            latestOnSheetFractionChange?.invoke(shown)
        }
    }

    if (sheetInComposition) {
        val usePanelGlass = unifiedPanelUsesGlassChrome()
        // 在 ModalBottomSheet lambda 外捕获 root PageContent Backdrop（lambda 内独立 VRI 可能不继承）。
        // 方案 C：面板背板固定页内容优先（禁止 TopBar-first，避免同页不同入口采样分叉）
        val rootPageContentBackdrop = pageContentBackdropCapture ?: resolvePanelLiquidGlassBackdrop()
        val solutionC = LiquidGlassDispatch.resolveMode() ==
            LiquidGlassRenderMode.SolutionC
        // 热路径禁止每帧 Log：动画期重组时打 log 会掉帧
        val sheetContainerColor = if (usePanelGlass) Color.Transparent else containerColor
        var measuredPanelWidthPx by remember { mutableIntStateOf(0) }
        val screenWidthPx = LocalWindowInfo.current.containerSize.width
        val panelShapeDensity = LocalDensity.current
        val fullWidthTolerancePx = with(panelShapeDensity) { UnifiedPanelFullWidthToleranceDp.roundToPx() }
        val useSystemBottomCorners = remember(measuredPanelWidthPx, screenWidthPx, fullWidthTolerancePx) {
            unifiedPanelSheetShouldUseSystemBottomCorners(
                panelWidthPx = measuredPanelWidthPx,
                screenWidthPx = screenWidthPx,
                tolerancePx = fullWidthTolerancePx,
            )
        }
        val sheetShape = rememberUnifiedPanelSheetShape(useSystemBottomCorners = useSystemBottomCorners)
        // M3 sheet 的 shape 会 clipToOutline：圆角 Outline 折线硬裁会吃掉圆角处抗锯齿描边。
        // 容器只切 AABB；可见圆角 + 描边交给玻璃背板 SDF 与 UnifiedOverlayDialogChromeOverlays（与弹窗同源）。
        val sheetClipShape = sheetShape.asSdfVisibleClipShape()
        DisposableEffect(Unit) {
            val token = UnifiedPanelNoFocusWindowGate.arm()
            onDispose { UnifiedPanelNoFocusWindowGate.disarm(token) }
        }
        ModalBottomSheet(
            onDismissRequest = {
                // M3 遮罩/返回：此时 hide 动画往往已结束；标记 dismissing 防止 reshow，再走清理
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "onDismissRequest: back/clickOutside cleanup")
                isDismissing = true
                dismissSheetAnimated()
            },
            sheetState = sheetState,
            modifier = if (with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp) {
                modifier.widthIn(max = UnifiedPanelTabletWidthDp.dp)
            } else {
                modifier
            },
            containerColor = sheetContainerColor,
            scrimColor = Color.Transparent,
            shape = sheetClipShape,
            dragHandle = null,
            // v14810 bug2+QA：置 0 让背板与内容都沉浸延伸至导航区（用户要求内容也进入小白条区域）
            contentWindowInsets = { WindowInsets(0) },
            properties = ModalBottomSheetProperties(
                securePolicy = SecureFlagPolicy.Inherit,
                shouldDismissOnBackPress = true,
                shouldDismissOnClickOutside = true
            ),
        ) {
            val view = LocalView.current
            val sheetBackDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            SideEffect { panelBackDispatcher[0] = sheetBackDispatcher }
            DisposableEffect(Unit) { onDispose { panelBackDispatcher[0] = null } }
            SideEffect {
                val parent = view.parent
                // 只绑定 window 引用；dimAmount 由 offset 回调内 [windowDimApplier] 更新，避免经 composition 重组 glass
                val window = (parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                    ?: parent?.let { p ->
                        try {
                            val field = p.javaClass.getDeclaredField("mWindow")
                            field.isAccessible = true
                            field.get(p) as? Window
                        } catch (_: Exception) { null }
                    }
                if (window != null && windowDimApplier.window !== window) {
                    windowDimApplier.window = window
                    window.applyUnifiedPanelNoTextInputPolicy()
                }
            }
            // 独立 Dialog window：本窗 HDR 光晕 overlay + 从 Activity 传入的 capable/保护窗。
            val panelGlowCoordinator = remember { com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator() }
            CompositionLocalProvider(
                LocalOverlayChromeHost provides true,
                LocalInsidePageBackdropSource provides false,
                LocalPageContentBackdrop provides rootPageContentBackdrop,
                LocalTopBarBackdrop provides null,
                com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlowOverlayCoordinator provides panelGlowCoordinator,
                LocalHdrCapabilities provides LocalHdrCapabilities.current,
                LocalUiPerformanceGate provides LocalUiPerformanceGate.current,
            ) {
                ProvideUiWidthDensity {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                    ) {
                        // 面板高度随内容形变，光晕 Surface 不得跟着改尺寸（拉伸错位 + SC 重建弄死 GL 线程）。
                        val glowSurfaceHeightPx = with(LocalDensity.current) {
                            unifiedPanelMaxSheetHeightPx(
                                containerHeightPx = containerHeightPx,
                                maxHeightFraction = maxHeightFraction,
                                handleRowHeightPx = UnifiedPanelDragHandleRowHeight.toPx(),
                                minSheetHeightPx = UnifiedPanelMinContentHeight.toPx(),
                            )
                        }
                        com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot(
                            layerHdr = com.xmankevin.lightspot.ui.business.rememberHdrGlowLayerHdr(),
                            modifier = Modifier
                                .matchParentSize()
                                .hdrGlowSurfaceStableHeight(glowSurfaceHeightPx),
                        )
                        SideEffect {
                            measuredPanelWidthPx = with(panelShapeDensity) { maxWidth.roundToPx() }
                        }
                        // 与 UnifiedDialog 同理：菜单须画在本 Dialog window；根级 Activity 层会被 sheet 盖住。
                        val menuOverlayState = LocalUnifiedMenuOverlayState.current
                        val dialogOverlayState = LocalUnifiedDialogOverlayState.current
                        DisposableEffect(menuOverlayState, dialogOverlayState) {
                            if (menuOverlayState != null) {
                                menuOverlayState.panelSheetHostActive = true
                            }
                            if (dialogOverlayState != null) {
                                dialogOverlayState.panelSheetHostActive = true
                            }
                            onDispose {
                                if (menuOverlayState != null) {
                                    menuOverlayState.panelSheetHostActive = false
                                }
                                if (dialogOverlayState != null) {
                                    dialogOverlayState.panelSheetHostActive = false
                                }
                            }
                        }
                        UnifiedOverlayChromeScope(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(),
                            glassStyle = LiquidGlassSolutionCStyle.Panel,
                        ) {
                            // 方案 C：必须采页内容 Backdrop（官方 Glass Bottom Sheet 同源）。
                            // 禁止在 sheet 内用实色 LayerBackdrop 自建源——blur 后会变成全白/全黑。
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .graphicsLayer {
                                        clip = false
                                        // 顶端误放的第一帧不画。到达收起位之后保持可见，拉起不再藏。
                                        alpha = openFraction.contentAlpha(
                                            offsetPx = runCatching { sheetState.requireOffset() }.getOrElse { Float.NaN },
                                            expandedAnchorPx = UnifiedPanelSheetInternals.anchorPosition(
                                                sheetState,
                                                SheetValue.Expanded,
                                            ),
                                            hiddenAnchorPx = UnifiedPanelSheetInternals.anchorPosition(
                                                sheetState,
                                                SheetValue.Hidden,
                                            ),
                                            containerHeightPx = containerHeightPx,
                                        )
                                    },
                            ) {
                                if (usePanelGlass) {
                                    UnifiedOverlayGlassBackground(
                                        shape = sheetShape,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .zIndex(-1f),
                                        chromeBackdrop = rootPageContentBackdrop,
                                        style = LiquidGlassSolutionCStyle.Panel,
                                    )
                                }
                                // 与弹窗同一套描边 + 缘光；叠在内容之上，避免资讯卡片盖住描边
                                if (usePanelGlass) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .zIndex(1f),
                                    ) {
                                        UnifiedOverlayDialogChromeOverlays(sheetShape)
                                    }
                                }
                                val density = LocalDensity.current
                                val slopPx = with(density) { PanelHorizontalGestureSlopDp.toPx() }
                                var isHorizontalGesture by remember { mutableStateOf(false) }
                                val panelHorizontalScrollConnection = remember(slopPx) {
                                    object : NestedScrollConnection {
                                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                            if (!isHorizontalGesture) return Offset.Zero
                                            return Offset(0f, available.y)
                                        }
                                        override suspend fun onPreFling(available: Velocity): Velocity {
                                            if (!isHorizontalGesture) return Velocity.Zero
                                            return Velocity(0f, available.y)
                                        }
                                    }
                                }
                                val panelBodyBlockSheetDragConnection = remember { unifiedPanelBodyBlockSheetDragConnection() }
                                val absorbPanelBodyVerticalDrag = rememberDraggableState { _ -> }
                                val maxContentHeightDp = (containerHeightPx * maxHeightFraction / density.density).dp
                                var sheetChromeDragging by remember { mutableStateOf(false) }
                                val sheetChromeGesture = remember(sheetState, scope, containerHeightPx) {
                                    Modifier.unifiedPanelSheetChromeGesture(
                                        sheetState = sheetState,
                                        scope = scope,
                                        containerHeightPx = containerHeightPx,
                                        minObservedOffsetPx = { offsetRangeTracker.minOrNull() },
                                        maxObservedOffsetPx = { offsetRangeTracker.maxOrNull() },
                                        onSuppressHideForHandleExpand = { suppressHideForHandleExpand = true },
                                        onFingerDraggingChange = { sheetChromeDragging = it },
                                    )
                                }
                                val bodyAbsorbModifier = Modifier
                                    .draggable(
                                        state = absorbPanelBodyVerticalDrag,
                                        orientation = Orientation.Vertical,
                                        onDragStopped = { },
                                    )
                                    .pointerInput(slopPx) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                                var totalDx = 0f
                                                var totalDy = 0f
                                                while (true) {
                                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                                    if (!event.changes.any { it.pressed }) break
                                                    for (c in event.changes) {
                                                        totalDx += c.positionChange().x
                                                        totalDy += c.positionChange().y
                                                    }
                                                    val adx = kotlin.math.abs(totalDx)
                                                    val ady = kotlin.math.abs(totalDy)
                                                    if (adx > slopPx * 0.6f && adx > ady * 0.6f) isHorizontalGesture = true
                                                }
                                                isHorizontalGesture = false
                                            }
                                        }
                                    }
                                    .nestedScroll(panelBodyBlockSheetDragConnection)
                                    .nestedScroll(panelHorizontalScrollConnection)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .wrapContentHeight()
                                        .heightIn(min = UnifiedPanelMinContentHeight)
                                        .graphicsLayer { clip = false },
                                ) {
                                    UnifiedPanelDragHandleRow(
                                        modifier = sheetChromeGesture,
                                        isDraggingVisual = sheetChromeDragging,
                                    )
                                    // 不再整页 absorb：标题栏挂 chrome 手势可跟手；正文经 [UnifiedPanelBody] 吸收误触。
                                    CompositionLocalProvider(
                                        LocalUnifiedPanelSheetChromeGestureModifier provides sheetChromeGesture,
                                        LocalUnifiedPanelBodyAbsorbModifier provides bodyAbsorbModifier,
                                        LocalPanelContentReadiness provides openHeightGate,
                                        LocalPanelOpeningSnapsContentSize provides panelOpening,
                                    ) {
                                        // 内容和面板共用这一段高度过渡：裁到动画高度，避免内容先跳到终态。
                                        UnifiedAnimateUnclippedContentHeight(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = maxContentHeightDp),
                                            clipToAnimatedHeight = true,
                                            openHeightGate = openHeightGate,
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .wrapContentHeight(),
                                            ) {
                                                content()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // 须盖住面板内容与 glass；坐标系 = 面板 window（与 HDR glow 同窗）
                        UnifiedMenuOverlayLayer(
                            modifier = Modifier
                                .matchParentSize()
                                .zIndex(UnifiedMenuOverlayZIndex),
                            drawAbovePanelHost = true,
                        )
                    }
                }
            }
        }
        // 须在 ModalBottomSheet() 返回后注册：覆盖其内部 SideEffect 的 show=DefaultSpatial / hide=FastEffects，
        // 使遮罩点击收起与拉起同为 380ms FastOutSlowIn（时间反演）。
        SideEffect {
            sheetState.applyUnifiedPanelSymmetricMotionSpecs()
        }
    }
}

/**
 * 统一面板宿主：在调用方层级用 [Modifier.zIndex] 绘制遮罩与面板（与原有行为一致，不使用 Dialog）。
 * 使用方式：用本组件替代「Box(zIndex) + 遮罩 + UnifiedPanel」组合，参数与 [UnifiedPanel] 一致，另增 [onScrimClick]（点击遮罩时由调用方设 dismissRequested 等）。
 *
 * 布局 dead intercept：[UnifiedOverlayBelowTopBar] / [AdaptiveShellChromeState.measuredTopBarHeight]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedPanelWithDialogHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onSheetFractionChange: ((Float) -> Unit)? = null,
    /** 当遮罩/面板展开比例变化时回调，供调用方同步背后模糊与遮罩（如首页/播客页）。 */
    onDisplayFractionChange: ((Float) -> Unit)? = null,
    maxHeightFraction: Float = 0.75f,
    containerColor: Color = LocalCardPanelBackground.current,
    dismissRequested: Boolean = false,
    onScrimClick: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    // 动画期禁止用 sheetFraction State 驱动整页重组；dim 在 UnifiedPanel offset 回调直写 window。
    // 此处仅维护遮罩可点（边缘翻转）与量化后的 displayFraction 回调。
    var scrimClickEnabled by remember { mutableStateOf(false) }
    var lastUiFraction by remember { mutableFloatStateOf(-1f) }
    val overlayHost = LocalOverlayBackdropHost.current
    LaunchedEffect(visible) {
        if (!visible) {
            scrimClickEnabled = false
            lastUiFraction = -1f
            onDisplayFractionChange?.invoke(0f)
            overlayHost?.updatePanelBackdropFromProgress(0f, panelVisible = false)
        }
    }
    DisposableEffect(visible, overlayHost) {
        if (visible) {
            overlayHost?.updatePanelBackdropFromProgress(0f, panelVisible = true)
        }
        onDispose {
            overlayHost?.updatePanelBackdropFromProgress(0f, panelVisible = false)
        }
    }
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val latestOnDisplayFractionChange by rememberUpdatedState(onDisplayFractionChange)
    val pageBackdropCapture = if (visible) resolvePanelPageBackdropCaptureAtCallSite() else null

    if (visible) {
        // 保留透明点击层供 onScrimClick；暗色遮罩为 sheet window dimAmount（非 Compose scrim）
        Box(modifier = Modifier.zIndex(10f).fillMaxSize().unifiedOverlayBelowTopBarDeadZone()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (scrimClickEnabled) Modifier.clickable(
                            indication = null,
                            interactionSource = scrimInteractionSource,
                            onClick = onScrimClick,
                        )
                        else Modifier
                    )
            )
            UnifiedPanel(
                visible = true,
                onDismiss = onDismiss,
                modifier = modifier,
                pageContentBackdropCapture = pageBackdropCapture,
                onSheetFractionChange = { frac ->
                    overlayHost?.updatePanelBackdropFromProgress(
                        progress = frac.coerceIn(0f, 1f),
                        panelVisible = true,
                    )
                    val uiStep = (kotlin.math.round(frac * 20f) / 20f).coerceIn(0f, 1f)
                    val atEdge = frac >= 0.99f || frac <= 0.01f
                    if (atEdge || kotlin.math.abs(uiStep - lastUiFraction) >= 0.05f - 1e-4f) {
                        lastUiFraction = uiStep
                        latestOnDisplayFractionChange?.invoke(
                            if (frac >= 0.99f) 1f else if (frac <= 0.01f) 0f else uiStep,
                        )
                    }
                    val clickEnabled = frac > 0f
                    if (clickEnabled != scrimClickEnabled) {
                        scrimClickEnabled = clickEnabled
                    }
                    onSheetFractionChange?.invoke(frac)
                },
                maxHeightFraction = maxHeightFraction,
                containerColor = containerColor,
                dismissRequested = dismissRequested,
                backdropScrimAlpha = 0f,
                content = content
            )
        }
    }
}

/**
 * 统一面板遮罩显示用 fraction：与 [UnifiedPanel] 的 [onSheetFractionChange] 配合使用。
 * - 拉起 / 收起：均 snap 紧跟 [sheetFraction]（与 sheet offset snapshotFlow 同帧），暗色遮罩与背景模糊同步跟手渐变。
 * - 当弹窗在上方导致 sheet 临时归零（如窗口失焦后 sheetState 重置）时：保持遮罩不闪，等 sheet 重新展开后再跟手，避免「先闪一下再重新展开」的停顿感。
 */
@Composable
fun rememberUnifiedPanelDisplayFraction(
    panelVisible: Boolean,
    sheetFraction: Float
): State<Float> {
    val animatable = remember { Animatable(0f) }
    var holdingForSheetReset by remember { mutableStateOf(false) }
    LaunchedEffect(panelVisible, sheetFraction) {
        val target = sheetFraction.coerceIn(0f, 1f)
        val current = animatable.value
        val branch = when {
            !panelVisible && target == 0f -> "snap_cleanup"
            holdingForSheetReset -> "hold_sheet_reset"
            panelVisible && target == 0f && current > 0.5f -> "sheet_reset_hold"
            else -> "snap_follow"
        }
        if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "displayFraction: panelVisible=$panelVisible sheetFraction=$sheetFraction target=$target current=$current branch=$branch")
        when {
            !panelVisible && target == 0f -> {
                holdingForSheetReset = false
                animatable.snapTo(0f)
            }
            // 弹窗在上方等导致 sheet 临时归零：保持遮罩不闪，维持 1f，等 sheet 重新展开到 0.9 后再跟手
            panelVisible && target == 0f && current > 0.5f -> {
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "displayFraction: sheet reset detected, hold at 1f")
                holdingForSheetReset = true
                animatable.snapTo(1f)
            }
            holdingForSheetReset -> {
                if (target >= 0.9f) {
                    if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "displayFraction: hold end, snapTo target=$target")
                    holdingForSheetReset = false
                    animatable.snapTo(target)
                }
                // target in (0, 0.9)：继续保持 1f，不更新
            }
            kotlin.math.abs(target - current) >= 0.001f -> {
                if (BuildConfig.DEBUG) Log.d(UNIFIED_PANEL_LOG_TAG, "displayFraction: snapTo (follow sheet) target=$target")
                animatable.snapTo(target)
            }
        }
    }
    return remember { derivedStateOf { animatable.value } }
}

