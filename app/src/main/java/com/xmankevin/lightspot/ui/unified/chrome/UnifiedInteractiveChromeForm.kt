package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.resolveShellLiquidGlassBackdrop
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.ui.unified.resolvedFrostedButtonScrimAlpha
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClipAndBorder
/**
 * 输入栏 chrome 跟手：Final pass 观察触点并驱动按压/形变，**不** [awaitEachGesture]、**不**消费。
 * 选区 / 光标仍由 TextField 独占手势；字与胶囊在同一 OuterTransform 里一起位移。
 */
fun Modifier.unifiedInteractiveChromeFormFieldPointerObserver(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    layout: UnifiedInteractiveChromeLayoutHandle,
    enabled: Boolean,
    handleInteraction: UnifiedTextFieldHandleInteraction? = null,
): Modifier {
    if (!enabled) return this
    return pointerInput(state, spec, layout, handleInteraction) {
        val touchSlop = viewConfiguration.touchSlop
        awaitPointerEventScope {
            var downPos: Offset? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (handleInteraction?.dragging == true) {
                    if (state.scaleState.isPressed && event.changes.none { it.pressed }) {
                        downPos = null
                        state.scaleState.isPressed = false
                        state.triggerReleaseRipple()
                    }
                    continue
                }
                val pressed = event.changes.firstOrNull { it.pressed }
                if (pressed != null) {
                    if (!state.scaleState.isPressed) {
                        state.resetGlowMotionTrail()
                        state.resetDeformScale()
                        state.scaleState.isPressed = true
                        downPos = pressed.position
                    }
                    updateInteractiveChromePanelFingerState(state, spec, layout, pressed.position)
                    val origin = downPos
                    if (origin != null && (pressed.position - origin).getDistance() > touchSlop) {
                        state.enableGlowMotionTrail()
                    }
                } else if (state.scaleState.isPressed && event.changes.none { it.pressed }) {
                    downPos = null
                    state.scaleState.isPressed = false
                    state.triggerReleaseRipple()
                }
            }
        }
    }
}

/**
 * 统一输入栏 chrome 壳：Final 观察驱动按压；字与胶囊同一 [unifiedInteractiveChromeOuterTransform]。
 * 绘制顺序：[background] → chrome overlays → [content]。
 */
@Composable
fun UnifiedFormFieldChromeHost(
    interactionSource: InteractionSource,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tuning: UnifiedInteractiveChromeTuning = UnifiedFormFieldChromeTuning,
    onGradientChrome: Boolean = false,
    /** 非 null 时在形变层内侧绘制阴影，使阴影随 [unifiedInteractiveChromeOuterTransform] 位移/缩放。 */
    shadowElevation: Dp? = null,
    /** 顶栏搜索/表单：[unifiedTopBarSelectableChromeShadow]（[UnifiedTopBarSelectableChromeShadowElevation]）。 */
    useTopBarSelectableChromeShadow: Boolean = false,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    val spec = UnifiedInteractiveChromeProfile.FormField.resolveSpec(tuning)
    val state = rememberUnifiedInteractiveChromeState()
    val layout = rememberUnifiedInteractiveChromeLayout()
    val handleInteraction = remember { UnifiedTextFieldHandleInteraction() }
    val selectionColors = LocalTextSelectionColors.current
    val hiddenHandleColors = remember(selectionColors) {
        TextSelectionColors(
            handleColor = Color.Transparent,
            backgroundColor = selectionColors.backgroundColor,
        )
    }
    val chromeShadow = when {
        useTopBarSelectableChromeShadow ->
            Modifier.unifiedTopBarSelectableChromeShadow(shape)
        shadowElevation != null && shadowElevation > 0.dp ->
            Modifier.unifiedChromeFloatingShadow(shape, shadowElevation)
        else -> Modifier
    }
    val overflow = LocalDialogFieldOverflowStore.current
    val visualModifier = modifier
        .trackUnifiedInteractiveChromeLayout(layout)
        .unifiedInteractiveChromeFormFieldPointerObserver(
            state = state,
            spec = spec,
            layout = layout,
            enabled = enabled,
            handleInteraction = handleInteraction,
        )
        .then(
            if (enabled) {
                Modifier.unifiedInteractiveChromeOuterTransform(
                    state = state,
                    enabled = true,
                    spec = spec,
                )
            } else {
                Modifier
            },
        )
        .then(chromeShadow)
        .graphicsLayer { clip = false }
    val overflowSink = remember { DialogFieldAnchorStore() }
    val overflowUpdated = rememberUpdatedState(overflow)
    val latestBackground = rememberUpdatedState(background)
    val latestContent = rememberUpdatedState(content)
    val latestShape = rememberUpdatedState(shape)
    val latestSpec = rememberUpdatedState(spec)
    val latestEnabled = rememberUpdatedState(enabled)
    val latestOnGradient = rememberUpdatedState(onGradientChrome)
    val latestFocused = rememberUpdatedState(focused)
    val latestSelection = rememberUpdatedState(selectionColors)
    val latestHidden = rememberUpdatedState(hiddenHandleColors)
    val latestModifier = rememberUpdatedState(visualModifier)
    val portaled = remember(state, layout, handleInteraction, overflowSink) {
        movableContentOf {
            Box(
                modifier = latestModifier.value.onSizeChanged { size ->
                    if (overflowSink.fieldHeight != size.height) {
                        overflowSink.fieldHeight = size.height
                    }
                },
            ) {
                latestBackground.value.invoke(this)
                UnifiedInteractiveChromeOverlays(
                    state = state,
                    shape = latestShape.value,
                    spec = latestSpec.value,
                    enabled = latestEnabled.value,
                    onGradientChrome = latestOnGradient.value,
                )
                UnifiedFormFieldSelectionPolicyHost(
                    focused = latestFocused.value,
                    handleInteraction = handleInteraction,
                    selectionColors = latestSelection.value,
                    hiddenHandleColors = latestHidden.value,
                    content = latestContent.value,
                )
            }
        }
    }
    if (overflow == null) {
        Box(modifier = visualModifier) {
            background()
            UnifiedInteractiveChromeOverlays(
                state = state,
                shape = shape,
                spec = spec,
                enabled = enabled,
                onGradientChrome = onGradientChrome,
            )
            UnifiedFormFieldSelectionPolicyHost(
                focused = focused,
                handleInteraction = handleInteraction,
                selectionColors = selectionColors,
                hiddenHandleColors = hiddenHandleColors,
                content = content,
            )
        }
    } else {
        DisposableEffect(overflow, overflowSink, portaled) {
            overflowSink.portaled = portaled
            overflow.register(overflowSink)
            onDispose { overflow.unregister(overflowSink) }
        }
        val reservedHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
            val px = overflowSink.fieldHeight
            if (px > 0) px.toDp() else TopBarHomeSearchRowHeight
        }
        Box(
            modifier
                .height(reservedHeight)
                .onGloballyPositioned { coords ->
                    val host = overflowUpdated.value ?: return@onGloballyPositioned
                    overflowSink.fieldCoordinates = coords
                    overflowSink.syncAnchor(host.hostCoordinates)
                },
        )
    }
}

@Composable
private fun BoxScope.UnifiedFormFieldSelectionPolicyHost(
    focused: Boolean,
    handleInteraction: UnifiedTextFieldHandleInteraction,
    selectionColors: TextSelectionColors,
    hiddenHandleColors: TextSelectionColors,
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(
        LocalUnifiedTextFieldHandleInteraction provides handleInteraction,
        LocalTextSelectionColors provides if (focused) hiddenHandleColors else selectionColors,
    ) {
        content()
    }
}

/**
 * 横屏父子级分割线（光缝）：静止是一条细线；按住滑块时从滑块处向上下两头裂开一道光，
 * 颜色与滑块按压光同一套上色（亮色 #4080FF / 暗色超白，HDR 屏与光晕层同峰值、普通叠加），松手向滑块处合拢淡掉。
 * 拖到栏宽上下限时边缘换成 [limitColor]。
 */
@Composable
fun UnifiedPaneDividerSeam(
    lit: Boolean,
    atLimit: Boolean,
    restColor: Color,
    limitColor: Color,
    modifier: Modifier = Modifier,
) {
    val open by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (lit) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (lit) {
                com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.SEAM_OPEN_MS
            } else {
                com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.SEAM_CLOSE_MS
            },
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        label = "paneDividerSeam",
    )
    val limit by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (atLimit) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.SEAM_OPEN_MS,
        ),
        label = "paneDividerSeamLimit",
    )
    val palette = rememberInteractiveChromeHdrGlowPalette(onGradientChrome = false)
    Spacer(
        modifier = modifier
            .fillMaxHeight()
            .width(2.dp)
            .drawBehind {
                val restW = 1.5.dp.toPx()
                val litW = 2.dp.toPx()
                val p = open
                if (p < 1f) {
                    drawRect(
                        color = restColor.copy(alpha = restColor.alpha * (1f - p)),
                        topLeft = Offset((size.width - restW) / 2f, 0f),
                        size = androidx.compose.ui.geometry.Size(restW, size.height),
                    )
                }
                if (p <= 0f) return@drawBehind
                val w = restW + (litW - restW) * p
                val half = size.height / 2f * p
                fun edge(a: Float): Color {
                    val glow = interactiveChromeGlowLayerMatchedColor(palette, a)
                    return if (limit <= 0f) glow else androidx.compose.ui.graphics.lerp(glow, limitColor.copy(alpha = a), limit)
                }
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to edge(0f),
                        0.3f to edge(0.55f * p),
                        0.5f to interactiveChromeGlowLayerMatchedColor(palette, p),
                        0.7f to edge(0.55f * p),
                        1f to edge(0f),
                        startY = size.height / 2f - half,
                        endY = size.height / 2f + half,
                    ),
                    topLeft = Offset((size.width - w) / 2f, size.height / 2f - half),
                    size = androidx.compose.ui.geometry.Size(w, half * 2f),
                )
            },
    )
}

/** 横屏父子级分割线拖动手柄视觉：毛玻璃胶囊 + 统一按压 chrome（拖动手势由调用方驱动 [chromeState]）。 */
@Composable
fun UnifiedPaneDividerHandleChrome(
    chromeState: UnifiedInteractiveChromeState,
    chromeLayout: UnifiedInteractiveChromeLayoutHandle,
    modifier: Modifier = Modifier,
    handleVisualWidth: Dp = 12.dp,
    handleVisualHeight: Dp = 56.dp,
    tuning: UnifiedInteractiveChromeTuning = UnifiedPaneDividerHandleChromeTuning,
) {
    val spec = UnifiedInteractiveChromeProfile.PaneDividerHandle.resolveSpec(tuning)
    val shape = RoundedCornerShape(handleVisualWidth / 2)
    // 描边与圆形/胶囊按钮同一套。按压/拖拽高亮只走统一按压光（亮色 #4080FF），不再把描边改深。
    val borderColor = unifiedInteractiveChromeBorderColor()
    val useGlass = unifiedLiquidGlassPipelineActive()
    // chromeLayout 由外层触控区 track：手柄视觉不覆盖尺寸，避免触点坐标与光晕坐标系错位。
    // OuterTransform 已在按压时抬升 zIndex，拖动手柄可盖住相邻 pane 内容。
    Box(
        modifier = modifier
            .width(handleVisualWidth)
            .height(handleVisualHeight)
            .unifiedInteractiveChromeOuterTransform(chromeState, enabled = true, spec = spec)
            .unifiedButtonShadow(shape = shape)
            .graphicsLayer { clip = false },
        contentAlignment = Alignment.Center,
    ) {
        if (useGlass) {
            Box(
                Modifier
                    .matchParentSize()
                    .unifiedAntiAliasedClipAndBorder(shape, UnifiedButtonBorderWidth, borderColor),
            ) {
                // 分割线滑块常在页内容 layerBackdrop 内：禁止硬传 pageBackdrop（自采样 → SIGSEGV）
                LiquidGlassBackgroundLayer(
                    barColor = frostedChromeBarColor(),
                    modifier = Modifier.matchParentSize(),
                    scrimAlpha = resolvedFrostedButtonScrimAlpha(),
                    useTint = true,
                    shape = shape,
                    preferPageContentBackdrop = !LocalInsidePageBackdropSource.current,
                    allowInsidePageSource = false,
                    style = LiquidGlassSolutionCStyle.PaneDividerHandle,
                    backdrop = if (!LocalInsidePageBackdropSource.current) {
                        LocalPageContentBackdrop.current
                            ?: LocalTopBarBackdrop.current
                            ?: resolveShellLiquidGlassBackdrop()
                    } else {
                        null
                    },
                )
            }
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .unifiedAntiAliasedClipAndBorder(shape, UnifiedButtonBorderWidth, borderColor)
                    .background(
                        frostedChromeBarColor().copy(alpha = unifiedButtonScrimAlpha()),
                        shape,
                    ),
            )
        }
        UnifiedInteractiveChromeOverlays(
            state = chromeState,
            shape = shape,
            spec = spec,
            enabled = true,
        )
    }
}

/**
 * 将触控区局部坐标映射到手柄内容坐标系（触控区通常宽于手柄）。
 */
internal fun mapPaneDividerTouchToHandleLocal(
    touchLocal: Offset,
    touchSize: IntSize,
    handleSize: IntSize,
): Offset {
    val originX = ((touchSize.width - handleSize.width) / 2f).coerceAtLeast(0f)
    val originY = ((touchSize.height - handleSize.height) / 2f).coerceAtLeast(0f)
    return Offset(touchLocal.x - originX, touchLocal.y - originY)
}

/**
 * 分割线拖动：用手指 **root** 坐标相对「本帧栏宽变化后」的触控区原点，再映射到手柄局部。
 *
 * 不能直接用移动中触控区的局部坐标（会把布局平移当成手指位移）；也不能钉在手柄中心
 * （光晕会跟滑块走、不跟手）。1:1 跟栏时局部 X 保持按下位置；栏停手不停时局部随手指继续走。
 */
internal fun mapPaneDividerFingerToHandleLocalAfterPaneMove(
    fingerRoot: Offset,
    newTouchZoneRootTopLeft: Offset,
    touchSize: IntSize,
    handleSize: IntSize,
): Offset {
    val touchLocal = Offset(
        x = fingerRoot.x - newTouchZoneRootTopLeft.x,
        y = fingerRoot.y - newTouchZoneRootTopLeft.y,
    )
    return mapPaneDividerTouchToHandleLocal(touchLocal, touchSize, handleSize)
}

/**
 * 更新横屏分割线手柄跟手 chrome。
 * [localPosition] 为手柄内容坐标系。光晕必须留在滑块内；限位外由滑块 overlay 跟手，禁止把光晕画到组件外。
 */
internal fun updatePaneDividerHandleChromeFinger(
    chromeState: UnifiedInteractiveChromeState,
    chromeLayout: UnifiedInteractiveChromeLayoutHandle,
    localPosition: Offset,
) {
    val spec = UnifiedInteractiveChromeProfile.PaneDividerHandle.resolveSpec(UnifiedPaneDividerHandleChromeTuning)
    val size = chromeLayout.contentSize()
    val width = size.width.toFloat().coerceAtLeast(1f)
    val height = size.height.toFloat().coerceAtLeast(1f)
    val fingerLocal = Offset(
        x = localPosition.x.coerceIn(0f, width),
        y = localPosition.y.coerceIn(0f, height),
    )
    chromeState.updateTouchNormalized(
        Offset(
            x = fingerLocal.x / width,
            y = fingerLocal.y / height,
        ),
    )
    chromeState.updateDeformFromFinger(
        fingerLocalPx = fingerLocal,
        contentSize = size,
        screenSizePx = chromeLayout.screenSizePx,
        kind = spec.deformKind,
    )
}
