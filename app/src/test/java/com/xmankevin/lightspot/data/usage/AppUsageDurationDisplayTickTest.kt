package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUsageDurationDisplayTickTest {

    @Test
    fun hiddenStudy_doesNotRefreshDisplayedText() {
        val tick = AppUsageDurationDisplayPolicy()
        val first = tick.onSample(studyVisible = true, durationMs = 60_000L, nowMs = 1_000L)
        assertEquals("1 分钟", first)
        val hidden = tick.onSample(studyVisible = false, durationMs = 120_000L, nowMs = 2_000L)
        assertEquals("1 分钟", hidden)
        assertFalse(tick.didRefreshOnLastSample)
    }

    @Test
    fun visibleStudy_refreshesEveryMinuteAndOnReturn() {
        val tick = AppUsageDurationDisplayPolicy()
        tick.onSample(studyVisible = true, durationMs = 60_000L, nowMs = 0L)
        val sameMinute = tick.onSample(studyVisible = true, durationMs = 90_000L, nowMs = 30_000L)
        assertEquals("1 分钟", sameMinute)
        val nextMinute = tick.onSample(studyVisible = true, durationMs = 120_000L, nowMs = 60_000L)
        assertEquals("2 分钟", nextMinute)
        tick.onSample(studyVisible = false, durationMs = 180_000L, nowMs = 90_000L)
        val returned = tick.onSample(studyVisible = true, durationMs = 180_000L, nowMs = 91_000L)
        assertEquals("3 分钟", returned)
        assertTrue(tick.didRefreshOnLastSample)
    }
}
