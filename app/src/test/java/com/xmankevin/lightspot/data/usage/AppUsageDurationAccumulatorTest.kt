package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUsageDurationAccumulatorTest {

    @Test
    fun countsOnlyWhileAllowed() {
        val acc = AppUsageDurationCountPolicy()
        acc.onSample(countingNow = true, nowMs = 1_000L)
        acc.onSample(countingNow = true, nowMs = 4_000L)
        assertEquals(3_000L, acc.displayedMs())
        acc.onSample(countingNow = false, nowMs = 5_000L)
        assertEquals(4_000L, acc.savedMs)
        assertEquals(0L, acc.unsavedMs)
    }

    @Test
    fun persistEveryMinuteWhileCounting() {
        val acc = AppUsageDurationCountPolicy()
        acc.onSample(countingNow = true, nowMs = 0L)
        acc.onSample(countingNow = true, nowMs = 60_000L)
        assertEquals(60_000L, acc.savedMs)
        assertEquals(0L, acc.unsavedMs)
    }

    @Test
    fun killKeepsOnlySaved() {
        val acc = AppUsageDurationCountPolicy(savedMs = 10_000L)
        acc.onSample(countingNow = true, nowMs = 0L)
        acc.onSample(countingNow = true, nowMs = 5_000L)
        val restored = AppUsageDurationCountPolicy(savedMs = acc.savedMs)
        assertEquals(10_000L, restored.displayedMs())
    }
}
