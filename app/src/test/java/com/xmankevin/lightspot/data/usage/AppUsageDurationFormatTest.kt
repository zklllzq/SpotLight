package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUsageDurationFormatTest {

    @Test
    fun underOneMinute_showsUnderOneMinute() {
        assertEquals("不到 1 分钟", formatUsageDuration(0L))
        assertEquals("不到 1 分钟", formatUsageDuration(59_999L))
    }

    @Test
    fun minutesOnly_untilFiftyNine() {
        assertEquals("1 分钟", formatUsageDuration(60_000L))
        assertEquals("59 分钟", formatUsageDuration(59 * 60_000L))
    }

    @Test
    fun hoursAndMinutes_afterSixtyMinutes() {
        assertEquals("1 小时 0 分钟", formatUsageDuration(60 * 60_000L))
        assertEquals("1 小时 5 分钟", formatUsageDuration((60 + 5) * 60_000L))
    }

    @Test
    fun daysHoursMinutes_afterTwentyFourHours() {
        val day = 24 * 60 * 60_000L
        assertEquals("1 天 0 小时 0 分钟", formatUsageDuration(day))
        assertEquals("1 天 2 小时 3 分钟", formatUsageDuration(day + 2 * 60 * 60_000L + 3 * 60_000L))
    }

    @Test
    fun neverUsesMonth() {
        val text = formatUsageDuration(40L * 24 * 60 * 60_000L)
        assertEquals(false, text.contains("月"))
    }
}
