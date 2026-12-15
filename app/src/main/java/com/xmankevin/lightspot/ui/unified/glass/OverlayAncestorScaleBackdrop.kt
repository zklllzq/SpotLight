package com.xmankevin.lightspot.ui.unified.glass

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain
import com.xmankevin.lightspot.ui.unified.hdr.HdrBackdropSamplingUnwrap
import kotlin.math.abs

/** 浮层背板在外层缩放之外的布局坐标；绘制期读 live，不走 Composition。 */
internal class OverlayAncestorTransformStore {
    var coordinates: LayoutCoordinates? = null
}

/**
 * 浮层背板被外层缩放包住时（菜单弹出 scale），Kyant 只反算本层 layerBlock，
 * 页采样会按外层缩放再画一遍：页内 HDR SurfaceView 节点被拖着缩放、挖洞与替身位图错位。
 * 在整条采样（含 HDR 替身）外乘外层缩放的逆，页内容落回屏幕原位；须包在 HDR 替身层外面。
 */
@Stable
internal class OverlayAncestorScaleBackdropEngine(
    private val base: Backdrop,
    private val host: OverlayAncestorTransformStore,
) : Backdrop, HdrBackdropSamplingUnwrap {
    override val hdrSamplingBase: Backdrop get() = base

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val scale = host.coordinates?.let(::ancestorRootScale)
        if (scale == null || (abs(scale.x - 1f) < ScaleEpsilon && abs(scale.y - 1f) < ScaleEpsilon)) {
            with(base) { drawBackdrop(density, coordinates, layerBlock) }
            return
        }
        withTransform({ scale(1f / scale.x, 1f / scale.y, Offset.Zero) }) {
            with(base) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}

/** 本地 → 根的轴向缩放；坐标未挂载或尺寸为零时 null。 */
internal fun ancestorRootScale(coordinates: LayoutCoordinates): Offset? {
    if (!coordinates.isAttached) return null
    val w = coordinates.size.width.toFloat()
    val h = coordinates.size.height.toFloat()
    if (w <= 0f || h <= 0f) return null
    return try {
        val origin = coordinates.localToWindowByCoordinateChain(Offset.Zero)
        val sx = (coordinates.localToWindowByCoordinateChain(Offset(w, 0f)) - origin).getDistance() / w
        val sy = (coordinates.localToWindowByCoordinateChain(Offset(0f, h)) - origin).getDistance() / h
        if (sx <= 0f || sy <= 0f) null else Offset(sx, sy)
    } catch (_: IllegalStateException) {
        null
    }
}

private const val ScaleEpsilon = 0.001f
