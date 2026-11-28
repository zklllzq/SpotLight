package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.snapshotFlow
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowLayerHdr
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlowOverlayCoordinator
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.ui.theme.ProvideUiWidthDensity
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeHostAlpha
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarMenuSampleBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayDialogBackdropEffect
/**
 * 统一弹窗根级绘制层 zIndex：高于按压 Chrome 带（95），低于 [UnifiedMenuOverlayZIndex] 与旋转冻结（100）。
 * 菜单须更高：弹窗内 [UnifiedMenu] 与页内菜单共用根级层，不能画在弹窗背板下。
 *
 * **为何必须 Activity 同窗**：方案 C [LayerBackdrop] 用 `positionInWindow` 对齐采样；
 * `androidx.compose.ui.window.Dialog` 独立 Window 会导致父子级/竖屏均采错。
 * 对齐 [UnifiedMenuOverlayLayer]：在 Activity VRI 绘制，传入页 Backdrop/Haze 快照。
 * 唯一例外：面板开着时 Activity 层被面板窗口盖住，同一绘制层改挂 [UnifiedDialogAbovePanelWindow]，
 * 卡片仍采 Activity 侧已捕获的页 Backdrop（与面板背板同一来源）。
 */
internal val UnifiedDialogOverlayZIndex = 96f

/** 与 Material3 AlertDialog 对齐：最小/最大卡片宽（dp）。 */
internal const val UnifiedDialogMinWidthDp = 280
internal const val UnifiedDialogMaxWidthDp = 560
/** 默认弹窗相对屏幕左右边距（dp）；禁止再用裸 fillMaxWidth() 拉满。 */
internal const val UnifiedDialogHorizontalMarginDp = 24

/**
 * 统一弹窗卡片宽度（对齐 Material3 AlertDialog / 系统 Dialog 平台默认宽）：
 * - [usePlatformDefaultWidth]=true：左右边距内、宽度不超过 [UnifiedDialogMaxWidthDp]
 * - **禁止**先 `fillMaxWidth()` 再 `widthIn`——外层拉满后 max=560 在平板/宽屏上形同虚设，背板会拉满
 * - false：仅全宽（全屏媒体等例外）
 */
fun Modifier.unifiedDialogCardWidth(usePlatformDefaultWidth: Boolean): Modifier =
    if (usePlatformDefaultWidth) {
        this
            .padding(horizontal = UnifiedDialogHorizontalMarginDp.dp)
            .widthIn(
                min = UnifiedDialogMinWidthDp.dp,
                max = UnifiedDialogMaxWidthDp.dp,
            )
            .fillMaxWidth()
    } else {
        this.fillMaxWidth()
    }

/** 遮罩淡入淡出。卡片进场弹簧不跟这根，避免压暗跟着过冲。 */
private val DialogOverlayScrimAnimMs: Int get() = UnifiedDialogContentAnimMs

@Stable
internal class UnifiedDialogOverlayState {
    var entry by mutableStateOf<UnifiedDialogOverlayEntry?>(null)
        private set

    /** 面板窗口在组合时为 true。根级层据此让位，改由 [UnifiedDialogAbovePanelWindow] 盖在面板之上绘制。 */
    var panelSheetHostActive by mutableStateOf(false)

    /**
     * 面板已打开时弹窗进出进度（0..1），与遮罩 Animatable 同帧。
     * 面板用它把自身沉到已有模糊/暗色之下；此场景弹窗不再自铺遮罩和糊。
     */
    var abovePanelBackdropProgress by mutableFloatStateOf(0f)

    /** 本次进场用的触发点（窗口坐标）。没有近期点击时为 null，卡片从中心缩放。 */
    var triggerCenterInWindow by mutableStateOf<Offset?>(null)
        private set

    /** 退场已经通知调用方并清掉 entry。用来丢掉 Host 滞后的 scrimExpanded=false 发布。 */
    private var exitSettled = false

    /** 同一个 owner 只通知一次，避免退场协程正常结束和取消各打一次。 */
    private var notifiedOwner: Any? = null

    fun publish(next: UnifiedDialogOverlayEntry) {
        val current = entry
        if (
            dialogRepublishBlocked(
                hasCurrent = current != null,
                sameOwner = current?.owner === next.owner,
                currentExpanded = current?.scrimExpanded == true,
                nextExpanded = next.scrimExpanded,
                exitSettled = exitSettled,
            )
        ) {
            return
        }
        val opening = next.scrimExpanded &&
            (current == null || current.owner !== next.owner || !current.scrimExpanded)
        if (opening) {
            exitSettled = false
            notifiedOwner = null
            triggerCenterInWindow = DialogTriggerAnchorStore.takeIfRecent()
        }
        entry = next
    }

    /** 开始退场：保留 entry 供卡片+遮罩反向动画，禁止立刻 clear。 */
    fun dismiss(owner: Any) {
        val current = entry ?: return
        if (current.owner === owner && current.scrimExpanded) {
            entry = current.copy(scrimExpanded = false)
        }
    }

    /**
     * 退场结束：先通知调用方把 show 标志打回 false，再清 entry。
     * 新弹窗已经占着 entry 时不通知、不清掉它——旧回调会把同一个 show 打回 false，下一张刚打开就被关掉。
     */
    fun finishDismiss(owner: Any, notify: () -> Unit) {
        if (notifiedOwner === owner) {
            if (entry?.owner === owner) {
                entry = null
                exitSettled = true
                triggerCenterInWindow = null
            }
            return
        }
        if (entry != null && entry?.owner !== owner) return
        notifiedOwner = owner
        notify()
        if (entry?.owner === owner) entry = null
        if (entry == null || entry?.owner !== owner) {
            exitSettled = true
            triggerCenterInWindow = null
        }
    }
}

internal data class UnifiedDialogOverlayEntry(
    val owner: Any,
    val pageBackdrop: LayerBackdrop?,
    val dismissOnBackPress: Boolean,
    val dismissOnClickOutside: Boolean,
    val usePlatformDefaultWidth: Boolean,
    /** false 时遮罩与卡片同步淡出（关闭中）；true 时淡入并保持。 */
    val scrimExpanded: Boolean,
    val onDismissRequest: () -> Unit,
    val content: @Composable BoxScope.() -> Unit,
)

internal val LocalUnifiedDialogOverlayState =
    staticCompositionLocalOf<UnifiedDialogOverlayState?> { null }

@Composable
fun UnifiedDialogOverlayProvider(content: @Composable () -> Unit) {
    val state = remember { UnifiedDialogOverlayState() }
    CompositionLocalProvider(LocalUnifiedDialogOverlayState provides state) {
        content()
    }
}

/**
 * 背后页面模糊跟遮罩同帧同步。单独一个重组作用域：遮罩每帧变化只重跑这一句同步，
 * 不把整个弹窗（含内容）拖进逐帧重组。
 */
@Composable
private fun DialogBackdropScrimSync(scrim: Animatable<Float, *>) {
    UnifiedOverlayDialogBackdropEffect(scrim.value)
}

/**
 * Activity 根级弹窗绘制层（须在 [UnifiedDialogOverlayProvider] 子树内）。
 * [com.xmankevin.lightspot.ui.components.UnifiedPanel] 的 ModalBottomSheet 是独立窗口，根级层会被 sheet 盖住；
 * 面板开着时由 [UnifiedDialogAbovePanelWindow] 在面板之上再挂一层（[drawAbovePanelHost]=true）。
 *
 * 遮罩仍是 280ms。卡片进场是 460ms 弹簧，并朝触发点偏 22%；退场沿同一偏移收回。
 * 调用方过早卸掉 [UnifiedDialog] 时，[UnifiedDialogOverlayState.dismiss] 仍保留 entry 播完退场再清掉。
 * 退场结束必须 [UnifiedDialogOverlayState.finishDismiss]：先让调用方把 show 打回 false，再清 entry。
 * 只清 entry 不通知的话，show 会停在 true，再点同一个按钮不会重组，弹窗再也打不开。
 *
 * @param drawAbovePanelHost 为 true 时画在面板窗口之上。
 * 根级调用在面板 sheet 活跃时跳过，避免弹窗落在 Activity 窗被面板盖住。
 * 面板场景不再自绘暗色遮罩、不再抬 dialog 糊：面板按同一进度沉到已有模糊和压暗下面。
 */
@Composable
fun UnifiedDialogOverlayLayer(
    modifier: Modifier = Modifier,
    drawAbovePanelHost: Boolean = false,
) {
    val overlayState = LocalUnifiedDialogOverlayState.current ?: return
    if (overlayState.panelSheetHostActive && !drawAbovePanelHost) return
    val published = overlayState.entry
    var displayedEntry by remember { mutableStateOf<UnifiedDialogOverlayEntry?>(null) }
    val scrim = remember { Animatable(0f) }
    val cardMotion = remember { Animatable(0f) }
    val pageMotion = remember { Animatable(0f) }
    val backdropHost = LocalOverlayBackdropHost.current
    var overlayCenterInWindow by remember { mutableStateOf(Offset.Unspecified) }

    LaunchedEffect(published?.owner, published?.scrimExpanded, published == null) {
        val shown = published
        val opening = shown?.scrimExpanded == true
        val exiting = shown != null && !shown.scrimExpanded
        try {
            if (shown != null) {
                displayedEntry = shown
                scrim.animateTo(
                    targetValue = if (opening) UnifiedOverlayBackdropScrimAlpha else 0f,
                    animationSpec = tween(DialogOverlayScrimAnimMs, easing = FastOutSlowInEasing),
                )
                // 退场完成才通知。动画中途 clear 会把卡片拆掉。
                if (exiting && scrim.value <= 0.001f) {
                    overlayState.finishDismiss(shown.owner, shown.onDismissRequest)
                    displayedEntry = null
                }
            } else if (displayedEntry != null) {
                val orphan = displayedEntry
                scrim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(DialogOverlayScrimAnimMs, easing = FastOutSlowInEasing),
                )
                if (orphan != null) {
                    overlayState.finishDismiss(orphan.owner, orphan.onDismissRequest)
                }
                displayedEntry = null
            }
        } finally {
            // 被新弹窗取消时不能再通知：旧回调会把同一个 show 打回 false。
            if (!isActive && exiting) {
                val live = overlayState.entry
                if (live == null || (live.owner === shown.owner && !live.scrimExpanded)) {
                    overlayState.finishDismiss(shown.owner, shown.onDismissRequest)
                    displayedEntry = null
                }
            }
        }
    }
    LaunchedEffect(published?.owner, published?.scrimExpanded, published == null) {
        val opening = published?.scrimExpanded == true
        cardMotion.animateTo(
            targetValue = if (opening) 1f else 0f,
            animationSpec = if (opening) {
                UnifiedDialogEnterMotionSpec
            } else {
                tween(DialogOverlayScrimAnimMs, easing = FastOutSlowInEasing)
            },
        )
    }
    LaunchedEffect(published?.owner, published?.scrimExpanded, published == null) {
        pageMotion.animateTo(
            targetValue = if (published?.scrimExpanded == true) 1f else 0f,
            animationSpec = UnifiedDialogBehindPageMotionSpec,
        )
    }
    LaunchedEffect(pageMotion, backdropHost) {
        val host = backdropHost ?: return@LaunchedEffect
        snapshotFlow { pageMotion.value }.collect { host.updateDialogBehindPageProgress(it) }
    }
    DisposableEffect(backdropHost) {
        onDispose { backdropHost?.updateDialogBehindPageProgress(0f) }
    }
    // 同 owner 打开期间同步最新 content / 回调（不重置遮罩动画）
    SideEffect {
        val p = published
        if (p != null && (displayedEntry == null || displayedEntry?.owner === p.owner)) {
            displayedEntry = p
        }
    }

    // 面板之上的弹窗不另开 dialog 糊，也不自绘暗色遮罩；进度只交给面板去沉层。
    if (drawAbovePanelHost) {
        LaunchedEffect(overlayState, scrim) {
            snapshotFlow { scrim.value }.collect { alpha ->
                overlayState.abovePanelBackdropProgress = dialogEnterProgress(alpha)
            }
        }
        DisposableEffect(overlayState) {
            onDispose { overlayState.abovePanelBackdropProgress = 0f }
        }
    } else if (published != null || displayedEntry != null) {
        // published 已到但 displayedEntry 尚未写入的那一帧也要开 session，先灌 Home 快照再画弹窗。
        DialogBackdropScrimSync(scrim)
    }
    val entry = displayedEntry ?: return
    if (drawAbovePanelHost) {
        DialogAbovePanelBackHandler(
            dismissOnBackPress = entry.dismissOnBackPress && entry.scrimExpanded,
            onDismiss = { overlayState.dismiss(entry.owner) },
        )
    }
    // 遮罩、卡片透明度与缩放逐帧变化，只在绘制 / 图层阶段读：进出场期间弹窗内容不逐帧重组。
    // 卡片弹簧和遮罩不是同一条进度：玻璃跟着卡片走，压暗仍跟 scrim，避免过冲把遮罩抬过终点再回来。
    val enterProgress = remember(cardMotion) { { cardMotion.value.coerceIn(0f, 1f) } }
    // 只注入全页 Page 源（与捕获链一致）。禁止把 page 塞进 TopBar/MenuSample Local——
    // 那是 Menu 的注入模式；弹窗若仿照会让内层 resolve 误走顶栏链，砸横屏父子级/竖屏全页语义。
    CompositionLocalProvider(
        LocalInsidePageBackdropSource provides false,
        LocalInsidePageHazeSource provides false,
        LocalOverlayChromeHost provides true,
        LocalTopBarBackdrop provides null,
        LocalTopBarMenuSampleBackdrop provides null,
        LocalPageContentBackdrop provides entry.pageBackdrop,
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .then(if (drawAbovePanelHost) Modifier.imePadding() else Modifier)
                .zIndex(UnifiedDialogOverlayZIndex)
                .onGloballyPositioned { coordinates ->
                    overlayCenterInWindow = coordinates.boundsInWindow().center
                }
                .graphicsLayer { clip = false },
        ) {
            // 遮罩须盖住顶栏；勿用 unifiedOverlayBelowTopBarDeadZone（会把 scrim 裁到顶栏下）。
            // 卡片宽/居中对齐 main：[align(Center)] + [unifiedDialogCardWidth]（禁止外层 fillMaxWidth 拉满）。
            val maxCardHeight = (maxHeight - 48.dp).coerceAtLeast(120.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!drawAbovePanelHost) {
                            drawRect(Color.Black.copy(alpha = scrim.value))
                        }
                    }
                    .then(
                        // 退场后 scrimExpanded 已是 false。若这时仍吃掉全部点击，
                        // 取消后再点分组右侧「更名」会被看不见的遮罩吞掉。
                        if (entry.scrimExpanded) {
                            Modifier.pointerInput(
                                entry.dismissOnClickOutside,
                                entry.onDismissRequest,
                            ) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    down.consume()
                                    var dismissed = false
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        event.changes.forEach { change ->
                                            change.consume()
                                            if (
                                                !dismissed &&
                                                change.changedToUp() &&
                                                entry.scrimExpanded &&
                                                entry.dismissOnClickOutside
                                            ) {
                                                dismissed = true
                                                // 只触发退场，由 overlay 播完后再 onDismissRequest
                                                overlayState.dismiss(entry.owner)
                                            }
                                        }
                                        if (event.changes.none { it.pressed }) break
                                    }
                                    @Suppress("UNUSED_VARIABLE")
                                    val ignored = waitForUpOrCancellation(PointerEventPass.Initial)
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
            // 退场中仍绘制卡片；scale/alpha 与遮罩同进度（进入正向、退出反向）
            ProvideUiWidthDensity {
                CompositionLocalProvider(
                    LocalUnifiedInteractiveChromeHostAlpha provides enterProgress,
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .unifiedDialogCardWidth(entry.usePlatformDefaultWidth)
                            .heightIn(max = maxCardHeight)
                            .wrapContentHeight()
                            .graphicsLayer {
                                clip = false
                                // 禁止 ModulateAlpha：Haze 背板在该合成策略下采不到页源（菜单/面板无此层故正常）。
                                val motion = cardMotion.value
                                val progress = motion.coerceIn(0f, 1f)
                                val cardScale = dialogCardScale(motion)
                                val shift = dialogEnterTranslationPx(
                                    triggerCenterInWindow = overlayState.triggerCenterInWindow,
                                    overlayCenterInWindow = overlayCenterInWindow,
                                    motion = motion,
                                )
                                alpha = progress
                                scaleX = cardScale
                                scaleY = cardScale
                                translationX = shift.x
                                translationY = shift.y
                            },
                        contentAlignment = Alignment.TopCenter,
                        content = entry.content,
                    )
                }
            }
            // 弹窗内 UnifiedMenu 必须画在本层卡片之上（根级 Menu 层在弹窗可见时跳过）
            UnifiedMenuOverlayLayer(
                modifier = Modifier.fillMaxSize(),
                drawAboveDialogHost = true,
            )
        }
    }
}

/**
 * 面板 sheet 是独立窗口，会盖住 Activity 里的 [UnifiedDialogOverlayLayer]。
 * 面板开着时，把同一张卡片挂到面板窗口之上。
 * 这个窗口不压暗、不自绘遮罩：模糊和暗色仍是面板已经铺在页面上的那一层，
 * 面板内容按 [UnifiedDialogOverlayState.abovePanelBackdropProgress] 沉到那一层下面，退出再浮回来。
 *
 * 不用 androidx [androidx.compose.ui.window.Dialog]：它的窗口入场会再叠一段从下往上的位移动画。
 * 光晕 Surface 必须跟卡片在同一个窗口，Activity / 面板上的光晕层会被这扇窗口挡住。
 */
@Composable
fun UnifiedDialogAbovePanelWindow(layerHdr: HdrGlowLayerHdr) {
    val state = LocalUnifiedDialogOverlayState.current ?: return
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.panelSheetHostActive && state.entry != null }
            .collect { show = it }
    }
    if (!show) return
    val parentView = LocalView.current
    val composition = rememberCompositionContext()
    DisposableEffect(parentView, composition, layerHdr) {
        val dialog = ComponentDialog(parentView.context, android.R.style.Theme_Translucent_NoTitleBar)
        val window = checkNotNull(dialog.window) { "面板上弹窗没有 window" }
        val anchor = parentView.context.findHostActivityWindow() ?: window
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.applyUnifiedDialogAbovePanelEdgeToEdge(anchor)
        window.applyUnifiedDialogAbovePanelTextInput()
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        window.setGravity(Gravity.CENTER)
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        val attrs = window.attributes
        attrs.dimAmount = 0f
        attrs.windowAnimations = 0
        attrs.gravity = Gravity.CENTER
        attrs.width = WindowManager.LayoutParams.MATCH_PARENT
        attrs.height = WindowManager.LayoutParams.MATCH_PARENT
        window.attributes = attrs
        val composeView = ComposeView(parentView.context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setParentCompositionContext(composition)
            isFocusable = true
            isFocusableInTouchMode = true
            setContent {
                val glowCoordinator = remember { HdrGlowOverlayCoordinator() }
                CompositionLocalProvider(
                    LocalOnBackPressedDispatcherOwner provides dialog,
                    LocalHdrGlowOverlayCoordinator provides glowCoordinator,
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { clip = false }) {
                        HdrGlowOverlayRoot(
                            layerHdr = layerHdr,
                            modifier = Modifier.fillMaxSize(),
                        )
                        UnifiedDialogOverlayLayer(
                            modifier = Modifier.fillMaxSize(),
                            drawAbovePanelHost = true,
                        )
                    }
                }
            }
        }
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        dialog.show()
        // show() 会按主题再套一次入场动画，并可能把系统栏铺回不透明、把窗口标回不可聚焦。
        // 不可聚焦时这扇窗口不能成为输入法目标，面板上的输入栏就拉不起键盘。
        window.applyUnifiedDialogAbovePanelEdgeToEdge(anchor)
        window.applyUnifiedDialogAbovePanelTextInput()
        window.setWindowAnimations(0)
        val shown = window.attributes
        shown.dimAmount = 0f
        shown.windowAnimations = 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            shown.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        window.attributes = shown
        window.applyUnifiedDialogAbovePanelTextInput()
        window.decorView.setPadding(0, 0, 0, 0)
        registerDialogImeWindow(window)
        onDispose {
            unregisterDialogImeWindow(window)
            composeView.disposeComposition()
            dialog.dismiss()
        }
    }
}

/**
 * 面板上的弹窗窗口自己拿焦点后，返回键进这扇窗口，不再进 Activity。
 * 键盘还在时只收键盘；否则按弹窗自己的返回关闭。
 */
@Composable
private fun DialogAbovePanelBackHandler(
    dismissOnBackPress: Boolean,
    onDismiss: () -> Unit,
) {
    val imeBack = rememberImeBackConsumption()
    val focusManager = LocalFocusManager.current
    val imeView = LocalView.current
    val dismiss = rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    UnifiedBackHandler(enabled = imeBack.consume || dismissOnBackPress) {
        if (imeBack.consume) {
            imeBack.onConsumed()
            scope.launch {
                hideDialogImeThenClearFocus(imeView, focusManager)
            }
        } else {
            dismiss.value()
        }
    }
}

/** 遮罩进度 → 弹窗进场进度（0..1），卡片透明度与缩放同用这一条。 */
private fun dialogEnterProgress(scrimAlpha: Float): Float {
    val maxScrim = UnifiedOverlayBackdropScrimAlpha
    return if (maxScrim > 0.001f) (scrimAlpha / maxScrim).coerceIn(0f, 1f) else 0f
}