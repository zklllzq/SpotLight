package com.xmankevin.lightspot.ui.screens

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import com.xmankevin.lightspot.BuildConfig

/** 只在调试包写：超过这个毫秒数的测量 / 组合段才记，定位转屏首帧卡在哪一块。 */
private const val RotationCostLogThresholdMs = 8.0

/** 本节点（含 Lazy / BoxWithConstraints 在测量里组合的子项）一次测量的耗时。 */
internal fun Modifier.measureCostProbe(name: String): Modifier =
    if (!BuildConfig.DEBUG) {
        this
    } else {
        layout { measurable, constraints ->
            val start = System.nanoTime()
            val placeable = measurable.measure(constraints)
            val ms = (System.nanoTime() - start) / 1_000_000.0
            if (ms >= RotationCostLogThresholdMs) {
                Log.d("RotationCost", "measure $name ${"%.1f".format(ms)}ms max=${constraints.maxWidth}x${constraints.maxHeight}")
            }
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
    }

/**
 * 只在调试包写：方向变化后若干帧的分段耗时（毫秒，相对方向变化时刻），
 * 看转屏首帧慢在重组 / 测量 / 绘制 / 渲染线程哪一段。
 */
private const val RotationFramesAfterConfigChange = 60
private var rotationConfigChangeNs = 0L
private var rotationRemainingFrames = 0
private var rotationFrameProbeAttached = false

internal fun attachRotationFrameProbe(window: Window) {
    if (!BuildConfig.DEBUG || rotationFrameProbeAttached) return
    rotationFrameProbeAttached = true
    window.addOnFrameMetricsAvailableListener(
        { _, metrics, _ -> logRotationFrame(metrics) },
        Handler(Looper.getMainLooper()),
    )
}

internal fun markRotationConfigChange() {
    if (!BuildConfig.DEBUG) return
    rotationConfigChangeNs = System.nanoTime()
    rotationRemainingFrames = RotationFramesAfterConfigChange
    Log.d("RotationCost", "frame cfgChange")
}

private fun logRotationFrame(metrics: FrameMetrics) {
    if (rotationRemainingFrames <= 0) return
    val vsync = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
    if (vsync < rotationConfigChangeNs) return
    rotationRemainingFrames--
    fun ms(id: Int) = "%.1f".format(metrics.getMetric(id) / 1_000_000.0)
    Log.d(
        "RotationCost",
        "frame +${"%.1f".format((vsync - rotationConfigChangeNs) / 1_000_000.0)}ms " +
            "total=${ms(FrameMetrics.TOTAL_DURATION)} delay=${ms(FrameMetrics.UNKNOWN_DELAY_DURATION)} " +
            "input=${ms(FrameMetrics.INPUT_HANDLING_DURATION)} anim=${ms(FrameMetrics.ANIMATION_DURATION)} " +
            "layout=${ms(FrameMetrics.LAYOUT_MEASURE_DURATION)} draw=${ms(FrameMetrics.DRAW_DURATION)} " +
            "sync=${ms(FrameMetrics.SYNC_DURATION)} issue=${ms(FrameMetrics.COMMAND_ISSUE_DURATION)} " +
            "swap=${ms(FrameMetrics.SWAP_BUFFERS_DURATION)} gpu=${ms(FrameMetrics.GPU_DURATION)} " +
            "first=${metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME)}",
    )
}

/** [content] 这一次组合（不含它内部延后到测量阶段的子组合）的耗时。 */
@Composable
internal fun ComposeCostProbe(name: String, content: @Composable () -> Unit) {
    if (!BuildConfig.DEBUG) {
        content()
        return
    }
    val start = System.nanoTime()
    content()
    val ms = (System.nanoTime() - start) / 1_000_000.0
    if (ms >= RotationCostLogThresholdMs) {
        Log.d("RotationCost", "compose $name ${"%.1f".format(ms)}ms")
    }
}
