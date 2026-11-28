package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sqrt

class PodcastIntroNarrationCrossfadeTest {

    @Test
    fun fadeInGain_equalPowerEndpointsAndMidpoint() {
        assertEquals(0f, PodcastIntroNarrationCrossfade.fadeInGain(0L), 0.0001f)
        assertEquals(1f, PodcastIntroNarrationCrossfade.fadeInGain(1_200L), 0.0001f)
        assertEquals((sqrt(2.0) / 2.0).toFloat(), PodcastIntroNarrationCrossfade.fadeInGain(600L), 0.0001f)
    }

    @Test
    fun fadeOutGain_mirrorsFadeIn() {
        assertEquals(1f, PodcastIntroNarrationCrossfade.fadeOutGain(0L), 0.0001f)
        assertEquals(0f, PodcastIntroNarrationCrossfade.fadeOutGain(1_200L), 0.0001f)
        assertEquals((sqrt(2.0) / 2.0).toFloat(), PodcastIntroNarrationCrossfade.fadeOutGain(600L), 0.0001f)
    }

    @Test
    fun fadeByteCount_isEvenAndCappedByPcm() {
        assertEquals(38_400, PodcastIntroNarrationCrossfade.fadeByteCount(16_000, 256_000))
        assertEquals(320, PodcastIntroNarrationCrossfade.fadeByteCount(16_000, 320))
        assertEquals(0, PodcastIntroNarrationCrossfade.fadeByteCount(16_000, 0))
    }

    @Test
    fun applyEqualPowerFadeOut_endsAtSilence() {
        val pcm = ByteArray(4_000)
        java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            repeat(2_000) { putShort(10_000) }
        }
        val faded = PodcastIntroNarrationCrossfade.applyEqualPowerFadeOut(pcm, 16_000, fadeMs = 50L)
        val last = java.nio.ByteBuffer.wrap(faded).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .getShort(faded.size - 2).toInt()
        assertEquals(0, last)
        val first = java.nio.ByteBuffer.wrap(faded).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .getShort(0).toInt()
        assertEquals(10_000, first)
    }
}
