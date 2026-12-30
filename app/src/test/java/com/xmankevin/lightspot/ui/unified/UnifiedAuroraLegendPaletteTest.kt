package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedAuroraLegendPaletteTest {

    @Test
    fun palette_hasTenDistinctColorsInLockedOrder() {
        assertEquals(10, UnifiedAuroraLegendPalette.size)
        assertEquals(10, UnifiedAuroraLegendPalette.toSet().size)
        assertEquals(UnifiedAuroraBlobAmber, unifiedAuroraLegendColor(0))
        assertEquals(UnifiedAuroraBlobViolet, unifiedAuroraLegendColor(1))
        assertEquals(UnifiedAuroraBlobTeal, unifiedAuroraLegendColor(2))
        assertEquals(UnifiedAuroraBlobBlue, unifiedAuroraLegendColor(3))
        assertEquals(UnifiedAuroraLegendRed, unifiedAuroraLegendColor(4))
        assertEquals(UnifiedAuroraLegendOrange, unifiedAuroraLegendColor(5))
        assertEquals(UnifiedAuroraLegendLime, unifiedAuroraLegendColor(6))
        assertEquals(UnifiedAuroraLegendFuchsia, unifiedAuroraLegendColor(7))
        assertEquals(UnifiedAuroraLegendIndigo, unifiedAuroraLegendColor(8))
        assertEquals(UnifiedAuroraLegendSky, unifiedAuroraLegendColor(9))
        (0 until 10).forEach { left ->
            ((left + 1) until 10).forEach { right ->
                assertTrue(
                    "rank $left and $right share a color",
                    unifiedAuroraLegendColor(left) != unifiedAuroraLegendColor(right),
                )
            }
        }
    }

    @Test
    fun topicBarAndStudyLegend_shareTheSameColorHelper() {
        val bar = SourceGuard.read("ui/unified/UnifiedInsightTopicBar.kt")
        val settings = SourceGuard.read("ui/screens/SettingsScreen.kt")
        assertTrue(bar.hasCode("unifiedAuroraLegendColor(colorIndex)"))
        assertTrue(settings.hasCode("unifiedAuroraLegendColor(item.colorIndex)"))
    }
}
