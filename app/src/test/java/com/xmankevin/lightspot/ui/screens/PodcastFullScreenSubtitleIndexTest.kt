package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastFullScreenSubtitleIndexTest {

    @Test
    fun emptyStarts_returnsMinusOne() {
        assertEquals(-1, indexOfSegmentForTimeMs(0L, emptyList(), 100L))
    }

    @Test
    fun singleSegment_mapsZero() {
        assertEquals(0, indexOfSegmentForTimeMs(0L, listOf(0L), 10_000L))
        assertEquals(0, indexOfSegmentForTimeMs(5L, listOf(0L), 10_000L))
    }

    @Test
    fun tPastTotalMs_clampsToLast() {
        assertEquals(2, indexOfSegmentForTimeMs(100L, listOf(0L, 30L, 60L), 100L))
    }

    @Test
    fun tNegative_returnsMinusOne() {
        assertEquals(-1, indexOfSegmentForTimeMs(-1L, listOf(0L, 10L), 100L))
    }

    @Test
    fun beforeFirstStart_returnsMinusOne() {
        assertEquals(-1, indexOfSegmentForTimeMs(5L, listOf(10L, 20L), 100L))
    }

    @Test
    fun boundary_fiveGoesToSecondSegment() {
        val starts = listOf(0L, 5L, 10L)
        assertEquals(0, indexOfSegmentForTimeMs(4L, starts, 100L))
        assertEquals(1, indexOfSegmentForTimeMs(5L, starts, 100L))
        assertEquals(2, indexOfSegmentForTimeMs(10L, starts, 100L))
    }

    @Test
    fun duplicateZeros_pickFirstAtTZero() {
        val starts = listOf(0L, 0L, 0L, 5L)
        assertEquals(0, indexOfSegmentForTimeMs(0L, starts, 100L))
    }

    @Test
    fun afterLastDistinctStart_mapsToLastIndex() {
        val starts = listOf(0L, 0L, 0L, 5L)
        assertEquals(3, indexOfSegmentForTimeMs(5L, starts, 100L))
        assertEquals(3, indexOfSegmentForTimeMs(50L, starts, 100L))
    }
}
