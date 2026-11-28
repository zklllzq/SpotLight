package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFullScreenSubtitleTapAnchorTest {

    private fun line(
        startMs: Long,
        seekMs: Long,
        index: Int,
    ) = SubtitleDisplayLine(
        startMs = startMs,
        seekMs = seekMs,
        text = "line$index",
        sourceSegmentIndex = index,
        showSpeakerLabel = index == 0,
    )

    @Test
    fun `playing advances to next line should release tap anchor`() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 0L, seekMs = 500L, index = 0),
            line(startMs = 1000L, seekMs = 1000L, index = 1),
        )
        assertTrue(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 0,
                currentSegmentIndex = 1,
                isPlaying = true,
                displayCurrentMs = 520L,
                subtitleLines = lines,
                totalMs = 5000L,
            ),
        )
    }

    @Test
    fun `playing still on tapped line should keep anchor`() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 1000L, seekMs = 1000L, index = 1),
        )
        assertFalse(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 0,
                currentSegmentIndex = 0,
                isPlaying = true,
                displayCurrentMs = 400L,
                subtitleLines = lines,
                totalMs = 5000L,
            ),
        )
    }

    @Test
    fun `paused within same logical segment keeps tap anchor`() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 0L, seekMs = 500L, index = 0),
        )
        assertFalse(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 0,
                currentSegmentIndex = 1,
                isPlaying = false,
                displayCurrentMs = 520L,
                subtitleLines = lines,
                totalMs = 5000L,
            ),
        )
    }

    @Test
    fun `leaves logical segment releases tap anchor even when paused`() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 1000L, seekMs = 1000L, index = 1),
        )
        assertTrue(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 0,
                currentSegmentIndex = 0,
                isPlaying = false,
                displayCurrentMs = 1500L,
                subtitleLines = lines,
                totalMs = 5000L,
            ),
        )
    }

    @Test
    fun playingBeforeTappedLineSeekKeepsAnchor() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 0L, seekMs = 1_000L, index = 0),
        )
        assertFalse(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 1,
                currentSegmentIndex = 0,
                isPlaying = true,
                displayCurrentMs = 400L,
                subtitleLines = lines,
                totalMs = 5_000L,
                seekLanded = true,
            ),
        )
    }

    @Test
    fun seekNotLandedKeepsTapAnchor() {
        val lines = listOf(
            line(startMs = 0L, seekMs = 0L, index = 0),
            line(startMs = 1000L, seekMs = 1000L, index = 1),
        )
        assertFalse(
            shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = 1,
                currentSegmentIndex = 0,
                isPlaying = true,
                displayCurrentMs = 400L,
                subtitleLines = lines,
                totalMs = 5000L,
                seekLanded = false,
            ),
        )
    }
}
