package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarEdgeLightingGradientStops
class OverlayEdgeLightingTallSurfaceTest {

    @Test
    fun bottomBandAnchorsToCanvasBottomOnTallSurface() {
        val (_, bottom) = unifiedTopBarEdgeLightingGradientStops(
            canvasHeightPx = 2000f,
            bandReferenceHeightPx = 192f,
            topSpecular = 0.2f,
            topFill = 0.1f,
            bottomSpecular = 0.14f,
            bottomFill = 0.06f,
        )
        require(bottom.size >= 3)
        val transparentEnd = bottom[1].first
        val fillStart = bottom[2].first
        assertTrue(
            "高背板底缘光不得从顶部 8% 起罩住整卡（暗色会看成一段变黑）",
            transparentEnd > 0.85f,
        )
        assertTrue(fillStart > transparentEnd)
        assertTrue(fillStart > 0.95f)
    }

    @Test
    fun buttonHeightStopsStayCompatible() {
        val (_, bottom) = unifiedTopBarEdgeLightingGradientStops(
            canvasHeightPx = 192f,
            bandReferenceHeightPx = 192f,
            topSpecular = 0.2f,
            topFill = 0.1f,
            bottomSpecular = 0.14f,
            bottomFill = 0.06f,
        )
        require(bottom.size >= 3)
        assertTrue(kotlin.math.abs(bottom[1].first - 0.58f) < 0.02f)
        assertTrue(kotlin.math.abs(bottom[2].first - 0.86f) < 0.02f)
    }
}
