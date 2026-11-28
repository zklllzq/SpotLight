package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.ui.theme.ProvideUiWidthDensity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.chrome.DialogFieldOverflowHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.chrome.unifiedOverlayDialogScrollFadeBackgroundColor
import com.xmankevin.lightspot.ui.unified.fade.FixedHeightVerticalScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayDialogBackdropEffect
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlaySurface
import com.xmankevin.lightspot.ui.unified.glass.resolveDialogPageBackdropCaptureAtCallSite
/** 弹窗距屏幕上下各留出的边距，用于限高与垂直居中。 */
private const val DialogVerticalScreenMarginDp = 48
internal const val DialogOverlayAnimMs = 280

/**
 * 遮罩淡入淡出、卡片退场时长。进场弹簧见 [UnifiedDialogEnterMotionMs]（460ms），不跟这 280ms。
 * 缩放地板 0.85 保持不变。
 */
internal const val UnifiedDialogContentAnimMs = DialogOverlayAnimMs
internal const val UnifiedDialogContentScaleFloor = 0.85f

/**
 * 先把键盘收起动画交给当前还聚焦的窗口，再清焦点。
 * 先清焦点会拆掉输入连接，面板上的弹窗键盘会直接闪没。
 */
internal suspend fun hideDialogImeThenClearFocus(
    view: android.view.View,
    focusManager: FocusManager,
) {
    view.hideImeAnimatedOnOwnWindow()
    // 清焦点会 restartInput。紧挨着收键盘调用会把刚开始的滑走掐掉。
    // 取消按钮不走这里，卡片马上退场；这里只给点空白和返回，等键盘离开再清焦点。
    val decor = view.rootView ?: view
    var framesLeft = 20
    while (framesLeft > 0) {
        framesLeft -= 1
        withFrameNanos { }
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
        if (insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())) {
            break
        }
    }
    focusManager.clearFocus()
}

/**
 * 点空白处收键盘；Final pass 且抬手未被消费才清焦点。
 * 禁止抢占式 tap 手势：会与输入栏选区/光标抢同一条抬手。
 */
internal fun Modifier.unifiedDialogClearFocusOnUnconsumedTap(
    view: android.view.View,
    focusManager: FocusManager,
): Modifier = pointerInput(view, focusManager) {
    coroutineScope {
        val scope = this
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val up = event.changes.firstOrNull { it.changedToUp() } ?: continue
                if (!up.isConsumed) {
                    scope.launch {
                        hideDialogImeThenClearFocus(view, focusManager)
                    }
                }
            }
        }
    }
}

/**
 * 弹窗卡片内容区内边距（与 [UnifiedDialog] MeasuredScrollBody 的 padding 一致）。
 * 弹窗内 [UnifiedHorizontalPager] / [FollowTagSelectChipGrid] 的
 * parentHorizontalPadding 与 contentHorizontalPadding 须同此值，
 * 静止与 FormField 对齐，横滑才能穿出内容区到达弹窗卡片左右边缘。
 */
val UnifiedDialogContentPadding = 24.dp

@Composable
private fun UnifiedDialogWindowHost(
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val overlayBackdropHost = LocalOverlayBackdropHost.current
    UnifiedOverlayDialogBackdropEffect()
    DisposableEffect(overlayBackdropHost) {
        val window = view.resolveDialogWindow()
        val dimAnimator = applyDialogWindowEffects(window) { dim ->
            overlayBackdropHost?.updateDialogBackdropFromScrimAlpha(dim)
        }
        onDispose {
            clearDialogWindowEffects(window, dimAnimator) { dim ->
                overlayBackdropHost?.updateDialogBackdropFromScrimAlpha(dim)
            }
        }
    }
    SideEffect {
        applyDialogWindowTransparentBackground(view)
    }
    CompositionLocalProvider(
        LocalOverlayChromeHost provides true,
    ) {
        ProvideUiWidthDensity {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}

/** 弹窗 footer 主/次按钮间距（右对齐，取消在左、主操作在右）。 */
val UnifiedDialogFooterButtonSpacing = 8.dp

/** 按主按钮文案解析默认 icon；显式传入 [confirmIcon] 时优先使用显式值。 */
fun unifiedDialogConfirmIconForText(confirmText: String): ImageVector = when (confirmText) {
    "保存" -> Icons.Default.Save
    "删除" -> Icons.Default.Delete
    "创建", "新建主题", "添加" -> Icons.Default.Add
    "关闭" -> Icons.Default.Close
    else -> Icons.Default.Check
}

@Composable
fun UnifiedDialogFooterDismissButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "取消",
    cliId: String? = "dialog.dismiss",
) {
    UnifiedCapsuleButton(
        onClick = onClick,
        icon = Icons.Default.Close,
        text = text,
        modifier = modifier,
        cliId = cliId,
    )
}

@Composable
fun UnifiedDialogFooterConfirmButton(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingText: String? = null,
    iconTint: Color? = null,
    textColor: Color? = null,
    cliId: String? = "dialog.confirm",
) {
    UnifiedCapsuleButton(
        onClick = onClick,
        icon = icon ?: unifiedDialogConfirmIconForText(text),
        text = text,
        modifier = modifier,
        enabled = enabled,
        loading = loading,
        loadingText = loadingText,
        iconTint = iconTint,
        textColor = textColor,
        cliId = cliId,
    )
}

@Suppress("ModifierParameter")
@Composable
private fun UnifiedDialogMeasuredScrollBody(
    title: String?,
    scrollState: ScrollState,
    backgroundColor: Color,
    scrollModifier: Modifier,
    maxBodyHeight: Dp,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit,
    scrollContent: @Composable () -> Unit,
) {
    ProvideTagMorphGate {
    val scrollHeight = rememberDialogContentHeightPolicy()
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val density = this.density
        val maxBodyHeightPx = minOf(
            with(density) { maxBodyHeight.roundToPx() },
            constraints.maxHeight.takeUnless { it == Constraints.Infinity } ?: Int.MAX_VALUE,
        ).coerceAtLeast(0)
        val widthConstraints = constraints.copy(minHeight = 0, maxHeight = maxBodyHeightPx)

        val titlePlaceable = subcompose("title") {
            if (title != null) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = displayCopyForUi(title, DisplayTextKind.Title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                Spacer(Modifier.height(0.dp))
            }
        }.first().measure(widthConstraints)

        val footerPlaceable = subcompose("footer") {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(24.dp))
                footer()
            }
        }.first().measure(widthConstraints)

        val scrollMaxHeightPx = (maxBodyHeightPx - titlePlaceable.height - footerPlaceable.height)
            .coerceAtLeast(0)

        val intrinsicContentPlaceable = subcompose("scroll_intrinsic") {
            Column(Modifier.fillMaxWidth()) {
                scrollContent()
            }
        }.first().measure(
            widthConstraints.copy(maxHeight = Constraints.Infinity),
        )

        val desiredScrollPx = if (intrinsicContentPlaceable.height > scrollMaxHeightPx) {
            scrollMaxHeightPx
        } else {
            intrinsicContentPlaceable.height
        }.coerceAtLeast(0)
        val scrollViewportHeightPx = scrollHeight.viewport(desiredScrollPx, scrollMaxHeightPx)
        val contentOverflows = intrinsicContentPlaceable.height > scrollMaxHeightPx

        val scrollViewportHeightDp = with(density) { scrollViewportHeightPx.toDp() }

        val scrollPlaceable = subcompose("scroll") {
            val handleOverlay = LocalTextFieldHandleOverlay.current
            FixedHeightVerticalScrollWithFadeEdge(
                scrollState = scrollState,
                backgroundColor = backgroundColor,
                modifier = scrollModifier
                    .fillMaxWidth()
                    .height(scrollViewportHeightDp)
                    .textFieldHandleViewport(handleOverlay),
                contentOverflows = contentOverflows,
                clipHorizontally = false,
            ) {
                // 输入栏溢层只在滚动内容内。放在标题外会跟着上滑盖住标题和渐隐，并滑出弹窗。
                DialogFieldOverflowHost {
                    Column(Modifier.fillMaxWidth()) {
                        scrollContent()
                    }
                }
            }
        }.first().measure(
            Constraints.fixed(
                width = widthConstraints.maxWidth.coerceAtLeast(0),
                height = scrollViewportHeightPx,
            ),
        )

        val layoutHeight = titlePlaceable.height + scrollPlaceable.height + footerPlaceable.height
        // 内容区起点 = 标题下方（y=titleHeight），不是弹窗卡片顶边。
        layout(constraints.maxWidth.coerceAtLeast(0), layoutHeight) {
            var y = 0
            val scrollTop = titlePlaceable.height
            // 标题和底栏盖住滚动溢出，输入栏上滑后留在这两层下面。
            titlePlaceable.placeRelative(0, y, 1f)
            y += scrollTop
            scrollPlaceable.placeRelative(0, y)
            y += scrollPlaceable.height
            footerPlaceable.placeRelative(0, y, 1f)
        }
    }
    }
}

/**
 * 统一对话框组件：封装 AlertDialog，统一样式和动画。
 * 支持确认对话框、输入对话框等常见场景。
 * 单字段输入弹窗 content 须对照 [com.xmankevin.lightspot.ui.screens.RssSettingsScreen] 的 EditRssDialog：
 * `Column(Modifier.fillMaxWidth())` + `UnifiedFormField(Modifier.fillMaxWidth(), elevated = false)`。
 * Footer 须走组件内按钮行（间距 [UnifiedDialogFooterButtonSpacing]）；自定义 footer 用 [UnifiedDialogFooterDismissButton] / [UnifiedDialogFooterConfirmButton]。
 *
 * @param content 自定义内容（如输入框），与 text 可同时使用
 * @param confirmContent 自定义确认按钮；为 null 时使用默认 [UnifiedCapsuleButton]
 * @param dismissContent 自定义取消按钮；为 null 时使用默认 [UnifiedCapsuleButton]
 */
@Composable
private fun UnifiedDialogHost(
    pageBackdrop: LayerBackdrop?,
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    usePlatformDefaultWidth: Boolean = true,
    /** 与卡片 visible 同步：false 时遮罩淡出，避免卸层瞬间消失。 */
    scrimExpanded: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val overlayState = LocalUnifiedDialogOverlayState.current
    if (overlayState != null) {
        val owner = remember { Any() }
        val updatedDismiss by rememberUpdatedState(onDismissRequest)
        val updatedContent by rememberUpdatedState(content)
        DisposableEffect(owner) {
            // 调用方过早卸层时只发起退场，由 Overlay 播完再 clear + onDismissRequest
            onDispose { overlayState.dismiss(owner) }
        }
        SideEffect {
            overlayState.publish(
                UnifiedDialogOverlayEntry(
                    owner = owner,
                    pageBackdrop = pageBackdrop,
                    dismissOnBackPress = dismissOnBackPress,
                    dismissOnClickOutside = dismissOnClickOutside,
                    usePlatformDefaultWidth = usePlatformDefaultWidth,
                    scrimExpanded = scrimExpanded,
                    onDismissRequest = { updatedDismiss() },
                    content = { updatedContent() },
                ),
            )
        }
        val imeBack = rememberImeBackConsumption()
        val focusManager = LocalFocusManager.current
        val imeView = LocalView.current
        val imeScope = rememberCoroutineScope()
        UnifiedBackHandler(enabled = dismissOnBackPress && scrimExpanded) {
            if (imeBack.consume) {
                // 键盘可见/刚收起宽限期：只收键盘清焦点不 dismiss（防 OEM 键盘「收起」onBackInvoked 误收弹窗）
                imeBack.onConsumed()
                imeScope.launch {
                    hideDialogImeThenClearFocus(imeView, focusManager)
                }
            } else {
                // 勿直接 onDismissRequest（会立刻卸层打断退场）；走 overlay dismiss
                overlayState.dismiss(owner)
            }
        }
    } else {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = unifiedDialogWindowProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = dismissOnClickOutside,
                usePlatformDefaultWidth = usePlatformDefaultWidth,
            ),
        ) {
            UnifiedDialogWindowHost {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.unifiedDialogCardWidth(usePlatformDefaultWidth),
                        contentAlignment = Alignment.Center,
                        content = content,
                    )
                }
            }
        }
    }
}

/**
 * 统一确认/表单弹窗。Activity overlay 路径遮罩铺满并盖住顶栏，**不**挂 [unifiedOverlayBelowTopBarDeadZone]
 * （那是 [com.xmankevin.lightspot.ui.components.UnifiedPanel] 的钳制；用在弹窗会把 scrim 裁到顶栏下）。
 */
@Composable
fun UnifiedDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    text: String? = null,
    confirmText: String = "确认",
    dismissText: String = "取消",
    onConfirm: (() -> Unit)? = null,
    confirmIcon: ImageVector? = null,
    confirmIconTint: Color? = null,
    confirmTextColor: Color? = null,
    dismissIcon: ImageVector? = null,
    showDismissButton: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    confirmCliId: String? = "dialog.confirm",
    dismissCliId: String? = "dialog.dismiss",
    confirmContent: @Composable (() -> Unit)? = null,
    dismissContent: @Composable (() -> Unit)? = null,
    contentFillViewport: Boolean = false,
    content: @Composable (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val dialogView = LocalView.current
    // 用 MutableTransitionState 初始 false + targetState=true：首次组合触发 enter 动画。
    // 旧实现 visible 初始 true，AnimatedVisibility 首次组合直接显示，enter 动画丢失。
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val contentScrollState = rememberScrollState()
    val pageBackdrop = resolveDialogPageBackdropCaptureAtCallSite()
    val overlayState = LocalUnifiedDialogOverlayState.current
    val useOverlayExit = overlayState != null
    val uiPerformanceGate = LocalUiPerformanceGate.current
    android.util.Log.d(
        "UniDialogFix",
        "Dialog backplate capture: pageBackdrop=${pageBackdrop != null} overlay=$useOverlayExit",
    )
    LaunchedEffect(visibleState.targetState, visibleState.isIdle, useOverlayExit) {
        if (visibleState.targetState) {
            uiPerformanceGate.setProtected(true)
            return@LaunchedEffect
        }
        // Activity overlay：退场由 Overlay 遮罩/卡片同进度驱动，完成后回调 onDismissRequest；此处勿抢先卸层
        if (useOverlayExit) return@LaunchedEffect
        // 窗口 Dialog 回落：等 AnimatedVisibility idle 再卸层
        if (visibleState.isIdle) {
            onDismissRequest()
            delay(com.xmankevin.lightspot.core.motion.UiProtectionWindowPolicy.TAIL_MS)
            uiPerformanceGate.setProtected(false)
        }
    }

    if (!visibleState.targetState && visibleState.isIdle && !useOverlayExit) return

    UnifiedDialogHost(
        pageBackdrop = pageBackdrop,
        onDismissRequest = {
            onDismissRequest()
            uiPerformanceGate.setProtected(false)
        },
        dismissOnBackPress = properties.dismissOnBackPress,
        dismissOnClickOutside = properties.dismissOnClickOutside,
        usePlatformDefaultWidth = properties.usePlatformDefaultWidth,
        scrimExpanded = visibleState.targetState,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .unifiedDialogClearFocusOnUnconsumedTap(dialogView, focusManager),
            contentAlignment = Alignment.Center,
        ) {
            val verticalMargin = DialogVerticalScreenMarginDp.dp * 2
            val dialogMaxHeight = (maxHeight - verticalMargin).coerceAtLeast(120.dp)
            val dialogBodyMaxHeight = (dialogMaxHeight - 48.dp).coerceAtLeast(0.dp)
            val dialogPanelColor = unifiedOverlayDialogScrollFadeBackgroundColor()
            val closeDialog: () -> Unit = {
                com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate.accelerateDismissGlow()
                // 先在弹窗自己的窗口上开始收键盘，再让卡片退场。
                // 不要先卸层、不要清焦点：输入连接一断，键盘就闪没。
                // 也不要等键盘收完再开始退场，否则取消会晚半拍。
                dialogView.hideImeAnimatedOnOwnWindow()
                visibleState.targetState = false
                overlayState?.let { state ->
                    val entry = state.entry
                    if (entry != null && entry.scrimExpanded) state.dismiss(entry.owner)
                }
            }
            // Overlay 路径：进出由 OverlayLayer 按 scrim 进度驱动（对称反向）；此处勿再套 AnimatedVisibility
            // 窗口 Dialog 回落：仍用 AnimatedVisibility
            val dialogCard: @Composable () -> Unit = {
                UnifiedOverlaySurface(
                    // v14810 优化8：背板四角跟随系统屏幕圆角（公共组件），API≤30/读数失败回落 24dp
                    shape = systemDisplayCornerShape(rememberSystemDisplayCornerRadii()),
                    chromeBackdrop = pageBackdrop,
                    modifier = modifier
                        .then(
                            if (contentFillViewport) Modifier.height(dialogMaxHeight)
                            else Modifier.wrapContentHeight(),
                        )
                        .heightIn(max = dialogMaxHeight)
                        .unifiedDialogClearFocusOnUnconsumedTap(dialogView, focusManager),
                ) {
                    TextFieldHandleOverlayHost {
                    CompositionLocalProvider(LocalSuppressFormFieldElevation provides true) {
                        // ClipEscapeHost 只给标签：可见形变逃出滚动裁切。输入栏不走这条。
                        UnifiedInteractiveChromeClipEscapeHost {
                            val footerRow: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        UnifiedDialogFooterButtonSpacing,
                                        Alignment.End,
                                    ),
                                ) {
                                    when {
                                        dismissContent != null -> dismissContent()
                                        showDismissButton -> UnifiedDialogFooterDismissButton(
                                            onClick = closeDialog,
                                            text = dismissText,
                                            cliId = dismissCliId,
                                        )
                                    }
                                    when {
                                        confirmContent != null -> confirmContent()
                                        onConfirm != null -> UnifiedDialogFooterConfirmButton(
                                            onClick = {
                                                onConfirm()
                                                closeDialog()
                                            },
                                            text = confirmText,
                                            icon = confirmIcon,
                                            iconTint = confirmIconTint,
                                            textColor = confirmTextColor,
                                            cliId = confirmCliId,
                                        )
                                    }
                                }
                            }
                            if (contentFillViewport) {
                                UnifiedDialogFillViewportBody(
                                    title = title,
                                    text = text,
                                    maxBodyHeight = dialogBodyMaxHeight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(UnifiedDialogContentPadding),
                                    footer = footerRow,
                                ) {
                                    content?.invoke()
                                }
                            } else {
                            UnifiedDialogMeasuredScrollBody(
                            title = title,
                            scrollState = contentScrollState,
                            backgroundColor = dialogPanelColor,
                            maxBodyHeight = dialogBodyMaxHeight,
                            // 禁止 clickable：获焦 bringIntoView 会把内容起点顶到弹窗上缘
                            scrollModifier = Modifier.unifiedDialogClearFocusOnUnconsumedTap(
                                dialogView,
                                focusManager,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(UnifiedDialogContentPadding),
                            footer = footerRow,
                        ) {
                            text?.let {
                                Text(
                                    text = displayCopyForUi(it, DisplayTextKind.Body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            content?.invoke()
                        }
                            }
                        }
                    }
                    }
                }
            }
            if (useOverlayExit) {
                dialogCard()
            } else {
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = scaleIn(
                        initialScale = UnifiedDialogContentScaleFloor,
                        animationSpec = UnifiedDialogEnterMotionSpec,
                    ) + fadeIn(animationSpec = tween(UnifiedDialogContentAnimMs, easing = FastOutSlowInEasing)),
                    exit = scaleOut(
                        targetScale = UnifiedDialogContentScaleFloor,
                        animationSpec = tween(UnifiedDialogContentAnimMs, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(UnifiedDialogContentAnimMs, easing = FastOutSlowInEasing))
                ) {
                    dialogCard()
                }
            }
        }
    }
}

@Composable
fun UnifiedConfirmDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: String,
    confirmText: String = "确认",
    dismissText: String = "取消",
    onConfirm: () -> Unit
) {
    UnifiedDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmText = confirmText,
        dismissText = dismissText,
        onConfirm = onConfirm
    )
}

/**
 * 删除确认对话框：用于删除操作的二次确认。
 */
@Composable
fun UnifiedDeleteConfirmDialog(
    onDismissRequest: () -> Unit,
    title: String = "确认删除",
    text: String,
    onConfirm: () -> Unit
) {
    val destructiveColor = unifiedDestructiveActionColor()
    UnifiedDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmText = "删除",
        dismissText = "取消",
        onConfirm = onConfirm,
        confirmIcon = Icons.Default.Delete,
        confirmIconTint = destructiveColor,
        confirmTextColor = destructiveColor,
    )
}

/**
 * 导入/导出进行中弹窗：展示百分比进度条与文案，不可通过取消按钮或点击内外区域关闭。
 * 由调用方在操作完成后通过状态关闭。
 * @param progressPercent 0～100，导出可根据文件数量/大小计算，导入按步骤估算
 * @param stageLabel 阶段文案（解压 / 解析 / 落盘 / 导出图片等），导入与导出均可使用
 */
@Composable
fun UnifiedImportExportProgressDialog(
    isExport: Boolean,
    progressPercent: Int,
    modifier: Modifier = Modifier,
    stageLabel: String? = null,
) {
    val percent = progressPercent.coerceIn(0, 100)
    UnifiedDialog(
        onDismissRequest = { },
        modifier = modifier,
        title = if (isExport) "正在导出" else "正在导入",
        text = stageLabel,
        showDismissButton = false,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        UnifiedDialogProgressTrack(percent = percent)
    }
}

private val UnifiedDialogProgressTrackHorizontalPadding = 8.dp
private val UnifiedDialogProgressLabelSpacing = 8.dp

/** 进度数字在条下方、单行不换行，水平位置跟着进度端点走（贴边时夹在轨道内）。 */
@Composable
private fun UnifiedDialogProgressTrack(
    percent: Int,
    modifier: Modifier = Modifier,
) {
    val clamped = percent.coerceIn(0, 100)
    val fraction = clamped / 100f
    var labelWidthPx by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UnifiedDialogProgressTrackHorizontalPadding),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(UnifiedDialogProgressLabelSpacing))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UnifiedDialogProgressTrackHorizontalPadding),
        ) {
            val trackWidthPx = constraints.maxWidth
            DisplayText(
                text = "$clamped%",
                modifier = Modifier
                    .wrapContentWidth(unbounded = true)
                    .onSizeChanged { labelWidthPx = it.width }
                    .offset {
                        val half = labelWidthPx / 2
                        val raw = (trackWidthPx * fraction).roundToInt() - half
                        val maxX = (trackWidthPx - labelWidthPx).coerceAtLeast(0)
                        IntOffset(raw.coerceIn(0, maxX), 0)
                    },
                kind = DisplayTextKind.Body,
                precomputed = true,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
