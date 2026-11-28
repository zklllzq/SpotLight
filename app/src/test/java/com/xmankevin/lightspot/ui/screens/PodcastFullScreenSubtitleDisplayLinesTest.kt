package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFullScreenSubtitleDisplayLinesTest {

    @Test
    fun doubleNewline_splitsIntoSeparateLinesWithSameStart() {
        val lines = buildSubtitleDisplayLines(
            segments = listOf("A\n\nB"),
            segmentStartMs = listOf(0L),
            totalMs = 60_000L,
            roundsAligned = null,
            roundStartGlobalBytes = listOf(0L),
            totalAudioBytes = 100L,
        )
        assertEquals(2, lines.size)
        assertEquals("A", lines[0].text)
        assertEquals("B", lines[1].text)
        assertEquals(0L, lines[0].startMs)
        assertEquals(0L, lines[1].startMs)
        assertEquals(0L, lines[0].seekMs)
        assertEquals(30_000L, lines[1].seekMs)
        assertEquals(0, lines[0].sourceSegmentIndex)
        assertEquals(0, lines[1].sourceSegmentIndex)
        assertTrue(lines[0].showSpeakerLabel)
        assertFalse(lines[1].showSpeakerLabel)
    }

    @Test
    fun subChunkByteOffsets_mapSeekMsFromGlobalBytes() {
        val rounds = listOf(
            PodcastRoundInfo(
                roundId = "0",
                speaker = "x",
                text = "A\n\nB",
                audioByteSize = 100L,
                subChunkByteOffsetsFromRoundStart = listOf(0L, 40L),
            ),
        )
        val lines = buildSubtitleDisplayLines(
            segments = listOf("A\n\nB"),
            segmentStartMs = listOf(0L),
            totalMs = 60_000L,
            roundsAligned = rounds,
            roundStartGlobalBytes = listOf(0L),
            totalAudioBytes = 100L,
        )
        assertEquals(2, lines.size)
        assertEquals(0L, lines[0].seekMs)
        assertEquals(24_000L, lines[1].seekMs)
    }

    @Test
    fun singleChunk_unchanged() {
        val lines = buildSubtitleDisplayLines(
            segments = listOf("仅一段"),
            segmentStartMs = listOf(10L),
            totalMs = 120_000L,
            roundsAligned = null,
            roundStartGlobalBytes = listOf(0L),
            totalAudioBytes = 1L,
        )
        assertEquals(1, lines.size)
        assertEquals("仅一段", lines[0].text)
        assertEquals(10L, lines[0].startMs)
        assertEquals(10L, lines[0].seekMs)
        assertTrue(lines[0].showSpeakerLabel)
    }

    @Test
    fun computeNonEmptyRoundStartGlobalBytes_skipsEmptyText() {
        val bytes = computeNonEmptyRoundStartGlobalBytes(
            listOf(
                PodcastRoundInfo("1", "a", "", 10L),
                PodcastRoundInfo("2", "b", "hi", 20L),
            ),
            preRoundAudioBytes = 5L,
        )
        assertEquals(listOf(15L), bytes)
    }
}
