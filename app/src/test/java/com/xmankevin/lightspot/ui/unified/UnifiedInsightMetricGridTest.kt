package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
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
}
