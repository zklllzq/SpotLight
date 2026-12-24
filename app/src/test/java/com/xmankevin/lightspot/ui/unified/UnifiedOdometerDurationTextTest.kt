package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedOdometerDurationTextTest {

    @Test
    fun splitsDigitsAndUnits() {
        val parts = splitOdometerDurationParts("1 小时 5 分钟")
        assertEquals(listOf("1", "小时", "5", "分钟"), parts.map { it.text })
        assertTrue(parts[0].isDigit)
        assertTrue(!parts[1].isDigit)
    }

    @Test
    fun underOneMinute_hasNoMonth() {
        val parts = splitOdometerDurationParts("不到 1 分钟")
        assertTrue(parts.none { it.text.contains("月") })
    }
}
