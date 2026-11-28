package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackProgressPolicyTest {

    @Test
    fun playing_advancesFromPlayerPosition() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = 12_400L,
            lastKnownPositionMs = 12_000L,
            isEnded = false,
            isCurrentItem = true,
        )
        assertEquals(12_400L, pos)
    }

    @Test
    fun pause_doesNotResetToZeroWhenPlayerUnset() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = PodcastPlaybackProgressPolicy.PlayerTimeUnset,
            lastKnownPositionMs = 18_000L,
            isEnded = false,
            isCurrentItem = true,
        )
        assertEquals(18_000L, pos)
    }

    @Test
    fun timeUnsetDuration_fallsBackToKnownLength() {
        val (ms, unknown) = PodcastPlaybackProgressPolicy.resolveDurationMs(
            playerDurationMs = PodcastPlaybackProgressPolicy.PlayerTimeUnset,
            fallbackDurationMs = 90_000L,
        )
        assertEquals(90_000L, ms)
        assertTrue(unknown)
    }

    @Test
    fun switch_publishesNewIdAndStartTogether() {
        val next = PodcastPlaybackProgressPolicy.nextProgressAfterSwitch(
            newPodcastId = "b",
            startPositionMs = 5_000L,
            durationMs = 60_000L,
            durationUnknown = false,
            nextRevision = 3L,
        )
        assertEquals("b", next.podcastId)
        assertEquals(5_000L, next.positionMs)
        assertEquals(3L, next.revision)
    }

    @Test
    fun nonCurrentItem_isAlwaysZero() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = 9_000L,
            lastKnownPositionMs = 9_000L,
            isEnded = false,
            isCurrentItem = false,
        )
        assertEquals(0L, pos)
    }

    @Test
    fun playerZero_doesNotClobberResumeLastKnown() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = 0L,
            lastKnownPositionMs = 8_000L,
            isEnded = false,
            isCurrentItem = true,
        )
        assertEquals(8_000L, pos)
    }

    @Test
    fun playerZero_withZeroLastKnown_staysAtStart() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = 0L,
            lastKnownPositionMs = 0L,
            isEnded = false,
            isCurrentItem = true,
        )
        assertEquals(0L, pos)
    }

    @Test
    fun ended_zerosEvenIfLastKnown() {
        val pos = PodcastPlaybackProgressPolicy.resolvePositionMs(
            playerPositionMs = 0L,
            lastKnownPositionMs = 8_000L,
            isEnded = true,
            isCurrentItem = true,
        )
        assertEquals(0L, pos)
    }
}
