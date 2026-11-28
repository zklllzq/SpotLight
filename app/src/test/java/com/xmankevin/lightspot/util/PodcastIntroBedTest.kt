package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.podcast.PodcastIntroNarrationCrossfade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PodcastIntroBedTest {

    @Test
    fun parseWavPcm16Mono_readsSampleRateAndPcm() {
        val wav = buildMinimalWav(sampleRate = 16_000, sampleCount = 4)
        val parsed = PodcastIntroBed.parseWavPcm16Mono(wav)
        assertNotNull(parsed)
        assertEquals(16_000, parsed!!.second)
        assertEquals(8, parsed.first.size)
    }

    @Test
    fun resample_doublesSampleCountWhenUpsamplingTo24k() {
        val pcm = ByteArray(320)
        for (i in 0 until 160) {
            ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).putShort(i * 2, (1000 + i).toShort())
        }
        val out = PodcastIntroBed.resamplePcm16Mono(pcm, 16_000, 24_000)
        assertEquals(480, out.size)
    }

    @Test
    fun applyTailFadeOut_reducesLastSamples() {
        val pcm = ByteArray(200)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        repeat(100) { buf.putShort(1000) }
        val faded = PodcastIntroBed.applyTailFadeOut(pcm, sampleRate = 16_000, fadeMs = 50L)
        val last = ByteBuffer.wrap(faded).order(ByteOrder.LITTLE_ENDIAN).getShort(198).toInt()
        assertTrue(last < 1000)
    }

    @Test
    fun prependIntroPcm_fadesIntroOutThenFadesTtsIn() {
        val fadeMs = 50L
        val intro = pcmFilled(sampleCount = 1_000, sample = 10_000)
        val tts = pcmFilled(sampleCount = 1_000, sample = 8_000)
        val result = PodcastIntroBed.prependIntroPcm(intro, tts, sampleRate = 16_000, fadeMs = fadeMs)
        val fadeBytes = PodcastIntroNarrationCrossfade.fadeByteCount(16_000, intro.size, fadeMs)
        val fadeSamples = fadeBytes / 2
        assertEquals(1_600, fadeBytes)
        assertEquals(intro.size.toLong(), result.preRoundAudioBytes)
        assertEquals(intro.size + tts.size, result.pcm.size)
        assertEquals(10_000, sampleAt(result.pcm, 0))
        assertEquals(0, sampleAt(result.pcm, intro.size / 2 - 1))
        assertEquals(0, sampleAt(result.pcm, intro.size / 2))
        assertEquals(8_000, sampleAt(result.pcm, intro.size / 2 + fadeSamples - 1))
    }

    @Test
    fun mixer_chunkedPush_matchesBatchPrepend() {
        val fadeMs = 50L
        val intro = pcmFilled(sampleCount = 1_000, sample = 10_000)
        val tts = pcmFilled(sampleCount = 1_000, sample = 8_000)
        val batch = PodcastIntroBed.prependIntroPcm(intro, tts, sampleRate = 16_000, fadeMs = fadeMs)
        val mixer = PodcastIntroNarrationCrossfade.Mixer.fromIntro(intro, 16_000, fadeMs)
        val a = mixer.pushTts(tts.copyOfRange(0, 600))
        val b = mixer.pushTts(tts.copyOfRange(600, tts.size))
        val leftover = mixer.finish()
        val streamed = mixer.prefix + a + b + leftover
        assertTrue(leftover.isEmpty())
        assertEquals(batch.pcm.size, streamed.size)
        assertTrue(batch.pcm.contentEquals(streamed))
    }

    @Test
    fun prependIntroPcm_emptyIntro_returnsTtsOnly() {
        val tts = ByteArray(100) { 1 }
        val result = PodcastIntroBed.prependIntroPcm(null, tts, sampleRate = 16_000)
        assertEquals(0L, result.preRoundAudioBytes)
        assertEquals(tts.size, result.pcm.size)
    }

    @Test
    fun typeMapping_usesDistinctRawIds() {
        assertTrue(PodcastIntroBed.rawResIdFor(com.xmankevin.lightspot.data.prefs.PodcastType.ARTICLE) != 0)
        assertTrue(
            PodcastIntroBed.rawResIdFor(com.xmankevin.lightspot.data.prefs.PodcastType.ARTICLE) !=
                PodcastIntroBed.rawResIdFor(com.xmankevin.lightspot.data.prefs.PodcastType.DAILY)
        )
        assertTrue(
            PodcastIntroBed.bgmRawResIdFor(com.xmankevin.lightspot.data.prefs.PodcastType.TOPIC) !=
                PodcastIntroBed.bgmRawResIdFor(com.xmankevin.lightspot.data.prefs.PodcastType.ARTICLE)
        )
    }

    private fun buildMinimalWav(sampleRate: Int, sampleCount: Int): ByteArray {
        val dataSize = sampleCount * 2
        val totalSize = 36 + dataSize
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray())
        buf.putInt(totalSize)
        buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(1)
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray())
        buf.putInt(dataSize)
        repeat(sampleCount) { buf.putShort(1000) }
        return buf.array()
    }

    private fun pcmFilled(sampleCount: Int, sample: Short): ByteArray {
        val buf = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(sampleCount) { buf.putShort(sample) }
        return buf.array()
    }

    private fun sampleAt(pcm: ByteArray, sampleIndex: Int): Int {
        return ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).getShort(sampleIndex * 2).toInt()
    }
}
