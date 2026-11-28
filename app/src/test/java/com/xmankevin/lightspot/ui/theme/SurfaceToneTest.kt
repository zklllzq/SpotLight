package com.xmankevin.lightspot.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class SurfaceToneTest {

    @Test
    fun lightAndDarkEntryFillsAreTheOpaqueCardPanels() {
        assertEquals(Color(0xFFF0F1F2), LightSurfaceTone.contentArea)
        assertEquals(Color.White, LightSurfaceTone.cardPanel)
        assertEquals(Color.White, LightSurfaceTone.cardEntryFill)
        assertEquals(Color(0xFF1A1A1A), DarkSurfaceTone.contentArea)
        assertEquals(Color(0xFF2E2E2E), DarkSurfaceTone.cardPanel)
        assertEquals(Color(0xFF2E2E2E), DarkSurfaceTone.cardEntryFill)
    }

    @Test
    fun entryFillIsComputedOnceFromTheSameFormula() {
        assertEquals(
            opaqueEntryFill(LightSurfaceTone.cardPanel, LightSurfaceTone.contentArea),
            LightSurfaceTone.cardEntryFill,
        )
        assertEquals(
            opaqueEntryFill(DarkSurfaceTone.cardPanel, DarkSurfaceTone.contentArea),
            DarkSurfaceTone.cardEntryFill,
        )
    }

    @Test
    fun translucentEntryStillBlendsOntoThePage() {
        val glassy = Color.White.copy(alpha = 0.5f)
        val page = LightSurfaceTone.contentArea
        val fill = opaqueEntryFill(glassy, page)
        assertEquals(1f, fill.alpha, 0.001f)
        val mixed = glassy.red * glassy.alpha + page.red * (1f - glassy.alpha)
        assertEquals(mixed, fill.red, 0.02f)
        assertEquals(page, opaqueEntryFill(page, Color.White))
    }
}
