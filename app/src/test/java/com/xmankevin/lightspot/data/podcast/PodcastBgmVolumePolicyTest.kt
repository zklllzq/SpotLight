package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastBgmVolumePolicyTest {

    @Test
    fun ratioZero_isSilent_vocalsStayFull() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 5_000L,
            narrationStartMs = 0L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 5_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 0,
            bgmResourceAvailable = true,
        )
        assertEquals(0f, snap.volume, 0.0f)
        assertEquals(false, snap.playBgm)
    }

    @Test
    fun ratioClampedToThirty() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 5_000L,
            narrationStartMs = 0L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 5_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 80,
            bgmResourceAvailable = true,
        )
        assertEquals(0.30f, snap.volume, 0.001f)
    }
}
