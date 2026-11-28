package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

/**
 * 栈顶层的跟手变形：手机 translateX(p·70) scale(1−.12p)；大屏 translateX(d·.3) scale(1−.1p)、圆角 28·min(1,3p)。
 * 进度来自应用内左缘拖动；系统返回（[UnifiedPageBackHandler]）不跟手。
 * [enableEdgeSwipe] 时左缘 24dp 也能拖，松手过 [FluxFrameMotionPolicy.BACK_COMMIT] 才调用 [onCommit]。
 */
fun Modifier.fluxBackLayer(
    key: Any,
    pad: Boolean,
    enableEdgeSwipe: Boolean,
    onCommit: () -> Unit,
    /** 拖动中把本层裁成屏幕四角；null 时用 [FluxFrameMotionPolicy.PAD_BACK_RADIUS_DP] 渐变圆角（仅大屏）。 */
    corners: SystemDisplayCornerRadii? = null,
): Modifier = this
    // 关着时不挂触摸节点：重叠的兄弟层里触摸只交给最上面带触摸节点的那层，空挂一个会挡住下面整页。
    .then(if (enableEdgeSwipe) Modifier.fluxEdgeSwipe(pad, onCommit) else Modifier)
    .graphicsLayer {
        if (!FluxBackGestureCoordinator.owns(key)) return@graphicsLayer
        val p = FluxBackGestureCoordinator.progress.coerceIn(0f, 1f)
        if (p <= 0f) return@graphicsLayer
        val s: Float
        if (pad) {
            s = 1f - FluxFrameMotionPolicy.PAD_BACK_SHRINK * p
            translationX = size.width * FluxFrameMotionPolicy.PAD_BACK_SPAN * FluxFrameMotionPolicy.PAD_BACK_SHIFT * p
            if (corners == null) {
                clip = true
                shape = RoundedCornerShape((FluxFrameMotionPolicy.PAD_BACK_RADIUS_DP * minOf(1f, p * 3f)).dp)
            }
        } else {
            s = 1f - FluxFrameMotionPolicy.PHONE_BACK_SHRINK * p
            translationX = FluxFrameMotionPolicy.PHONE_BACK_SHIFT_DP.dp.toPx() * p
        }
        if (corners != null) {
            clip = true
            shape = systemDisplayCornerShape(corners)
        }
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin.Center
    }

private fun Modifier.fluxEdgeSwipe(pad: Boolean, onCommit: () -> Unit): Modifier =
    pointerInput(pad, onCommit) {
        val edge = FluxFrameMotionPolicy.EDGE_BACK_DP.dp.toPx()
        val slop = viewConfiguration.touchSlop
        val travel = if (pad) {
            size.width.coerceAtLeast(1) * FluxFrameMotionPolicy.PAD_BACK_SPAN
        } else {
            FluxFrameMotionPolicy.PHONE_BACK_TRAVEL_DP.dp.toPx()
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x > edge) return@awaitEachGesture
            var tracking = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    if (!tracking) {
                        if (abs(dx) < slop && abs(dy) < slop) continue
                        if (abs(dy) > abs(dx)) return@awaitEachGesture
                        tracking = true
                    }
                    change.consume()
                    FluxBackGestureCoordinator.progress = (dx / travel).coerceIn(0f, 1f)
                }
            } finally {
                if (tracking) {
                    FluxBackGestureCoordinator.settle(
                        commit = FluxFrameMotionPolicy.backShouldCommit(FluxBackGestureCoordinator.progress),
                        onCommit = onCommit,
                    )
                }
            }
        }
    }

/**
 * 整页层的跟手返回：[enabled] 时把本层登记为栈顶，由应用内左缘拖动驱动（系统返回不跟手）。
 * [floor] 只用来分手机 / 大屏（大屏右栏层传 ≥ 0.89）。
 */
@Composable
fun Modifier.fluxEdgeBack(
    enabled: Boolean,
    floor: Float,
    onCommit: () -> Unit,
): Modifier {
    val key = rememberFluxBackLayerKey(enabled)
    return fluxBackLayer(
        key = key,
        pad = floor >= 0.89f,
        enableEdgeSwipe = enabled,
        onCommit = rememberStableCallback(onCommit),
        corners = rememberFluxPaneCorners(pad = floor >= 0.89f),
    )
}

/** 给手势用的固定身份回调，内部总是调最新的那个，避免每次重组重启手势。 */
@Composable
fun rememberStableCallback(callback: () -> Unit): () -> Unit {
    val latest by rememberUpdatedState(callback)
    return androidx.compose.runtime.remember { { latest() } }
}
