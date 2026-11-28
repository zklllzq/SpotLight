package com.xmankevin.lightspot.ui.unified.hdr

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.viewinterop.AndroidView
import com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr

/**
 * 全局按压光晕 overlay 根 Composable。
 *
 * - 单例 [HdrGlowGLSurfaceView] 覆盖全窗口，所有按压组件经 [LocalHdrGlowOverlayCoordinator]
 *   注册/更新/注销按压点，由本 Composable 统一喂入 SurfaceView 渲染。
 * - 挂载条件：API >= 34（设备能力门控）；**不随 HDR 开关卸载**（避免 setup→teardown→setup snapalloc 崩溃），
 *   HDR 开关关闭时 `setActive(false)` 降 headroom + 停 vsync + 透明清帧。
 * - 旋转期 `setActive(false)` 停渲染（mem-112），settled 后恢复；不 `key(orientation)` 包裹（mem-112）。
 * - 跟手坐标走 [HdrGlowOverlayCoordinator.onPointsChanged] 直推，**禁止**订阅 glowPoints 重组 AndroidView。
 *
 * 必须挂载于每个有按压光晕的窗口顶层（[com.xmankevin.lightspot.MainActivity] /
 * [com.xmankevin.lightspot.ui.VideoPlayerActivity] / 统一面板窗口 / 面板之上的弹窗窗口），
 * 并 `provides` [LocalHdrGlowOverlayCoordinator]。光晕按 `positionInWindow` 定位，跨窗口不能共用一层。
 *
 * @param layerHdr per-layer HDR 实现，由调用方（business / shell）注入；ui/unified 不直连 data 层。
 */
@Composable
fun HdrGlowOverlayRoot(
    layerHdr: HdrGlowLayerHdr,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        HdrGlowOverlayRootApi34(layerHdr, modifier)
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
private fun HdrGlowOverlayRootApi34(
    layerHdr: HdrGlowLayerHdr,
    modifier: Modifier,
) {
    val coordinator = LocalHdrGlowOverlayCoordinator.current ?: return

    val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
    val isHdrCapable = LocalHdrCapabilities.current
    val hdrGate = shouldRenderHdr(hdrDisplayEnabled, isHdrCapable)

    val orientation = LocalConfiguration.current.orientation

    // 旋转期停渲染：orientation 变化触发短暂 setActive(false)，settled 后恢复（mem-112）。
    // 不 key(orientation) 包裹全局 overlay（mem-112），仅用 LaunchedEffect 触发 state。
    var rotationSettling by remember { mutableStateOf(false) }
    LaunchedEffect(orientation) {
        rotationSettling = true
        kotlinx.coroutines.delay(ROTATION_SETTLE_MS)
        rotationSettling = false
    }

    val hasActiveGlow = coordinator.isActive()
    SideEffect {
        HdrGlowGlPrepare.arm(hdrGate)
    }
    val sink = remember { HdrGlowOverlayPointSink() }
    val paneDrag = com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag.current

    DisposableEffect(coordinator) {
        sink.coordinator = coordinator
        coordinator.onPointsChanged = sink::push
        HdrGlowOverlayActiveRegistry.attach(coordinator)
        onDispose {
            HdrGlowOverlayActiveRegistry.detach(coordinator)
            coordinator.onPointsChanged = null
            sink.coordinator = null
        }
    }

    AndroidView(
        factory = { ctx ->
            HdrGlowGLSurfaceView(ctx, layerHdr).also { sv ->
                sv.setPaneDragInProgressSource(paneDrag::inProgress)
                sink.view = sv
                HdrGlowOverlayActiveRegistry.attachSurface(sv)
            }
        },
        update = { sv ->
            sv.setPaneDragInProgressSource(paneDrag::inProgress)
            sink.view = sv
            HdrGlowOverlayActiveRegistry.attachSurface(sv)
            coordinator.requestIdlePrepare = { sv.ensureGlReady() }
            sv.onPipelineReady = { coordinator.flushPendingAfterPipelineReady() }
            sv.onFirstGlowPresented = { HdrGlowGlPrepare.markFirstGlowPresented() }
            val active = hdrGate && hasActiveGlow && !rotationSettling
            sv.setActive(active)
            sink.push()
        },
        onRelease = {
            sink.view?.let { HdrGlowOverlayActiveRegistry.detachSurface(it) }
            sink.view = null
            it.release()
        },
        modifier = modifier.onGloballyPositioned {
            sink.offset = it.positionInWindow()
            sink.push()
        },
    )
}

/**
 * 宿主高度会形变时（统一面板随内容伸缩），把光晕 Surface 高度钉在 [heightPx]，对外仍报宿主尺寸。
 *
 * Surface 跟着宿主每帧改尺寸：固定 buffer 被拉伸进新 View 尺寸 → 光晕偏出组件；
 * 停稳后 setFixedSize 重建 SurfaceControl → GL 线程撞上已 release 的 SC 退出 → 之后再无光晕。
 * 宿主平移仍跟着走，坐标由 [HdrGlowOverlayPointSink.offset] 换算。
 * 宿主比 [heightPx] 还高时跟宿主走：宁可退回改尺寸，也不截断宿主底部的光晕。
 */
fun Modifier.hdrGlowSurfaceStableHeight(heightPx: Int): Modifier = layout { measurable, constraints ->
    val boundedParentHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    val surfaceHeight = maxOf(heightPx, boundedParentHeight, constraints.minHeight)
    val placeable = measurable.measure(
        constraints.copy(minHeight = surfaceHeight, maxHeight = surfaceHeight),
    )
    layout(
        constraints.constrainWidth(placeable.width),
        constraints.constrainHeight(placeable.height),
    ) {
        placeable.place(0, 0)
    }
}

private class HdrGlowOverlayPointSink {
    var view: HdrGlowGLSurfaceView? = null
    var offset: Offset = Offset.Zero
    var coordinator: HdrGlowOverlayCoordinator? = null

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun push(points: List<GlowPointParams> = coordinator?.glowPoints?.values?.toList().orEmpty()) {
        val sv = view ?: return
        val o = offset
        sv.setGlowPoints(
            if (o == Offset.Zero) points else points.map { it.translated(o.x, o.y) },
        )
    }
}

private const val ROTATION_SETTLE_MS = 300L
