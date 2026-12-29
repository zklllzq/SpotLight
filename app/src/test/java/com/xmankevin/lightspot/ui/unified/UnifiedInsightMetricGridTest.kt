package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedInsightMetricGridTest {

    @Test
    fun columns_adaptToCountAndWidth() {
        assertEquals(1, insightMetricGridColumns(280f, 4))
        assertEquals(2, insightMetricGridColumns(360f, 4))
        assertEquals(2, insightMetricGridColumns(360f, 2))
        assertEquals(1, insightMetricGridColumns(360f, 1))
        assertEquals(3, insightMetricGridColumns(560f, 4))
        assertEquals(4, insightMetricGridColumns(800f, 4))
        assertEquals(3, insightMetricGridColumns(800f, 3))
    }

    @Test
    fun driftGrid_keepsEqualRowHeightWithoutHeightMorph() {
        val grid = SourceGuard.read("ui/unified/UnifiedInsightSignalCard.kt")
        assertFalse(grid.hasCode("UnifiedAnimateFilledContentHeight"))
        assertTrue(grid.hasCode("fillIncomingHeight = true"))
        assertTrue(grid.hasCode("fillMaxHeight()"))
        assertFalse(grid.hasCode("forceChildHeight"))
        assertFalse(grid.hasCode("minIntrinsicHeight"))
        assertTrue(grid.hasCode("animateContentSize = false"))
        assertTrue(grid.hasCode("IntrinsicSize.Max"))
        assertFalse(grid.hasCode("tileFooter"))
        assertTrue(grid.hasCode("showTrailingArrow"))
        assertTrue(grid.hasCode("KeyboardArrowRight"))
        // 同一行等高时文字从卡片顶部排起，只有箭头自己垂直居中。
        assertFalse(grid.hasCode("verticalAlignment = Alignment.CenterVertically"))
        assertTrue(grid.hasCode("Modifier.align(Alignment.CenterVertically)"))
        assertFalse(grid.hasCode("UnifiedCapsuleButton"))
        assertFalse(grid.hasCode("UnifiedInsightSignalCard"))
    }
}
