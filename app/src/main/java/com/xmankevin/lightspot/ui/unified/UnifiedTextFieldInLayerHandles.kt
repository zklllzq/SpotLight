package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.unified.chrome.localPositionOfOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt

import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedTextFieldHandleInteraction
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedTextFieldHandleInteraction
internal val LocalTextFieldHandleOverlay = staticCompositionLocalOf<TextFieldHandleOverlayStore?> { null }

@Stable
internal class TextFieldHandleSlotStore {
    var topLeft by mutableStateOf(IntOffset.Zero)
    var visible by mutableStateOf(false)
    var color by mutableStateOf(Color.Unspecified)
    var fill by mutableStateOf(Color.Unspecified)
    var onDrag: (Offset) -> Unit = {}
    var onDragging: (Boolean) -> Unit = {}
    var coords: LayoutCoordinates? = null
}

@Stable
internal class TextFieldHandleOverlayStore {
    var root: LayoutCoordinates? = null
        private set
    val slots = mutableStateListOf<TextFieldHandleSlotStore>()
    private var viewport: LayoutCoordinates? = null

    fun attachRoot(coords: LayoutCoordinates) {
        root = coords
        slots.forEach(::place)
    }

    /** 宿主里有滚动视口时登记：光标滚出视口（压到标题、底栏下）就不画圆环。 */
    fun attachViewport(coords: LayoutCoordinates) {
        viewport = coords
        slots.forEach(::place)
    }

    fun sync(slot: TextFieldHandleSlotStore, coords: LayoutCoordinates) {
        slot.coords = coords
        place(slot)
    }

    private fun place(slot: TextFieldHandleSlotStore) {
        val root = root ?: return
        val coords = slot.coords ?: return
        if (!root.isAttached || !coords.isAttached) return
        val pos = root.localPositionOfOrNull(coords) ?: return
        val next = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
        if (slot.topLeft != next) slot.topLeft = next
        val caretBottom = Offset(pos.x + coords.size.width / 2f, pos.y - 1f)
        val inViewport = viewport
            ?.takeIf { it.isAttached }
            ?.let { root.localBoundingBoxOf(it, clipBounds = false).contains(caretBottom) }
            ?: true
        if (slot.visible != inViewport) slot.visible = inViewport
    }
}

/** 挂在宿主内的滚动视口上；[store] 取自 [LocalTextFieldHandleOverlay]，没有宿主时原样返回。 */
internal fun Modifier.textFieldHandleViewport(store: TextFieldHandleOverlayStore?): Modifier =
    if (store == null) this else onGloballyPositioned { store.attachViewport(it) }

/**
 * 光标圆环画在宿主最上层，不被输入栏裁切，也不被同一宿主里的标题、底栏盖住。
 * 宿主里登记了滚动视口时，光标滚出视口的圆环不画。
 * 已有更外层宿主时不再套一层，这样弹窗里的把手用弹窗那一层；卡片自带的宿主在卡片内容区里，以卡片外框为界。
 * 没有把手登记时只是一层普通容器：资讯流里每张卡都套着它，不得多出图层和位置回调。
 */
@Composable
internal fun TextFieldHandleOverlayHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val existing = LocalTextFieldHandleOverlay.current
    if (existing != null) {
        Box(modifier) { content() }
        return
    }
    val store = remember { TextFieldHandleOverlayStore() }
    val active = store.slots.isNotEmpty()
    Box(if (active) modifier.graphicsLayer { clip = false } else modifier) {
        CompositionLocalProvider(LocalTextFieldHandleOverlay provides store) {
            content()
        }
        if (active) Box(
            Modifier
                .matchParentSize()
                .zIndex(8f)
                .graphicsLayer { clip = false }
                .onGloballyPositioned { store.attachRoot(it) },
        ) {
            val density = LocalDensity.current
            val strokePx = with(density) { UnifiedTextFieldInLayerHandleStroke.toPx() }
            store.slots.forEach { slot ->
                if (!slot.visible) return@forEach
                Box(
                    Modifier
                        .offset { slot.topLeft }
                        .size(UnifiedTextFieldInLayerHandleTouchTarget)
                        .pointerInput(slot) {
                            detectDragGestures(
                                onDragStart = { slot.onDragging(true) },
                                onDragEnd = { slot.onDragging(false) },
                                onDragCancel = { slot.onDragging(false) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    slot.onDrag(change.position)
                                },
                            )
                        },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    TextFieldHandleDisk(color = slot.color, fill = slot.fill, strokePx = strokePx)
                }
            }
        }
    }
}

@Composable
private fun TextFieldHandleDisk(color: Color, fill: Color, strokePx: Float) {
    Canvas(Modifier.size(UnifiedTextFieldInLayerHandleVisualSize)) {
        val strokeRadius = (size.minDimension - strokePx) / 2f
        if (strokeRadius <= 0f) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val fillRadius = strokeRadius - strokePx / 2f
        if (fillRadius > 0f) {
            drawCircle(color = fill, radius = fillRadius, center = center, blendMode = BlendMode.Src)
        }
        drawCircle(color = color, radius = strokeRadius, center = center, style = Stroke(width = strokePx))
    }
}

/** 主题色圆环视觉直径。圆环顶在光标底下方 [UnifiedTextFieldInLayerHandleGapBelowCaret]。 */
internal val UnifiedTextFieldInLayerHandleVisualSize = 20.dp

internal val UnifiedTextFieldInLayerHandleStroke = 2.5.dp

/** 圆环顶与光标底的间隙，避免贴住字底。 */
internal val UnifiedTextFieldInLayerHandleGapBelowCaret = 3.dp

/** 与 Foundation `DefaultCursorThickness` 相同，用来对齐系统插入符中线。 */
internal val UnifiedTextFieldCursorThickness = 2.dp

/** 层内圆环触控热区，大于视觉圆环以便拖动。 */
internal val UnifiedTextFieldInLayerHandleTouchTarget = 48.dp

/**
 * 文字在容器内垂直居中时，行盒相对 overlay 的顶偏移。
 * 容器与 [TextLayoutResult] 同高则为 0。
 */
/** 圆环跟随插入符：[SolidColor] 用其颜色，其它笔刷由调用方回退。 */
internal fun unifiedTextFieldHandleColorFromCursorBrush(cursorBrush: Brush): Color? {
    val color = (cursorBrush as? SolidColor)?.value ?: return null
    return if (color == Color.Unspecified || color == Color.Transparent) null else color
}

internal fun unifiedTextFieldInLayerHandleTextOriginY(
    containerHeightPx: Float,
    textLayoutHeightPx: Float,
): Float = ((containerHeightPx - textLayoutHeightPx) / 2f).coerceAtLeast(0f)

/**
 * 系统插入符中线 X：`TextFieldCursor` 画在 [cursorRectLeft] + 线宽/2，
 * 偶像素 round、奇像素 n+0.5，圆环必须用同一条中线。
 */
internal fun unifiedTextFieldDrawnCursorCenterX(
    cursorRectLeft: Float,
    cursorThicknessPx: Float,
): Float {
    val width = floor(cursorThicknessPx).coerceAtLeast(1f)
    val raw = cursorRectLeft + width / 2f
    return if (width.toInt() % 2 == 1) {
        floor(raw) + 0.5f
    } else {
        round(raw)
    }
}

/**
 * 热区左上角：顶中对齐插入符底中。
 * 圆环画在热区顶部；[visualSizePx] 只给画布，不参与热区原点。
 */
@Suppress("UNUSED_PARAMETER")
internal fun unifiedTextFieldInLayerHandleTopLeft(
    cursorX: Float,
    cursorBottomY: Float,
    touchTargetPx: Float,
    visualSizePx: Float,
    textOriginY: Float = 0f,
    gapBelowCaretPx: Float = 0f,
): IntOffset {
    return IntOffset(
        (cursorX - touchTargetPx / 2f).roundToInt(),
        (textOriginY + cursorBottomY + gapBelowCaretPx).roundToInt(),
    )
}

/**
 * 画在 TextField 同一 graphicsLayer 内的圆环把手，颜色由调用方传入（须与光标同色）。
 * 聚焦期间一直组合，跟着胶囊形变，不随光晕显隐。
 */
@Composable
internal fun UnifiedTextFieldInLayerHandles(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    layoutResult: TextLayoutResult?,
    visible: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val handleInteraction = LocalUnifiedTextFieldHandleInteraction.current
    val handleColor = color
    // 中心实心填充：跟随应用亮/暗主题（系统亮暗随之），与外层蓝色环组成两层实心圆
    val handleCenterFillColor = if (androidx.compose.foundation.isSystemInDarkTheme()) {
        androidx.compose.material3.MaterialTheme.colorScheme.surfaceBright.copy(alpha = 1f)
    } else {
        androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    }
    val haptic = LocalHapticFeedback.current
    val valueLatest = rememberUpdatedState(value)
    val onValueChangeLatest = rememberUpdatedState(onValueChange)
    val layout = layoutResult
    if (!visible || layout == null || value.text.isEmpty()) return
    val maxOffset = layout.layoutInput.text.length
    val selection = value.selection
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    // 聚焦后等两帧再画圆环：第一帧选区还停在行首，圆环会从输入栏最左侧闪到真正的光标上。
    var revealHandle by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) {
            revealHandle = false
        } else {
            withFrameNanos { }
            withFrameNanos { }
            revealHandle = true
        }
    }
    val textOriginY = unifiedTextFieldInLayerHandleTextOriginY(
        containerHeightPx = containerHeightPx,
        textLayoutHeightPx = layout.size.height.toFloat(),
    )
    val showHandle = revealHandle && containerHeightPx > 0f
    Box(
        modifier
            .zIndex(1f)
            .onSizeChanged { containerHeightPx = it.height.toFloat() }
            .graphicsLayer { clip = false },
    ) {
        if (!showHandle) return@Box
        if (selection.collapsed) {
            UnifiedTextFieldInLayerHandle(
                cursorRect = layout.getCursorRect(selection.start.coerceIn(0, maxOffset)),
                textOriginY = textOriginY,
                color = handleColor,
                centerFillColor = handleCenterFillColor,
                handleInteraction = handleInteraction,
                onDragTo = { local ->
                    val next = layout.getOffsetForPosition(local).coerceIn(0, maxOffset)
                    val current = valueLatest.value
                    // 与系统文本选择器同源：跨过字符边界才给线性马达弱振动
                    if (next != current.selection.start) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onValueChangeLatest.value(current.copy(selection = TextRange(next)))
                },
            )
        } else {
            UnifiedTextFieldInLayerHandle(
                cursorRect = layout.getCursorRect(selection.start.coerceIn(0, maxOffset)),
                textOriginY = textOriginY,
                color = handleColor,
                centerFillColor = handleCenterFillColor,
                handleInteraction = handleInteraction,
                onDragTo = { local ->
                    val next = layout.getOffsetForPosition(local).coerceIn(0, maxOffset)
                    val current = valueLatest.value
                    if (next != current.selection.start) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onValueChangeLatest.value(
                        current.copy(selection = TextRange(next, current.selection.end)),
                    )
                },
            )
            UnifiedTextFieldInLayerHandle(
                cursorRect = layout.getCursorRect(selection.end.coerceIn(0, maxOffset)),
                textOriginY = textOriginY,
                color = handleColor,
                centerFillColor = handleCenterFillColor,
                handleInteraction = handleInteraction,
                onDragTo = { local ->
                    val next = layout.getOffsetForPosition(local).coerceIn(0, maxOffset)
                    val current = valueLatest.value
                    if (next != current.selection.end) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onValueChangeLatest.value(
                        current.copy(selection = TextRange(current.selection.start, next)),
                    )
                },
            )
        }
    }
}

@Composable
private fun UnifiedTextFieldInLayerHandle(
    cursorRect: Rect,
    textOriginY: Float,
    color: Color,
    centerFillColor: Color,
    handleInteraction: UnifiedTextFieldHandleInteraction?,
    onDragTo: (Offset) -> Unit,
) {
    val density = LocalDensity.current
    val cursorThicknessPx = with(density) { UnifiedTextFieldCursorThickness.toPx() }
    val placed = unifiedTextFieldInLayerHandleTopLeft(
        cursorX = unifiedTextFieldDrawnCursorCenterX(cursorRect.left, cursorThicknessPx),
        cursorBottomY = cursorRect.bottom,
        touchTargetPx = with(density) { UnifiedTextFieldInLayerHandleTouchTarget.toPx() },
        visualSizePx = with(density) { UnifiedTextFieldInLayerHandleVisualSize.toPx() },
        textOriginY = textOriginY,
        gapBelowCaretPx = with(density) { UnifiedTextFieldInLayerHandleGapBelowCaret.toPx() },
    )
    val placedLatest = rememberUpdatedState(placed)
    val onDragToLatest = rememberUpdatedState(onDragTo)
    val overlay = LocalTextFieldHandleOverlay.current
    val slot = remember { TextFieldHandleSlotStore() }
    val strokePx = with(density) { UnifiedTextFieldInLayerHandleStroke.toPx() }
    if (overlay != null) {
        DisposableEffect(overlay, slot) {
            overlay.slots.add(slot)
            onDispose {
                overlay.slots.remove(slot)
            }
        }
    }
    Box(
        modifier = Modifier
            .offset { placed }
            .size(UnifiedTextFieldInLayerHandleTouchTarget)
            .onGloballyPositioned { coords ->
                overlay?.sync(slot, coords)
            }
            .then(
                if (overlay != null) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        coroutineScope {
                            launch {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        handleInteraction?.dragging = event.changes.any { it.pressed }
                                    }
                                }
                            }
                            launch {
                                detectDragGestures(
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val origin = placedLatest.value
                                        onDragToLatest.value(
                                            Offset(
                                                origin.x + change.position.x,
                                                origin.y + change.position.y,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                },
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (overlay == null) {
            TextFieldHandleDisk(color = color, fill = centerFillColor, strokePx = strokePx)
        }
    }
    if (overlay != null) {
        SideEffect {
            slot.color = color
            slot.fill = centerFillColor
            slot.onDrag = { pointInHandle ->
                val origin = placedLatest.value
                onDragToLatest.value(
                    Offset(origin.x + pointInHandle.x, origin.y + pointInHandle.y),
                )
            }
            slot.onDragging = { dragging -> handleInteraction?.dragging = dragging }
        }
    }
}
