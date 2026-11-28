package com.xmankevin.lightspot.data.podcast

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.podcast.PodcastIntroNarrationCrossfade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PodcastIntroBedRawResourceTest {

    @Test
    fun prependToPcm_loadsBundledRawAt16k() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val introOnly = PodcastIntroBed.prependToPcm(ctx, ByteArray(0), ttsSampleRate = 16_000)
        assertTrue(introOnly.pcm.size > 0)
        assertEquals(introOnly.pcm.size.toLong(), introOnly.preRoundAudioBytes)
        val fadeBytes = PodcastIntroNarrationCrossfade.fadeByteCount(16_000, introOnly.pcm.size)
        assertTrue(introOnly.pcm.size > fadeBytes)

        val tts = ByteArray(100) { 1 }
        val result = PodcastIntroBed.prependToPcm(ctx, tts, ttsSampleRate = 16_000)
        assertEquals(introOnly.preRoundAudioBytes, result.preRoundAudioBytes)
        assertEquals(introOnly.pcm.size + tts.size, result.pcm.size)
    }

    @Test
    fun prependToPcm_resamplesBundledRawTo24k() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val introOnly = PodcastIntroBed.prependToPcm(ctx, ByteArray(0), ttsSampleRate = 24_000)
        assertEquals(introOnly.pcm.size.toLong(), introOnly.preRoundAudioBytes)

        val tts = ByteArray(64) { 3 }
        val result = PodcastIntroBed.prependToPcm(ctx, tts, ttsSampleRate = 24_000)
        assertEquals(introOnly.preRoundAudioBytes, result.preRoundAudioBytes)
        assertEquals(introOnly.pcm.size + tts.size, result.pcm.size)
    }
}
