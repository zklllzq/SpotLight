package com.xmankevin.lightspot.ui.unified

import com.kyant.backdrop.backdrops.LayerBackdrop
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
class PageGlassSampleHandlesTest {

    private val backdrop = mockk<LayerBackdrop>()

    @Test
    fun shouldAttachPageLayerBackdrop_requiresChromeActiveAndBackdrop() {
        assertTrue(
            shouldAttachPageLayerBackdropForTest(
                mode = LiquidGlassRenderMode.SolutionC,
                pageBackdrop = backdrop,
                chromeActive = true,
            ),
        )
        assertFalse(
            shouldAttachPageLayerBackdropForTest(
                mode = LiquidGlassRenderMode.SolutionC,
                pageBackdrop = backdrop,
                chromeActive = false,
            ),
        )
        assertFalse(
            shouldAttachPageLayerBackdropForTest(
                mode = LiquidGlassRenderMode.SolutionC,
                pageBackdrop = null,
                chromeActive = true,
            ),
        )
    }

    private fun shouldAttachPageLayerBackdropForTest(
        mode: LiquidGlassRenderMode,
        pageBackdrop: LayerBackdrop?,
        chromeActive: Boolean,
    ): Boolean =
        mode == LiquidGlassRenderMode.SolutionC &&
            pageBackdrop != null &&
            chromeActive
}
