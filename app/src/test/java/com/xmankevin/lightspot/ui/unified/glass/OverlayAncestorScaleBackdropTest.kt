package com.xmankevin.lightspot.ui.unified.glass

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.Backdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** 菜单弹出缩放包住背板时，页采样须落回屏幕原位（否则拖动页内 HDR SurfaceView）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverlayAncestorScaleBackdropTest {

    @Test
    fun ancestorScale_isUndoneAroundWholeSample() {
        val scaled = layoutHost(scale = 0.5f)
        val rootScale = ancestorRootScale(scaled)
        assertNotNull(rootScale)
        assertEquals(0.5f, rootScale!!.x, 0.001f)
        assertEquals(0.5f, rootScale.y, 0.001f)

        val pixels = drawThrough(scaled)
        assertEquals(Color.Red, pixels(205, 205))
        assertEquals(Color.Transparent, pixels(105, 105))
    }

    @Test
    fun unscaledHost_drawsSampleUnchanged() {
        val pixels = drawThrough(layoutHost(scale = 1f))
        assertEquals(Color.Red, pixels(105, 105))
        assertEquals(Color.Transparent, pixels(205, 205))
    }

    private fun layoutHost(scale: Float): LayoutCoordinates {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var coords: LayoutCoordinates? = null
        activity.setContent {
            val sidePx = with(LocalDensity.current) { 200f.toDp() }
            Box(
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
            ) {
                Box(Modifier.size(sidePx).onPlaced { coords = it })
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(coords)
        return coords!!
    }

    private fun drawThrough(hostCoords: LayoutCoordinates): (Int, Int) -> Color {
        val host = OverlayAncestorTransformStore().apply { coordinates = hostCoords }
        val backdrop = OverlayAncestorScaleBackdropEngine(RedSquareBackdrop, host)
        val bitmap = ImageBitmap(400, 400)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(400f, 400f)) {
            with(backdrop) { drawBackdrop(Density(1f), null, null) }
        }
        val map = bitmap.toPixelMap()
        return { x, y -> map[x, y] }
    }

    private object RedSquareBackdrop : Backdrop {
        override val isCoordinatesDependent: Boolean = false

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?,
        ) {
            drawRect(Color.Red, topLeft = Offset(100f, 100f), size = Size(10f, 10f))
        }
    }
}
