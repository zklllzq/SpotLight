package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedMetricGridTest {

    @Test
    fun columnCount_followsItemCountAndCardWidth() {
        assertEquals(2, unifiedMetricGridColumnCount(itemCount = 4, widthDp = 160f))
        assertEquals(4, unifiedMetricGridColumnCount(itemCount = 4, widthDp = 360f))
        assertEquals(3, unifiedMetricGridColumnCount(itemCount = 3, widthDp = 360f))
        assertEquals(1, unifiedMetricGridColumnCount(itemCount = 3, widthDp = 80f))
    }

    @Test
    fun threeSurfaces_useSameMetricGrid() {
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        val aurora = SourceGuard.read("ui/unified/UnifiedAuroraHabitCard.kt")
        assertTrue(insight.hasCode("UnifiedMetricGrid("))
        assertTrue(aurora.hasCode("UnifiedMetricGrid("))
        assertFalse(insight.hasCode("InsightBigNumber("))
    }

    @Test
    fun grid_isPureVisualWithoutSamplingSource() {
        val grid = SourceGuard.read("ui/unified/UnifiedMetricGrid.kt")
        val tree = KotlinAst.parseMain("ui/unified/UnifiedMetricGrid.kt")
        assertTrue(grid.hasCode("Alignment.CenterVertically") || grid.hasCode("Alignment.Center"))
        assertEquals(0, KotlinAst.referenceCount(tree, "rememberLayerBackdrop"))
        assertFalse(grid.hasCode("import com.xmankevin.lightspot.data."))
        assertTrue(grid.hasCode("unifiedMetricGridColumnCount"))
    }
}
