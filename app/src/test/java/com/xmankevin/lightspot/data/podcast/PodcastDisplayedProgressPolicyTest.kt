package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastDisplayedProgressPolicyTest {

    @Test
    fun nonCurrent_zerosDisplayAndHeld() {
        val (display, held) = PodcastDisplayedProgressPolicy.resolveDisplayedAndHeldMs(
            isCurrentPodcast = false,
            entryId = "b",
            livePodcastId = "a",
            livePositionMs = 8_000L,
            heldMs = 8_000L,
        )
        assertEquals(0L, display)
        assertEquals(0L, held)
    }

    @Test
    fun currentMatched_followsLive() {
        val (display, held) = PodcastDisplayedProgressPolicy.resolveDisplayedAndHeldMs(
            isCurrentPodcast = true,
            entryId = "b",
            livePodcastId = "b",
            livePositionMs = 12_000L,
            heldMs = 0L,
        )
        assertEquals(12_000L, display)
        assertEquals(12_000L, held)
    }

    @Test
    fun currentIdMismatch_keepsHeldInsteadOfZero() {
        val (display, held) = PodcastDisplayedProgressPolicy.resolveDisplayedAndHeldMs(
            isCurrentPodcast = true,
            entryId = "b",
            livePodcastId = "a",
            livePositionMs = 90_000L,
            heldMs = 12_000L,
        )
        assertEquals(12_000L, display)
        assertEquals(12_000L, held)
    }
}
