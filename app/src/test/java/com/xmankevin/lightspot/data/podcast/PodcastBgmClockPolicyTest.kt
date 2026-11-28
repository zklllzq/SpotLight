package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastBgmClockPolicyTest {

    @Test
    fun pause_freezesElapsedAcrossLaterWallTime() {
        val playing = PodcastBgmClockPolicy.step(
            clock = PodcastBgmClockPolicy.idle(),
            mainPlaying = true,
            inNarration = true,
            seekSnap = true,
            nowElapsedMs = 1_000L,
            mainNarrationElapsedMs = 400L,
        )
        assertEquals(400L, playing.second)

        val later = PodcastBgmClockPolicy.step(
            clock = playing.first,
            mainPlaying = true,
            inNarration = true,
            seekSnap = false,
            nowElapsedMs = 1_600L,
            mainNarrationElapsedMs = 999L,
        )
        assertEquals(1_000L, later.second)

        val paused = PodcastBgmClockPolicy.step(
            clock = later.first,
            mainPlaying = false,
            inNarration = true,
            seekSnap = false,
            nowElapsedMs = 1_600L,
            mainNarrationElapsedMs = 999L,
        )
        assertEquals(1_000L, paused.second)

        val stillPaused = PodcastBgmClockPolicy.step(
            clock = paused.first,
            mainPlaying = false,
            inNarration = true,
            seekSnap = false,
            nowElapsedMs = 9_000L,
            mainNarrationElapsedMs = 999L,
        )
        assertEquals(1_000L, stillPaused.second)

        val resumed = PodcastBgmClockPolicy.step(
            clock = stillPaused.first,
            mainPlaying = true,
            inNarration = true,
            seekSnap = false,
            nowElapsedMs = 9_100L,
            mainNarrationElapsedMs = 999L,
        )
        assertEquals(1_000L, resumed.second)
    }

    @Test
    fun seekWhilePaused_snapsFrozenElapsed() {
        val paused = PodcastBgmClockPolicy.step(
            clock = PodcastBgmClock(pausedElapsedMs = 2_000L),
            mainPlaying = false,
            inNarration = true,
            seekSnap = true,
            nowElapsedMs = 8_000L,
            mainNarrationElapsedMs = 250L,
        )
        assertEquals(250L, paused.second)
        assertEquals(250L, paused.first.pausedElapsedMs)
    }

    @Test
    fun leavingNarration_resetsClock() {
        val idle = PodcastBgmClockPolicy.step(
            clock = PodcastBgmClock(wallStartElapsedMs = 10L, pausedElapsedMs = -1L),
            mainPlaying = true,
            inNarration = false,
            seekSnap = false,
            nowElapsedMs = 50L,
            mainNarrationElapsedMs = 0L,
        )
        assertEquals(PodcastBgmClockPolicy.idle(), idle.first)
        assertEquals(0L, idle.second)
    }
}
