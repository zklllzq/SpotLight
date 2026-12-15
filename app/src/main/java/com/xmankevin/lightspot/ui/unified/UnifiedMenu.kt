package com.xmankevin.lightspot.ui.unified

import android.util.Log
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.menu.MenuWindowMargins
import com.xmankevin.lightspot.ui.unified.menu.menuHorizontalWrapAlignment
import com.xmankevin.lightspot.ui.unified.menu.MenuJointCollapseFollowStore
import com.xmankevin.lightspot.ui.unified.menu.jointCollapseTranslation
import com.xmankevin.lightspot.ui.unified.menu.MenuMotionRoomDp
import com.xmankevin.lightspot.ui.unified.menu.menuEnterExitLayer
import com.xmankevin.lightspot.ui.unified.menu.menuTransformOriginFor
import com.xmankevin.lightspot.ui.unified.menu.resolveMenuCornerAlignment
import androidx.compose.material3.LocalContentColor

import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeHostAlpha
import com.xmankevin.lightspot.ui.unified.chrome.OverlayChromeStrokeTier
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeFloatingShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePanelHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMenuPanelChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarMenuSampleBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayChromeOverlays
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedWindowFrostedOverlayBackground
import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCaptureAtCallSite
import com.xmankevin.lightspot.ui.unified.glass.resolveShellLiquidGlassBackdrop
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.ui.unified.chrome.shellChromeMatchingOrientation
/** 统一弹出菜单圆角。 */
private val MenuShape = RoundedCornerShape(16.dp)

/** 弹出与收起共用这条弹簧（刚度，不是毫秒）。收起若另用更短的 tween，会和弹出对不上。 */
internal const val MenuEnterSpringDurationMs = 420

/** 菜单项逐条落下的错开。 */
internal const val MenuItemStaggerMs = 28

internal val LocalMenuItemStagger = compositionLocalOf<IntArray?> { null }

private const val MenuTransitionDuration = 320

/**
 * 菜单退场完成（含 overlay 清理）后再改宿主内容 / 开下一层浮层的等待时长。
 * 与 [MenuTransitionDuration] 对齐：短于此会与退场动画抢主线程重组导致卡顿。
 * 实际等待还要乘系统动画缩放，见 [menuMotionHoldMs]。
 */
const val UnifiedMenuExitDurationMs: Long = MenuTransitionDuration.toLong()

/** 墙钟 delay 不跟动画缩放。5 倍速下退场还没播完，菜单就会被卸掉，看起来像闪没。 */
internal fun menuMotionHoldMs(unscaledMs: Long, durationScale: Float): Long =
    if (durationScale <= 0f) 0L else (unscaledMs * durationScale).toLong()

private suspend fun delayMenuMotion() {
    val scale = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
    delay(menuMotionHoldMs(MenuTransitionDuration.toLong(), scale))
}

/**
 * 先收起菜单，再在退场完成后执行 [action]。
 *
 * **系统性约定**：凡「点菜单项 → 菜单收起 + 宿主列表/正文会变」须走本路径（或经
 * [LocalUnifiedMenuItemActivation] 由 [UnifiedMenuItem] 自动走），禁止在 onClick 里同步改宿主内容。
 * 若 [UnifiedMenuItem] 已自动 activate，onClick 内勿再套一层 [closeMenuThen]（会双重等待）。
 */
fun closeMenuThen(
    scope: CoroutineScope,
    closeMenu: () -> Unit,
    delayMs: Long = UnifiedMenuExitDurationMs,
    action: () -> Unit
) {
    closeMenu()
    scope.launch {
        val scale = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
        delay(menuMotionHoldMs(delayMs, scale))
        action()
    }
}

/**
 * 挂在 [UnifiedMenuOverlayProvider]：生命周期长于单次菜单树，避免 Tag 菜单卸树后
 * 延迟动作被 rememberCoroutineScope 取消。
 */
val LocalUnifiedMenuActionScope = staticCompositionLocalOf<CoroutineScope?> { null }

/** 当前活动菜单的 dismiss；由 [UnifiedMenuOverlayHost] 注入。 */
val LocalUnifiedMenuDismissRequest = staticCompositionLocalOf<(() -> Unit)?> { null }

fun interface UnifiedMenuItemActivation {
    fun activate(action: () -> Unit)
}

/**
 * 菜单项点击：先 dismiss，退场后再执行 action。由 OverlayHost 提供；
 * [UnifiedMenuItem] 默认走此路径。
 */
val LocalUnifiedMenuItemActivation = staticCompositionLocalOf<UnifiedMenuItemActivation?> { null }

/** M3 菜单最小宽度（dp）。 */
private const val MenuMinWidthDp = 110

/** 未指定 [contentMaxWidthDp] 时的默认上限；280 会让播客个性化等长文案折成两行。 */
internal const val MenuDefaultMaxWidthDp = 320

/** 菜单项内容 padding，与 Material3 风格一致。 */
internal val MenuItemHorizontalPadding = 12.dp
internal val MenuItemVerticalPadding = 8.dp
internal val MenuItemIconSpacing = 8.dp
internal val MenuItemMinHeight = 48.dp

/** 菜单与屏幕上下左右边缘的最小间距（32dp）。 */
private val MenuScreenEdgeMarginDp = 32.dp

/** 菜单弹出/收起时面板缩放起点（与 1.4.7.01 scaleIn/scaleOut 一致）。 */
private const val MenuSurfaceInitialScale = 0.7f

/**
 * 全局菜单 overlay zIndex：高于 [UnifiedDialogOverlayZIndex]，低于旋转冻结 100f。
 * 须盖住同窗弹窗，否则弹窗内 [UnifiedMenuSettingRow] 等拉起的菜单会画在弹窗背板之下（不可见/不可点）。
 * 页内按压 chrome 的 elevate 是内容树局部 zIndex，不与本根级常量比高低。
 */
internal val UnifiedMenuOverlayZIndex = 97f

/**
 * 菜单（含二级）采样：与弹窗同一套当前全页源。
 * 前台 Host（竖屏文章/子栈）优先，否则 Scaffold [LocalPageContent*]。
 * 全页源已含顶栏与筛选区；菜单在 Activity overlay、源外，不自采样。
 */

@Composable
internal fun resolveMenuPageBackdropCapture(): com.kyant.backdrop.backdrops.LayerBackdrop? =
    resolveDialogPageBackdropCaptureAtCallSite()

/**
 * 统一菜单运行时：唯一活动菜单实例 + 二级菜单槽。
 * [UnifiedMenu] 注册配置；[UnifiedMenuOverlayLayer] 统一绘制一级/二级面板。
 */
@Stable
internal class UnifiedMenuOverlayState internal constructor() {
    internal var entry by mutableStateOf<UnifiedMenuOverlayEntry?>(null)
        private set

    private val ownerDismissCallbacks = mutableMapOf<Any, () -> Unit>()

    internal val submenuSlot = UnifiedMenuSubmenuSlot()

    /** 横屏父子级分割线 X（窗口 px），左 pane 宽度；0 = 竖屏单 pane。 */
    internal var paneSplitPx by mutableIntStateOf(0)

    /** 分栏 [Row] 左缘窗口 X（px），与 [paneSplitPx] 相加为分割线窗口坐标。 */
    internal var splitPaneRowOriginWindowX by mutableIntStateOf(0)

    /** 当前活动菜单 anchor 所在 pane；根级 overlay 用它定位，退场结束前不得清空。 */
    internal var menuSplitPaneSide by mutableStateOf<SplitPaneMenuHostSide?>(null)

    /**
     * [UnifiedPanel] ModalBottomSheet 独立 Dialog window 内已挂同窗 [UnifiedMenuOverlayLayer] 时为 true。
     * 根级 Layer 须跳过，否则菜单画在 Activity 窗（被 sheet 盖住 / 坐标系错位）而不可见。
     */
    internal var panelSheetHostActive by mutableStateOf(false)

    internal fun registerOwnerDismiss(owner: Any, onDismiss: () -> Unit) {
        ownerDismissCallbacks[owner] = onDismiss
    }

    internal fun unregisterOwnerDismiss(owner: Any) {
        ownerDismissCallbacks.remove(owner)
    }

    /**
     * 收起当前 overlay 菜单并同步通知注册方把本地 [UnifiedMenu.expanded] 置 false。
     * @param immediate 导航/切内容时 true，跳过退场动画并立刻清 entry。
     */
    internal fun dismissActiveMenu(immediate: Boolean = false) {
        val current = entry ?: return
        ownerDismissCallbacks[current.owner]?.invoke()
        if (immediate) {
            entry = null
            submenuSlot.clear()
            menuSplitPaneSide = null
        } else {
            markExpanded(false)
        }
    }

    internal fun publish(entry: UnifiedMenuOverlayEntry) {
        if (shouldSkipRedundantUnifiedMenuPublish(this.entry, entry)) return
        val previousOwner = this.entry?.owner
        if (previousOwner != null && previousOwner !== entry.owner) {
            ownerDismissCallbacks.forEach { (owner, onDismiss) ->
                if (owner !== entry.owner) {
                    onDismiss()
                }
            }
        }
        this.entry = entry
    }

    internal fun markExpanded(expanded: Boolean) {
        entry = entry?.copy(expanded = expanded)
        if (!expanded && submenuSlot.expanded) {
            // 只收起展开标记。内容和锚点留到退场播完再清，否则二级菜单会从树上直接拆掉。
            submenuSlot.onDismiss()
            submenuSlot.expanded = false
        }
    }

    internal fun clear(owner: Any) {
        if (entry?.owner === owner) {
            entry = null
            submenuSlot.clear()
            menuSplitPaneSide = null
        }
    }

    internal fun clearIfExpandedClosed() {
        if (entry?.expanded == false) {
            entry = null
            submenuSlot.clear()
            menuSplitPaneSide = null
        }
    }
}

/** 二级菜单槽：由 [UnifiedMenuItemWithSubmenu] 写入，[UnifiedMenuOverlayHost] 读取。 */
@Stable
internal class UnifiedMenuSubmenuSlot {
    internal var anchor by mutableStateOf<IntRect?>(null)
    internal var expanded by mutableStateOf(false)
    internal var onDismiss: () -> Unit = {}
    internal var content: (@Composable () -> Unit)? by mutableStateOf(null)
    /** 首次有效测量后锁定弹出侧，避免宽度 0→实宽时 transformOrigin 翻转。 */
    internal var latchedPopupOnEndSide: Boolean? = null

    internal fun clear() {
        if (expanded) {
            onDismiss()
        }
        anchor = null
        expanded = false
        onDismiss = {}
        content = null
        latchedPopupOnEndSide = null
    }
}

/** 一级菜单内容区：二级菜单注册/更新/关闭。 */
internal interface UnifiedMenuSubmenuController {
    fun openSubmenu(anchorInWindow: IntRect, onDismiss: () -> Unit, content: @Composable () -> Unit)
    fun updateSubmenuAnchor(anchorInWindow: IntRect)
    fun closeSubmenu()
}

private class UnifiedMenuSubmenuControllerImpl(
    private val overlayState: UnifiedMenuOverlayState,
) : UnifiedMenuSubmenuController {
    override fun openSubmenu(
        anchorInWindow: IntRect,
        onDismiss: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        overlayState.submenuSlot.latchedPopupOnEndSide = null
        overlayState.submenuSlot.anchor = anchorInWindow
        overlayState.submenuSlot.onDismiss = onDismiss
        overlayState.submenuSlot.content = content
        overlayState.submenuSlot.expanded = true
    }

    override fun updateSubmenuAnchor(anchorInWindow: IntRect) {
        if (overlayState.submenuSlot.expanded && overlayState.submenuSlot.anchor != anchorInWindow) {
            overlayState.submenuSlot.anchor = anchorInWindow
        }
    }

    override fun closeSubmenu() {
        if (overlayState.submenuSlot.expanded) {
            overlayState.submenuSlot.expanded = false
            overlayState.submenuSlot.onDismiss()
        }
    }
}

internal val LocalUnifiedMenuSubmenuController =
    staticCompositionLocalOf<UnifiedMenuSubmenuController?> { null }

internal data class UnifiedMenuOverlayEntry(
    val owner: Any,
    val anchorBoundsInWindow: IntRect,
    val expanded: Boolean,
    val onDismissRequest: () -> Unit,
    /** 对齐由 [resolveMenuCornerAlignment] 按几何自动解算（design D7）；此处仅保留额外微调偏移。 */
    val popupOffset: IntOffset,
    val containerColor: Color,
    val maxHeightDp: Int,
    val contentMaxWidthDp: Int?,
    val contentHorizontalPadding: Dp,
    val bottomMarginDp: Dp,
    val modifier: Modifier,
    /** 方案 C：发布时捕获的页内容 Backdrop（根 overlay 树外无 Local）。 */
    val chromeBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop?,
    /**
     * 发布页的 HDR 采样槽。根级 overlay 树外读不到页内 Local；不带过来，菜单玻璃在 HDR 图上
     * 只能采到 SurfaceView 挖出的透明洞。
     */
    val hdrSlotRegistry: HdrGlassSampleSlotRegistry? = null,
    /** 横屏分栏：首次 publish 锁定 anchor 所在 pane，退场动画完成前不得重算/清空。 */
    val menuSplitPaneSide: SplitPaneMenuHostSide? = null,
    val content: @Composable () -> Unit,
)

internal val LocalUnifiedMenuOverlayState = staticCompositionLocalOf<UnifiedMenuOverlayState?> { null }

@Composable
fun UnifiedMenuOverlayProvider(content: @Composable () -> Unit) {
    val state = remember { UnifiedMenuOverlayState() }
    // 须长于单次菜单 Composition：Tag 菜单卸树后仍要跑 closeMenuThen 延迟动作
    val actionScope = rememberCoroutineScope()
    CompositionLocalProvider(
        LocalUnifiedMenuOverlayState provides state,
        LocalUnifiedMenuActionScope provides actionScope,
    ) {
        content()
    }
}

/** 菜单与触发控件的间距（`unified-components` 铁律锁定 4dp；原先由各 call site 写进 `popupOffset.y`）。 */
private val MenuAnchorGapDp = 4.dp

/**
 * 菜单弹出/收起：与弹窗 overlay 同源——同一 [graphicsLayer] 上写 alpha+scale，
 * **禁止** AnimatedVisibility fadeIn（其 ModulateAlpha 会让方案 C 采不到页源）。
 * 淡入淡出期间该层整层合成（Offscreen）后乘透明度。
 */
@Composable
private fun UnifiedMenuAnimatedPanel(
    visible: Boolean,
    menuTransformOrigin: TransformOrigin,
    wrapAlignment: Alignment.Horizontal,
    modifier: Modifier,
    containerColor: Color,
    chromeBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    jointCollapse: MenuJointCollapseFollowStore? = null,
    content: @Composable () -> Unit,
) {
    val visibilitySpec: AnimationSpec<Float> =
        spring(dampingRatio = 0.86f, stiffness = MenuEnterSpringDurationMs.toFloat())
    val motionRoomPx = with(LocalDensity.current) { MenuMotionRoomDp.toPx() }
    val hostAlpha = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = visibilitySpec,
        label = "menuHostAlpha",
    )
    val panelScale = animateFloatAsState(
        targetValue = if (visible) 1f else MenuSurfaceInitialScale,
        animationSpec = visibilitySpec,
        label = "menuPanelScale",
    )
    val hostAlphaProvider = remember(hostAlpha) { { hostAlpha.value } }
    val shadowElevationScale = remember(hostAlpha, panelScale) {
        { panelScale.value * hostAlpha.value }
    }
    jointCollapse?.scale = { panelScale.value }
    var menuEnterGeneration by remember { mutableIntStateOf(0) }
    var menuEnterTracking by remember { mutableStateOf(false) }
    if (visible && !menuEnterTracking) {
        menuEnterTracking = true
        menuEnterGeneration++
    } else if (!visible && menuEnterTracking) {
        menuEnterTracking = false
    }
    CompositionLocalProvider(
        LocalUnifiedInteractiveChromeHostAlpha provides hostAlphaProvider,
    ) {
        Box(
            modifier = Modifier
                .wrapContentWidth(wrapAlignment)
                .menuEnterExitLayer(menuTransformOrigin, motionRoomPx) {
                    clip = false
                    val fade = hostAlpha.value
                    // 整层合成后统一乘透明度（组透明度）。HDR 图上玻璃不被挖空靠的是淡入淡出期采页快照，
                    // 见 HdrAugmentedBackdrop，与这里的合成策略无关。
                    compositingStrategy = if (fade < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    alpha = fade
                    scaleX = panelScale.value
                    scaleY = panelScale.value
                },
        ) {
            UnifiedMenuOverlaySurface(
                modifier = modifier,
                containerColor = containerColor,
                chromeBackdrop = chromeBackdrop,
                shadowElevation = UnifiedChromeFloatingShadowElevation,
                shadowElevationScale = shadowElevationScale,
                content = {
                    key(menuEnterGeneration) {
                        val stagger = remember(menuEnterGeneration) { intArrayOf(0) }
                        CompositionLocalProvider(LocalMenuItemStagger provides stagger) {
                            content()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun UnifiedMenuPanelColumn(
    modifier: Modifier,
    contentMaxWidthDp: Int?,
    maxHeightDp: Int,
    contentHorizontalPadding: Dp,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .widthIn(
                min = MenuMinWidthDp.dp,
                max = (contentMaxWidthDp ?: MenuDefaultMaxWidthDp).dp,
            )
            .width(IntrinsicSize.Max)
            .wrapContentWidth()
            .heightIn(max = maxHeightDp.dp)
            .padding(horizontal = contentHorizontalPadding)
            .verticalScroll(rememberScrollState()),
    ) {
        content()
    }
}

@Suppress("ModifierParameter")
@Composable
private fun UnifiedMenuOverlayPanelContent(
    columnModifier: Modifier,
    surfaceModifier: Modifier,
    containerColor: Color,
    chromeBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    contentMaxWidthDp: Int?,
    maxHeightDp: Int,
    contentHorizontalPadding: Dp,
    content: @Composable () -> Unit,
) {
    UnifiedMenuOverlaySurface(
        modifier = surfaceModifier,
        containerColor = containerColor,
        chromeBackdrop = chromeBackdrop,
    ) {
        UnifiedMenuPanelColumn(
            modifier = columnModifier,
            contentMaxWidthDp = contentMaxWidthDp,
            maxHeightDp = maxHeightDp,
            contentHorizontalPadding = contentHorizontalPadding,
            content = content,
        )
    }
}

/** 一级/二级菜单统一宿主：全屏 dismiss + 测量/展示分离（SubcomposeLayout 内 AnimatedVisibility 会吞动画）。 */
@Composable
private fun UnifiedMenuOverlayHost(
    contentVisible: Boolean,
    anchorBoundsInWindow: IntRect,
    popupOffset: IntOffset,
    containerColor: Color,
    maxHeightDp: Int,
    contentMaxWidthDp: Int?,
    contentHorizontalPadding: Dp,
    bottomMarginDp: Dp,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    columnModifier: Modifier = Modifier,
    chromeBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    submenuController: UnifiedMenuSubmenuController,
    submenuSlot: UnifiedMenuSubmenuSlot,
    submenuContentVisible: Boolean,
    paneSplitPx: Int = 0,
    splitPaneRowOriginWindowX: Int = 0,
    splitPaneHostSide: SplitPaneMenuHostSide? = null,
    content: @Composable () -> Unit,
) {
    val activeSubmenuAnchor = submenuSlot.anchor
    val activeSubmenuContent = submenuSlot.content
    val density = LocalDensity.current
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val windowSize = LocalWindowInfo.current.containerSize
    val marginPx = with(density) { MenuScreenEdgeMarginDp.roundToPx() }
    val bottomMarginPx = with(density) { bottomMarginDp.roundToPx() }
    val gapPx = with(density) { MenuAnchorGapDp.roundToPx() }
    val margins = remember(marginPx, bottomMarginPx) {
        MenuWindowMargins(
            left = marginPx,
            top = marginPx,
            right = marginPx,
            bottom = maxOf(marginPx, bottomMarginPx),
        )
    }
    val windowPx = remember(windowSize) {
        IntSize(windowSize.width, windowSize.height)
    }
    val splitLineWindowX = remember(paneSplitPx, splitPaneRowOriginWindowX) {
        resolveSplitPaneDividerWindowX(paneSplitPx, splitPaneRowOriginWindowX)
    }
    var containerOffset by remember { mutableStateOf(IntOffset.Zero) }
    val relativeAnchor = remember(anchorBoundsInWindow, containerOffset) {
        IntRect(
            left = anchorBoundsInWindow.left - containerOffset.x,
            top = anchorBoundsInWindow.top - containerOffset.y,
            right = anchorBoundsInWindow.right - containerOffset.x,
            bottom = anchorBoundsInWindow.bottom - containerOffset.y,
        )
    }
    val panePlacement = remember(
        relativeAnchor,
        containerOffset,
        windowPx,
        paneSplitPx,
        splitLineWindowX,
        splitPaneRowOriginWindowX,
        splitPaneHostSide,
    ) {
        resolveMenuPanePlacementForHost(
            relativeAnchor = relativeAnchor,
            containerOffset = containerOffset,
            windowPx = windowPx,
            paneSplitPx = paneSplitPx,
            splitLineWindowX = splitLineWindowX,
            splitPaneRowOriginWindowX = splitPaneRowOriginWindowX,
            splitPaneHostSide = splitPaneHostSide,
        )
    }
    val growRoomDp = remember(panePlacement, margins, gapPx, density) {
        with(density) {
            com.xmankevin.lightspot.ui.unified.menu.menuRoomInGrowDirection(
                anchorRect = panePlacement.anchorInPane,
                windowSize = panePlacement.paneSize,
                margins = margins,
                gapPx = gapPx,
            ).toDp()
        }
    }
    // 共享角依赖**已测量**的菜单尺寸，故在 SubcomposeLayout 内测完再解；测量阶段先用起始边贴边
    // （`wrapContentWidth` 只影响子级在约束内的摆放，不改变测得宽度，故不影响解算输入）。
    val surfaceModifierFor: (Alignment.Horizontal) -> Modifier = { wrap ->
        Modifier
            .widthIn(
                min = MenuMinWidthDp.dp,
                max = (contentMaxWidthDp ?: MenuDefaultMaxWidthDp).dp,
            )
            .heightIn(max = growRoomDp)
            .wrapContentWidth(wrap)
    }
    val jointCollapse = remember { MenuJointCollapseFollowStore() }
    val menuActionScope = LocalUnifiedMenuActionScope.current
    val updatedOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val itemActivation = remember(menuActionScope) {
        if (menuActionScope == null) {
            null
        } else {
            UnifiedMenuItemActivation { action ->
                closeMenuThen(
                    scope = menuActionScope,
                    closeMenu = { updatedOnDismissRequest() },
                    action = action,
                )
            }
        }
    }
        Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                containerOffset = IntOffset(rect.left.toInt(), rect.top.toInt())
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onDismissRequest) {
                    detectTapGestures(onTap = { onDismissRequest() })
                },
        )
        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val looseConstraints = Constraints(
                maxWidth = constraints.maxWidth,
                maxHeight = constraints.maxHeight,
            )
            val measurePlaceable = subcompose("unified_menu_measure") {
                CompositionLocalProvider(
                    LocalUnifiedMenuDismissRequest provides onDismissRequest,
                    LocalUnifiedMenuItemActivation provides itemActivation,
                ) {
                    UnifiedMenuOverlayPanelContent(
                        columnModifier = columnModifier,
                        surfaceModifier = surfaceModifierFor(Alignment.Start),
                        containerColor = containerColor,
                        chromeBackdrop = chromeBackdrop,
                        contentMaxWidthDp = contentMaxWidthDp,
                        maxHeightDp = maxHeightDp,
                        contentHorizontalPadding = contentHorizontalPadding,
                        content = content,
                    )
                }
            }.first().measure(looseConstraints)
            val menuSize = IntSize(measurePlaceable.width, measurePlaceable.height)
            val corner = resolveMenuCornerAlignment(
                anchorRect = panePlacement.anchorInPane,
                menuSize = menuSize,
                windowSize = panePlacement.paneSize,
                margins = margins,
                gapPx = gapPx,
                layoutDirection = layoutDirection,
            )
            val menuPos = MenuPopupPositionProvider(
                corner = corner,
                offset = popupOffset,
                marginPx = marginPx,
                gapPx = gapPx,
                bottomMarginPx = bottomMarginPx,
            ).calculatePosition(
                panePlacement.anchorInPane,
                panePlacement.paneSize,
                layoutDirection,
                menuSize,
            ) + IntOffset(panePlacement.paneDeltaX, 0)
            jointCollapse.place(menuPos.x, menuPos.y, menuSize.width, menuSize.height, menuTransformOriginFor(corner, layoutDirection), !contentVisible)
            val wrapAlignment = menuHorizontalWrapAlignment(corner)
            val displayPlaceable = subcompose("unified_menu_display") {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.offset { menuPos }) {
                            UnifiedMenuAnimatedPanel(
                            visible = contentVisible,
                            menuTransformOrigin = menuTransformOriginFor(corner, layoutDirection),
                            wrapAlignment = wrapAlignment,
                            modifier = surfaceModifierFor(wrapAlignment),
                            containerColor = containerColor,
                            chromeBackdrop = chromeBackdrop,
                            jointCollapse = jointCollapse,
                        ) {
                            CompositionLocalProvider(
                                LocalUnifiedMenuSubmenuController provides submenuController,
                                LocalUnifiedMenuDismissRequest provides onDismissRequest,
                                LocalUnifiedMenuItemActivation provides itemActivation,
                            ) {
                                UnifiedMenuPanelColumn(
                                    modifier = columnModifier,
                                    contentMaxWidthDp = contentMaxWidthDp,
                                    maxHeightDp = maxHeightDp,
                                    contentHorizontalPadding = contentHorizontalPadding,
                                    content = content,
                                )
                            }
                        }
                    }
                }
            }.first().measure(constraints)
            layout(constraints.maxWidth, constraints.maxHeight) {
                displayPlaceable.place(0, 0)
            }
        }
        if (activeSubmenuAnchor != null && activeSubmenuContent != null) {
            val relativeSubmenuAnchor = IntRect(
                left = activeSubmenuAnchor.left - containerOffset.x,
                top = activeSubmenuAnchor.top - containerOffset.y,
                right = activeSubmenuAnchor.right - containerOffset.x,
                bottom = activeSubmenuAnchor.bottom - containerOffset.y,
            )
            val submenuGapPx = with(density) { SubmenuGapDp.roundToPx() }
            val minPopupWidthPx = with(density) { SubmenuMinWidthForPlacementDp.roundToPx() }
            val submenuPositionProvider = remember(
                submenuGapPx,
                marginPx,
                bottomMarginPx,
                minPopupWidthPx,
            ) {
                SubmenuPopupPositionProvider(
                    gapPx = submenuGapPx,
                    marginPx = marginPx,
                    bottomMarginPx = bottomMarginPx,
                    minPopupWidthPx = minPopupWidthPx,
                )
            }
            val submenuMaxWidthDp = contentMaxWidthDp ?: MenuDefaultMaxWidthDp
            val submenuSurfaceModifier = Modifier
                .widthIn(min = MenuMinWidthDp.dp, max = submenuMaxWidthDp.dp)
                .wrapContentWidth(Alignment.Start)
            // 横屏父子级分割线（窗口坐标 px）；0 = 竖屏单 pane。由 overlayState 从调用方捕获传入。
            SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                val submenuRoomPx = submenuRoomBelowTrigger(
                    triggerTop = relativeSubmenuAnchor.top,
                    windowHeight = constraints.maxHeight,
                    marginPx = marginPx,
                    bottomMarginPx = bottomMarginPx,
                )
                val submenuRoomDp = submenuRoomPx.toDp()
                val measurePlaceable = subcompose("unified_submenu_measure") {
                    // 测量仅用 content 列（不含毛玻璃背板），避免 measure 阶段 Backdrop 采样源注册
                    // 与 display 阶段冲突导致二级菜单背板渲染异常（白色矩形）
                    UnifiedMenuPanelColumn(
                        modifier = submenuSurfaceModifier,
                        contentMaxWidthDp = submenuMaxWidthDp,
                        maxHeightDp = maxHeightDp,
                        contentHorizontalPadding = contentHorizontalPadding,
                        content = activeSubmenuContent,
                    )
                }.first().measure(
                    Constraints(
                        maxWidth = constraints.maxWidth,
                        maxHeight = submenuRoomPx.coerceAtMost(constraints.maxHeight),
                    ),
                )
                // 架构修复：二级菜单定位在 anchor 所在 pane 坐标系内，与一级菜单同 pane，不跨分割线。
                val submenuPlacement = resolveMenuPanePlacementForHost(
                    relativeAnchor = relativeSubmenuAnchor,
                    containerOffset = containerOffset,
                    windowPx = IntSize(constraints.maxWidth, constraints.maxHeight),
                    paneSplitPx = paneSplitPx,
                    splitLineWindowX = splitLineWindowX,
                    splitPaneRowOriginWindowX = splitPaneRowOriginWindowX,
                    splitPaneHostSide = if (paneSplitPx > 0) {
                        val anchorLeftWindow = relativeSubmenuAnchor.left + containerOffset.x
                        if (anchorLeftWindow < splitLineWindowX) {
                            SplitPaneMenuHostSide.Left
                        } else {
                            SplitPaneMenuHostSide.Right
                        }
                    } else {
                        null
                    },
                )
                val submenuPos = submenuPositionProvider.calculatePosition(
                    submenuPlacement.anchorInPane,
                    submenuPlacement.paneSize,
                    layoutDirection,
                    IntSize(measurePlaceable.width, measurePlaceable.height),
                ) + IntOffset(submenuPlacement.paneDeltaX, 0)
                if (measurePlaceable.width > 0 && submenuSlot.latchedPopupOnEndSide == null) {
                    submenuSlot.latchedPopupOnEndSide = submenuPos.x >= relativeSubmenuAnchor.right
                }
                val submenuOnEndSide = submenuSlot.latchedPopupOnEndSide
                    ?: (submenuPos.x >= relativeSubmenuAnchor.right)
                val submenuTransformOrigin = if (submenuOnEndSide) {
                    TransformOrigin(0f, 0f)
                } else {
                    TransformOrigin(1f, 0f)
                }
                val submenuWrapAlignment = if (submenuOnEndSide) {
                    Alignment.Start
                } else {
                    Alignment.End
                }
                jointCollapse.trackContact(
                    if (submenuOnEndSide) submenuPos.x.toFloat() else submenuPos.x + measurePlaceable.width.toFloat(),
                    submenuPos.y.toFloat(),
                )
                val displayPlaceable = subcompose("unified_submenu_display") {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.offset { submenuPos }.jointCollapseTranslation(jointCollapse)) {
                            if (UnifiedHostHookStore.debugDiagnostics) {
                                Log.d(
                                    "UniMenuFix",
                                    "submenu display backdrop: chromeBackdrop=${chromeBackdrop != null} " +
                                        "chromeBackdropHash=${chromeBackdrop?.let { System.identityHashCode(it) }}",
                                )
                            }
                            UnifiedMenuAnimatedPanel(
                                visible = submenuContentVisible,
                                menuTransformOrigin = submenuTransformOrigin,
                                wrapAlignment = submenuWrapAlignment,
                                modifier = submenuSurfaceModifier.heightIn(max = submenuRoomDp),
                                containerColor = containerColor,
                                chromeBackdrop = chromeBackdrop,
                            ) {
                                CompositionLocalProvider(
                                    LocalUnifiedMenuDismissRequest provides onDismissRequest,
                                    LocalUnifiedMenuItemActivation provides itemActivation,
                                ) {
                                    UnifiedMenuPanelColumn(
                                        modifier = Modifier,
                                        contentMaxWidthDp = submenuMaxWidthDp,
                                        maxHeightDp = maxHeightDp,
                                        contentHorizontalPadding = contentHorizontalPadding,
                                        content = activeSubmenuContent,
                                    )
                                }
                            }
                        }
                    }
                }.first().measure(constraints)
                layout(constraints.maxWidth, constraints.maxHeight) {
                    displayPlaceable.place(0, 0)
                }
            }
        }
    }
}

/**
 * Activity 根级菜单绘制层（须在 [UnifiedMenuOverlayProvider] 子树内、如 MainActivity 根 Box 末项）。
 * 页内 / 同窗弹窗触发的菜单在此渲染；[UnifiedPanel] 独立 Dialog window 须在 sheet 内再挂一层
 *（[drawAbovePanelHost]=true），与 [UnifiedDialogOverlayLayer] 内嵌菜单层同理。
 *
 * @param drawAboveDialogHost 为 true 时由 [UnifiedDialogOverlayLayer] 内嵌调用，画在弹窗卡片之上；
 * 根级调用在弹窗可见时跳过绘制，避免菜单落在弹窗背板之下。
 * @param drawAbovePanelHost 为 true 时由 [UnifiedPanel] ModalBottomSheet 内嵌调用，画在面板同窗；
 * 根级调用在面板 sheet 活跃时跳过，避免菜单落在 Activity 窗被 sheet 盖住。
 *
 * 横屏父子级与竖屏共用本根级层：Row 内 overlay 落在 [AdaptiveScaffold] 页
 * [layerBackdrop] 里，全屏 dismiss 点不到；采样已在 publish 时注入快照。
 */
@Composable
fun UnifiedMenuOverlayLayer(
    modifier: Modifier = Modifier,
    drawAboveDialogHost: Boolean = false,
    drawAbovePanelHost: Boolean = false,
) {
    val overlayState = LocalUnifiedMenuOverlayState.current ?: return
    val dialogOverlayState = LocalUnifiedDialogOverlayState.current
    val dialogShowing = dialogOverlayState?.entry != null
    if (dialogShowing && !drawAboveDialogHost) {
        return
    }
    if (overlayState.panelSheetHostActive && !drawAbovePanelHost) {
        return
    }
    val entry = overlayState.entry ?: return
    val submenuSlot = overlayState.submenuSlot
    val submenuController = remember(overlayState) { UnifiedMenuSubmenuControllerImpl(overlayState) }
    var shellVisible by remember(entry.owner) { mutableStateOf(false) }
    var contentVisible by remember(entry.owner) { mutableStateOf(false) }
    var submenuContentVisible by remember(entry.owner) { mutableStateOf(false) }
    LaunchedEffect(entry.owner, entry.expanded) {
        if (entry.expanded) {
            shellVisible = true
            contentVisible = false
            submenuContentVisible = false
            withFrameMillis { }
            contentVisible = true
        } else {
            contentVisible = false
            submenuContentVisible = false
            delayMenuMotion()
            withFrameMillis { }
            shellVisible = false
            overlayState.clearIfExpandedClosed()
        }
    }
    LaunchedEffect(entry.owner, submenuSlot.expanded, entry.expanded) {
        if (!entry.expanded || !submenuSlot.expanded) {
            if (submenuContentVisible) {
                submenuContentVisible = false
                delayMenuMotion()
                withFrameMillis { }
                if (!submenuSlot.expanded) {
                    submenuSlot.content = null
                    submenuSlot.anchor = null
                }
            }
            return@LaunchedEffect
        }
        while (submenuSlot.anchor == null) {
            withFrameMillis { }
        }
        if (shouldPlaySubmenuEnterAnimation(submenuSlot.expanded, submenuContentVisible)) {
            submenuContentVisible = false
            withFrameMillis { }
            submenuContentVisible = true
        }
    }
    if (!shellVisible || entry.anchorBoundsInWindow.width <= 0 || entry.anchorBoundsInWindow.height <= 0) {
        return
    }
    // 根级 overlay 树外无页内 Local；注入一级菜单捕获的全页源快照。
    // 二级 UnifiedMenu 须读到同一份全页 Backdrop，禁止回落到被盖住的 Tab。
    CompositionLocalProvider(
        LocalPageContentBackdrop provides entry.chromeBackdrop,
        LocalTopBarBackdrop provides entry.chromeBackdrop,
        LocalTopBarMenuSampleBackdrop provides entry.chromeBackdrop,
        LocalHdrGlassSampleSlotRegistry provides (entry.hdrSlotRegistry ?: LocalHdrGlassSampleSlotRegistry.current),
        LocalOverlayChromeHost provides true,
    ) {
        UnifiedMenuOverlayHost(
            contentVisible = contentVisible,
            anchorBoundsInWindow = entry.anchorBoundsInWindow,
            popupOffset = entry.popupOffset,
            containerColor = entry.containerColor,
            maxHeightDp = entry.maxHeightDp,
            contentMaxWidthDp = entry.contentMaxWidthDp,
            contentHorizontalPadding = entry.contentHorizontalPadding,
            bottomMarginDp = entry.bottomMarginDp,
            onDismissRequest = entry.onDismissRequest,
            modifier = modifier,
            columnModifier = entry.modifier,
            chromeBackdrop = entry.chromeBackdrop,
            submenuController = submenuController,
            submenuSlot = submenuSlot,
            submenuContentVisible = submenuContentVisible,
            paneSplitPx = overlayState.paneSplitPx,
            splitPaneRowOriginWindowX = overlayState.splitPaneRowOriginWindowX,
            splitPaneHostSide = entry.menuSplitPaneSide,
            content = entry.content,
        )
    }
}

/** 导航/切内容时强制收起菜单（同步各 call site 本地 expanded）。 */
@Composable
fun UnifiedMenuNavigationDismissEffect(vararg keys: Any?) {
    val overlayState = LocalUnifiedMenuOverlayState.current ?: return
    LaunchedEffect(*keys) {
        overlayState.dismissActiveMenu(immediate = true)
    }
}

/** 菜单 frosted 背板：方案 C OverlaySurface 液态玻璃；无采样源时窗口 tint。 */
@Composable
private fun UnifiedMenuOverlaySurface(
    modifier: Modifier = Modifier,
    containerColor: Color,
    chromeBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    shadowElevation: Dp = UnifiedChromeFloatingShadowElevation,
    shadowElevationScale: () -> Float = { 1f },
    content: @Composable () -> Unit,
) {
    unifiedLiquidGlassPipelineActive()
    val itemContentColor = MaterialTheme.colorScheme.onSurface
    val menuScrimAlpha = frostedChromeScrimAlpha()
    // 与 publish 一致：MenuSample（含顶栏内容）优先，再回落列表 TopBar / 页内容
    val orientation = LocalConfiguration.current.orientation
    val shell = LocalAdaptiveShellChromeState.current?.shellChromeMatchingOrientation(orientation)
    val resolvedBackdrop = chromeBackdrop
        ?: LocalTopBarMenuSampleBackdrop.current
        ?: (shell?.activeTopBarBackdrop as? com.kyant.backdrop.backdrops.LayerBackdrop)
        ?: LocalTopBarBackdrop.current
        ?: LocalPageContentBackdrop.current
        ?: resolveShellLiquidGlassBackdrop()
    if (UnifiedHostHookStore.debugDiagnostics) {
        Log.d(
            "UniMenuFix",
            "OverlaySurface " +
                "backdrop=${resolvedBackdrop != null} " +
                "menuSample=${LocalTopBarMenuSampleBackdrop.current != null} " +
                "topBarListBackdrop=${LocalTopBarBackdrop.current != null} " +
                "shell=${LocalAdaptiveShellChromeState.current != null}",
        )
    }
    UnifiedInteractiveChromePanelHost(
        modifier = modifier,
        shape = MenuShape,
        tuning = UnifiedMenuPanelChromeTuning,
        shadowElevation = shadowElevation,
        shadowElevationScale = shadowElevationScale,
        suppressActivateAfterScroll = true,
        background = {
            Box(Modifier.matchParentSize().unifiedAntiAliasedClip(MenuShape)) {
                if (resolvedBackdrop != null) {
                    UnifiedOverlayGlassBackground(
                        shape = MenuShape,
                        modifier = Modifier.matchParentSize(),
                        chromeBackdrop = resolvedBackdrop,
                        style = LiquidGlassSolutionCStyle.Menu,
                    )
                } else {
                    UnifiedWindowFrostedOverlayBackground(
                        modifier = Modifier.matchParentSize(),
                        shape = MenuShape,
                        scrimAlpha = menuScrimAlpha,
                        borderColor = Color.Transparent,
                        borderWidth = 0.dp,
                    )
                }
            }
            UnifiedOverlayChromeOverlays(MenuShape, OverlayChromeStrokeTier.Menu)
        },
        content = {
            CompositionLocalProvider(
                LocalUnifiedMenuContainerColor provides containerColor,
                LocalContentColor provides itemContentColor,
            ) {
                content()
            }
        },
    )
}

/** 菜单面板语义底色（与 frosted 背板分离；供 Local 与滚动渐隐 fallback）。 */
private val LocalUnifiedMenuContainerColor = staticCompositionLocalOf { Color.Unspecified }

