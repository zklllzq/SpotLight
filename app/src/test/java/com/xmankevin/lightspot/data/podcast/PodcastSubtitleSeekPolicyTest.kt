package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastSubtitleSeekPolicyTest {

    @Test
    fun playing_sameItem_seeksWithoutReload_keepsPlaying() {
        val plan = PodcastSubtitleSeekPolicy.plan(
            connected = true,
            currentPodcastId = "a",
            hasMedia = true,
            request = SeekAndMaybePlayRequest(1L, "a", 12_000L, wantPlaying = true),
        )
        assertFalse(plan.loadMedia)
        assertTrue(plan.wantPlaying)
        assertEquals(12_000L, plan.seekPositionMs)
        assertFalse(plan.queuedWhileDisconnected)
    }

    @Test
    fun paused_sameItem_seeksWithoutForcingPlay() {
        val plan = PodcastSubtitleSeekPolicy.plan(
            connected = true,
            currentPodcastId = "a",
            hasMedia = true,
            request = SeekAndMaybePlayRequest(2L, "a", 3_000L, wantPlaying = false),
        )
        assertFalse(plan.loadMedia)
        assertFalse(plan.wantPlaying)
    }

    @Test
    fun disconnected_queuesLastSeek() {
        val first = SeekAndMaybePlayRequest(1L, "a", 1_000L, wantPlaying = true)
        val second = SeekAndMaybePlayRequest(2L, "a", 8_000L, wantPlaying = false)
        val queued = PodcastSubtitleSeekPolicy.coalesceDisconnectedSeekLast(first, second)
        assertEquals(8_000L, queued.positionMs)
        assertFalse(queued.wantPlaying)
        val plan = PodcastSubtitleSeekPolicy.plan(
            connected = false,
            currentPodcastId = null,
            hasMedia = false,
            request = queued,
        )
        assertTrue(plan.queuedWhileDisconnected)
        assertTrue(plan.loadMedia)
    }
}
