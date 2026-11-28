package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.prefs.PodcastSynthesisOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastBgmEligibilityTest {

    @Test
    fun only14807SystemTtsWithNarration_enablesBgm() {
        assertTrue(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(14807, PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE, 1L)
        )
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(14806, PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE, 1L)
        )
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(14807, PodcastSynthesisOrigin.VOLC_CLOUD_SINGLE, 1L)
        )
        assertFalse(
            PodcastAudioOriginPolicy.isDynamicBgmEligible(14807, PodcastSynthesisOrigin.ANDROID_SYSTEM_TTS_ON_DEVICE, null)
        )
    }

    @Test
    fun missingResource_policySilencesWithoutBlockingVocals() {
        val snap = PodcastBgmTimelinePolicy.resolve(
            eligible = true,
            mainPlaying = true,
            mainPositionMs = 8_000L,
            narrationStartMs = 4_000L,
            bgmDurationMs = 8_000L,
            wallElapsedInNarrationMs = 4_000L,
            seekSnap = false,
            mainVolume = 1f,
            ratioPercent = 15,
            bgmResourceAvailable = false,
        )
        assertFalse(snap.playBgm)
        assertEquals(0f, snap.volume, 0.001f)
    }
}
