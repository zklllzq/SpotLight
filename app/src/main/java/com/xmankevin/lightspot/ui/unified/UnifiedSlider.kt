package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import android.util.Log
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.glass.CatalogLiquidCapsuleShape
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidTrackIdleColor
import com.xmankevin.lightspot.ui.unified.glass.rememberCatalogScaledBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidSliderThumb
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/**
 * 方案 C 液态滑条：用手指相对未平移轨道的绝对 X 换算 value。
 * 禁止在已 translationX 的滑块上累加 [androidx.compose.ui.input.pointer.positionChange]，
 * 否则滑块自身平移会把局部位移抵消，表现为不跟手或挪不动。
 */
internal fun liquidSliderValueFromFingerX(
    fingerX: Float,
    trackWidthPx: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    isLtr: Boolean,
): Float {
    if (trackWidthPx <= 0f) return valueRange.start
    val fraction = (fingerX / trackWidthPx).coerceIn(0f, 1f)
    val t = if (isLtr) fraction else 1f - fraction
    val span = valueRange.endInclusive - valueRange.start
    return valueRange.start + span * t
}

internal val LiquidSliderExternalFollowSpec = tween<Float>(
    durationMillis = ListItemPlacementDurationMs,
    easing = FastOutSlowInEasing,
)

/**
 * 方案 C 滑条 thumb 跟的是 [DampedDragAnimation]，不是直接跟 [value]。
 * 外部进度（播放、seek、字幕）变化时必须把新值同步进动画；拖动中不得回写，避免抢手。
 */
internal fun liquidSliderShouldFollowExternalValue(
    dragging: Boolean,
    displayed: Float,
    incoming: Float,
): Boolean = !dragging && displayed != incoming

/**
 * 记忆续播 / 上下曲 / 暂停后归位：大跳走 [LiquidSliderExternalFollowSpec]；
 * 播放 400ms tick 等小步直接贴上，避免把大跳动画取消成瞬移。
 */
internal const val LiquidSliderExternalJumpFraction = 0.02f

internal fun liquidSliderShouldAnimateExternalJump(
    displayed: Float,
    incoming: Float,
    jumpFraction: Float = LiquidSliderExternalJumpFraction,
): Boolean = abs(incoming - displayed) >= jumpFraction

/**
 * 统一滑块：主题色 thumb/active track，inactive track 半透明 onSurface。
 *
 * - 连续拖动（默认 [steps] = 0）：全程跟手，无阶梯卡顿。
 * - 离散档位（[steps] > 0）：底层仍连续跟手；接近各档位时磁吸；松手吸附到最近档。
 *
 * 播放进度、设置页整数值等场景均应使用本组件而非原生 [Slider]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    cliId: String? = null,
    inactiveTrackColor: Color? = null,
) {
    val discreteStepCount = steps.coerceAtLeast(0)
    val sliderModifier = modifier.unifiedHitIf(cliId)
    val interactionSource = remember { MutableInteractionSource() }
    var measuredThumbWidthPx by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    var lastHapticStepIndex by remember(valueRange, discreteStepCount) {
        mutableIntStateOf(sliderValueStepIndex(value, valueRange, discreteStepCount) ?: -1)
    }
    fun performStepSnapHapticIfNeeded(snappedValue: Float) {
        if (!enabled || discreteStepCount <= 0) return
        if (!isSliderValueOnStep(snappedValue, valueRange, discreteStepCount)) return
        val index = sliderValueStepIndex(snappedValue, valueRange, discreteStepCount) ?: return
        if (index == lastHapticStepIndex) return
        lastHapticStepIndex = index
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val sliderColors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = inactiveTrackColor ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
        // 与 Material3 默认 steps 滑块一致：活动区/非活动区 tick 与轨道形成对比。
        activeTickColor = MaterialTheme.colorScheme.secondaryContainer,
        inactiveTickColor = MaterialTheme.colorScheme.primary,
    )
    val mode = LiquidGlassDispatch.resolveMode()
    if (mode == LiquidGlassRenderMode.SolutionC) {
        LiquidSlider(
            value = value,
            onValueChange = { next ->
                onValueChange(next)
                performStepSnapHapticIfNeeded(next)
            },
            onValueChangeFinished = {
                if (discreteStepCount > 0) {
                    val snapped = snapSliderValueToNearestStep(value, valueRange, discreteStepCount)
                    if (snapped != value) {
                        onValueChange(snapped)
                    }
                    performStepSnapHapticIfNeeded(snapped)
                    lastHapticStepIndex = sliderValueStepIndex(snapped, valueRange, discreteStepCount) ?: -1
                }
                onValueChangeFinished?.invoke()
            },
            modifier = sliderModifier,
            enabled = enabled,
            valueRange = valueRange,
            steps = discreteStepCount,
            primary = MaterialTheme.colorScheme.primary,
            trackIdleOverride = inactiveTrackColor,
        )
        return
    }
    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = { raw ->
            val next = if (discreteStepCount > 0) {
                applyMagneticSnapToSliderSteps(raw, valueRange, discreteStepCount)
            } else {
                raw.coerceIn(valueRange.start, valueRange.endInclusive)
            }
            onValueChange(next)
            performStepSnapHapticIfNeeded(next)
        },
        onValueChangeFinished = {
            if (discreteStepCount > 0) {
                val snapped = snapSliderValueToNearestStep(value, valueRange, discreteStepCount)
                if (snapped != value) {
                    onValueChange(snapped)
                }
                performStepSnapHapticIfNeeded(snapped)
                lastHapticStepIndex = sliderValueStepIndex(snapped, valueRange, discreteStepCount) ?: -1
            }
            onValueChangeFinished?.invoke()
        },
        modifier = sliderModifier,
        enabled = enabled,
        valueRange = valueRange,
        // 禁止交给 Material3 做阶梯量化，避免拖动「一卡一卡」不跟手；刻度绘制在 [UnifiedSliderTrack]。
        steps = 0,
        colors = sliderColors,
        interactionSource = interactionSource,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = sliderColors,
                enabled = enabled,
                modifier = Modifier.onSizeChanged { measuredThumbWidthPx = it.width.toFloat() },
            )
        },
        track = { sliderState ->
            UnifiedSliderTrack(
                sliderState = sliderState,
                stepCount = discreteStepCount,
                colors = sliderColors,
                enabled = enabled,
                thumbWidthPx = measuredThumbWidthPx,
            )
        },
    )
}

/** 默认轨道 + 与 thumb 中心对齐的 MD3 圆点刻度（不参与阶梯量化）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedSliderTrack(
    sliderState: SliderState,
    stepCount: Int,
    colors: SliderColors,
    enabled: Boolean,
    thumbWidthPx: Float,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        SliderDefaults.Track(
            sliderState = sliderState,
            enabled = enabled,
            colors = colors,
            // 关闭 Material3 轨道末端的 stop indicator 圆点：首/尾两端不应显示档位点
            // （含 steps=0 的播客进度条，其末端也不应有圆点）。中间档位点由下方 Canvas 绘制。
            drawStopIndicator = null,
            drawTick = { _, _ -> },
        )
        if (stepCount > 0) {
            UnifiedSliderThumbAlignedTickMarks(
                stepCount = stepCount,
                activeEndFraction = sliderState.coercedValueAsFraction,
                colors = colors,
                enabled = enabled,
                thumbWidthPx = thumbWidthPx,
            )
        }
    }
}

/**
 * 在轨道 Canvas 内按 thumb 布局公式绘制刻度（`x = trackWidth × fraction`），
 * 避免外层 padding 或 track 圆角 inset 导致的左右偏移。
 */
@Composable
private fun UnifiedSliderThumbAlignedTickMarks(
    stepCount: Int,
    activeEndFraction: Float,
    colors: SliderColors,
    enabled: Boolean,
    thumbWidthPx: Float,
) {
    val tickFractions = remember(stepCount) { unifiedSliderTickFractions(stepCount) }
    val inactiveTickColor = if (enabled) colors.inactiveTickColor else colors.disabledInactiveTickColor
    val activeTickColor = if (enabled) colors.activeTickColor else colors.disabledActiveTickColor
    // 与 SliderDefaults.Track 一致：InactiveTrackHeight = 16.dp
    Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
        if (tickFractions.isEmpty() || thumbWidthPx <= 0f) return@Canvas
        val tickRadius = SliderDefaults.TickSize.toPx() / 2f
        val centerY = center.y
        tickFractions.forEachIndexed { index, fraction ->
            // 首/尾两端不画档位点，仅中间档位画 tick 圆点。
            if (index == 0 || index == tickFractions.lastIndex) return@forEachIndexed
            val x = unifiedSliderTickCenterX(size.width, fraction)
            val outsideActive = fraction > activeEndFraction
            drawCircle(
                color = if (outsideActive) inactiveTickColor else activeTickColor,
                radius = tickRadius,
                center = Offset(x, centerY),
            )
        }
    }
}

/**
 * 滑块右侧预览文案：拖动时 labelMedium + 主题色 + 轻微放大，松手恢复 bodyMedium。
 */
@Composable
fun UnifiedSliderPreviewValue(
    text: String,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "unifiedSliderPreviewScale",
    )
    Text(
        text = displayCopyForUi(text, DisplayTextKind.Description),
        style = if (isDragging) {
            MaterialTheme.typography.labelMedium
        } else {
            MaterialTheme.typography.bodyMedium
        },
        color = if (isDragging) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    )
}

/** 整数值滑块状态：供设置卡片等自定义布局（标题行 + 预览 + 滑块）复用。 */
@Composable
fun rememberUnifiedIntSliderState(
    committedValue: Int,
    valueRange: IntRange,
): UnifiedIntSliderState {
    val min = valueRange.first
    val max = valueRange.last
    val floatRange = min.toFloat()..max.toFloat()
    val stepCount = (max - min).coerceAtLeast(0)
    var sliderValue by remember(committedValue) {
        mutableFloatStateOf(committedValue.toFloat().coerceIn(floatRange))
    }
    var isDragging by remember { mutableStateOf(false) }
    val previewInt = if (isDragging) {
        sliderValue.roundToInt().coerceIn(min, max)
    } else {
        committedValue.coerceIn(min, max)
    }
    return UnifiedIntSliderState(
        sliderValue = sliderValue,
        isDragging = isDragging,
        previewInt = previewInt,
        min = min,
        max = max,
        stepCount = stepCount,
        onSliderValueChange = { value ->
            isDragging = true
            sliderValue = if (stepCount > 0) {
                applyMagneticSnapToSliderSteps(value, floatRange, stepCount)
            } else {
                value.coerceIn(floatRange)
            }
        },
        onSliderValueChangeFinished = { onCommitted ->
            isDragging = false
            val snapped = if (stepCount > 0) {
                snapSliderValueToNearestStep(sliderValue, floatRange, stepCount).roundToInt()
            } else {
                sliderValue.roundToInt()
            }.coerceIn(min, max)
            sliderValue = snapped.toFloat()
            if (snapped != committedValue) {
                onCommitted(snapped)
            }
        },
    )
}

class UnifiedIntSliderState internal constructor(
    val sliderValue: Float,
    val isDragging: Boolean,
    val previewInt: Int,
    private val min: Int,
    private val max: Int,
    private val stepCount: Int,
    private val onSliderValueChange: (Float) -> Unit,
    private val onSliderValueChangeFinished: ((Int) -> Unit) -> Unit,
) {
    fun onValueChange(value: Float) = onSliderValueChange(value)

    fun onValueChangeFinished(onCommitted: (Int) -> Unit) = onSliderValueChangeFinished(onCommitted)

    val valueRange: ClosedFloatingPointRange<Float> = min.toFloat()..max.toFloat()

    /** 传给 [UnifiedSlider.steps]，触发磁吸 + 松手吸附（非 Material 阶梯）。 */
    val steps: Int = stepCount
}

/** 整数值滑块 + 可选两端文案，适用于独立占位的设置区块。 */
@Composable
fun UnifiedIntSlider(
    state: UnifiedIntSliderState,
    onValueCommitted: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minEdgeLabel: String? = null,
    maxEdgeLabel: String? = null,
    sliderModifier: Modifier = Modifier.fillMaxWidth(),
    cliId: String? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UnifiedSlider(
            value = state.sliderValue.coerceIn(state.valueRange),
            onValueChange = state::onValueChange,
            onValueChangeFinished = { state.onValueChangeFinished(onValueCommitted) },
            valueRange = state.valueRange,
            steps = state.steps,
            modifier = sliderModifier,
            cliId = cliId,
        )
        if (minEdgeLabel != null || maxEdgeLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayCopyForUi(minEdgeLabel.orEmpty(), DisplayTextKind.Description),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = displayCopyForUi(maxEdgeLabel.orEmpty(), DisplayTextKind.Description),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val LiquidSliderTrackHeight = 6.dp
private val LiquidSliderThumbWidth = 40.dp
private val LiquidSliderThumbHeight = 24.dp
/** 滑块中心距组件左右缘的最小留白（= thumb 半宽），避免在卡片内贴边被裁切。 */
internal val LiquidSliderHorizontalGutter = LiquidSliderThumbWidth / 2

@Composable
private fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    primary: Color,
    trackIdleOverride: Color? = null,
) {
    val trackIdle = trackIdleOverride ?: catalogLiquidTrackIdleColor()
    val scope = rememberCoroutineScope()
    val onChangeState = rememberUpdatedState(onValueChange)
    val finishedState = rememberUpdatedState(onValueChangeFinished)
    val rangeState = rememberUpdatedState(valueRange)
    val stepsState = rememberUpdatedState(steps)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val latestValue = rememberUpdatedState(value)
    var dragging by remember { mutableStateOf(false) }
    var pendingChange by remember { mutableFloatStateOf(Float.NaN) }
    var publishJob by remember { mutableStateOf<Job?>(null) }
    val trackBackdrop = rememberLayerBackdrop()
    fun publishChange(next: Float, immediate: Boolean) {
        if (immediate) {
            publishJob?.cancel()
            publishJob = null
            pendingChange = Float.NaN
            onChangeState.value(next)
            return
        }
        pendingChange = next
        if (publishJob?.isActive == true) return
        publishJob = scope.launch {
            withFrameNanos { }
            val v = pendingChange
            pendingChange = Float.NaN
            publishJob = null
            if (!v.isNaN()) onChangeState.value(v)
        }
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .graphicsLayer { clip = false },
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val gutterPx = with(density) { LiquidSliderHorizontalGutter.toPx() }
        val fullWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val innerTrackWidthPx = (fullWidthPx - 2f * gutterPx).coerceAtLeast(1f)
        val animation = remember(scope, valueRange.start, valueRange.endInclusive) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = value.coerceIn(valueRange.start, valueRange.endInclusive),
                valueRange = valueRange.start..valueRange.endInclusive,
                visibilityThreshold = ((valueRange.endInclusive - valueRange.start) * 0.001f).coerceAtLeast(0.0001f),
                initialScale = 1f,
                pressedScale = 1.5f,
                onDragStarted = {},
                onDragStopped = {},
                onDrag = { _, _ -> },
            )
        }
        LaunchedEffect(animation) {
            snapshotFlow { latestValue.value to dragging }.collectLatest { (v, isDrag) ->
                if (liquidSliderShouldFollowExternalValue(isDrag, animation.value, v)) {
                    if (liquidSliderShouldAnimateExternalJump(animation.value, v)) {
                        animation.animateExternalValueTo(v, LiquidSliderExternalFollowSpec)
                    } else {
                        animation.snapToValue(v)
                    }
                }
            }
        }
        val scaledTrack = rememberCatalogScaledBackdrop(
            backdrop = trackBackdrop,
            animation = animation,
            restScaleX = 2f / 3f,
            pressedScaleX = 1f,
            restScaleY = 0f,
            pressedScaleY = 1f,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(LiquidSliderThumbHeight)
                .pointerInput(enabled, valueRange, steps, isLtr, gutterPx) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        val innerTrackPx = size.width.toFloat() - 2f * gutterPx
                        fun applyFinger(fingerX: Float) {
                            val range = rangeState.value
                            val localX = fingerX - gutterPx
                            val raw = liquidSliderValueFromFingerX(
                                localX,
                                innerTrackPx.coerceAtLeast(1f),
                                range,
                                isLtr,
                            )
                            val next = if (stepsState.value > 0) {
                                applyMagneticSnapToSliderSteps(raw, range, stepsState.value)
                            } else {
                                raw.coerceIn(range.start, range.endInclusive)
                            }
                            animation.snapToValue(next)
                            publishChange(next, immediate = false)
                        }
                        fun finishDrag() {
                            dragging = false
                            val range = rangeState.value
                            val stepCount = stepsState.value
                            val snapped = if (stepCount > 0) {
                                snapSliderValueToNearestStep(animation.value, range, stepCount)
                            } else {
                                animation.value.coerceIn(range.start, range.endInclusive)
                            }
                            publishChange(snapped, immediate = true)
                            animation.animateToValue(snapped)
                            finishedState.value()
                            Log.d("LiquidSlider", "dragEnd value=$snapped")
                        }
                        var started = false
                        while (!started) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: return@awaitEachGesture
                            if (change.changedToUpIgnoreConsumed()) {
                                if (!change.isConsumed) {
                                    change.consume()
                                    val range = rangeState.value
                                    val raw = liquidSliderValueFromFingerX(
                                        change.position.x - gutterPx,
                                        innerTrackPx.coerceAtLeast(1f),
                                        range,
                                        isLtr,
                                    )
                                    val next = if (stepsState.value > 0) {
                                        snapSliderValueToNearestStep(raw, range, stepsState.value)
                                    } else {
                                        raw.coerceIn(range.start, range.endInclusive)
                                    }
                                    animation.animateToValue(next)
                                    publishChange(next, immediate = true)
                                    finishedState.value()
                                    Log.d("LiquidSlider", "tap value=$next")
                                }
                                return@awaitEachGesture
                            }
                            if (change.isConsumed) return@awaitEachGesture
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (abs(dx) >= touchSlop && abs(dx) >= abs(dy)) {
                                change.consume()
                                started = true
                                dragging = true
                                animation.press()
                                Log.d("LiquidSlider", "dragStart x=${change.position.x}")
                                applyFinger(change.position.x)
                            } else if (abs(dy) >= touchSlop && abs(dy) > abs(dx)) {
                                return@awaitEachGesture
                            }
                        }
                        drag(down.id) { change ->
                            change.consume()
                            applyFinger(change.position.x)
                        }
                        finishDrag()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSliderHorizontalGutter)
                    .layerBackdrop(trackBackdrop)
                    .clip(CatalogLiquidCapsuleShape)
                    .height(LiquidSliderTrackHeight),
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(trackIdle),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(if (isLtr) 0f else 1f, 0.5f)
                            scaleX = animation.progress.coerceAtLeast(0.001f)
                        }
                        .background(primary),
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { clip = false },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier
                        .graphicsLayer {
                            val thumbW = size.width
                            val centerX = if (isLtr) {
                                gutterPx + innerTrackWidthPx * animation.progress
                            } else {
                                fullWidthPx - gutterPx - innerTrackWidthPx * animation.progress
                            }
                            translationX = centerX - thumbW / 2f
                        }
                        .catalogLiquidSliderThumb(
                            scaledTrack,
                            animation,
                        )
                        .size(LiquidSliderThumbWidth, LiquidSliderThumbHeight),
                )
            }
        }
    }
}
