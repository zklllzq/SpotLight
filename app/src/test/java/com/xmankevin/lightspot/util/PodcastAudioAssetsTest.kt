package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.sqrt

class PodcastAudioAssetsTest {

    @Test
    fun rawAssets_existWithDistinctHashesAndHeadroom() {
        val names = listOf(
            "podcast_intro_article.wav",
            "podcast_intro_daily.wav",
            "podcast_intro_topic.wav",
            "podcast_bgm_article.wav",
            "podcast_bgm_daily.wav",
            "podcast_bgm_topic.wav",
        )
        val hashes = names.map { name ->
            val file = locateRaw(name)
            assertTrue(file.isFile)
            val bytes = file.readBytes()
            assertTrue(bytes.size > 44)
            val pcm = bytes.copyOfRange(44, bytes.size)
            assertEquals(0, pcm.size % 2)
            val stats = pcmStats(pcm)
            assertTrue(name, stats.peak < 0.92)
            sha256(bytes)
        }
        assertEquals(6, hashes.toSet().size)
        assertNotEquals(hashes[0], hashes[1])
        assertEquals(
            listOf(
                "f65629ea358932e86fed0052660e18538e478639517f03482699df9ccc23111a",
                "c2881d077ca547f4003a02225b74e4a6de462b7ef73412dbf4e750b6f0f9700b",
                "b8d0385d4ed8815d1e48e2c8ea61b57e0ffaaf14dea5ee0dcc034a59d2e0824e",
                "36cc7b30b910c6e52edab45cb0d7bebbdbd68db38509686e42a1cd3e44dcff78",
                "3a9fcd18444e89aabac134c3683ec23c753f63f2c017a7ba4074db52e90a8fdc",
                "943523e82321201168d3c774bdcfe1bfec2043ba42daa839e96047dffebe1d48",
            ),
            hashes,
        )
        assertEquals(14, PodcastIntroBed.ASSET_VERSION)
    }

    @Test
    fun bgmCoversSourceFromEightSecondsToBeforeSilentTail() {
        assertEquals(42.75, wavDurationSeconds("podcast_bgm_article.wav"), 0.01)
        assertEquals(61.00, wavDurationSeconds("podcast_bgm_daily.wav"), 0.01)
        assertEquals(107.75, wavDurationSeconds("podcast_bgm_topic.wav"), 0.01)
    }

    @Test
    fun bgmLoop_firstLastSampleClose() {
        listOf("podcast_bgm_article.wav", "podcast_bgm_daily.wav", "podcast_bgm_topic.wav").forEach { name ->
            val pcm = locateRaw(name).readBytes().let { it.copyOfRange(44, it.size) }
            val first = sampleAt(pcm, 0)
            val last = sampleAt(pcm, pcm.size / 2 - 1)
            val step = abs(sampleAt(pcm, 1) - first).coerceAtLeast(1)
            assertTrue(name, abs(last - first) <= step * 8)
        }
    }

    @Test
    fun mixAtThirtyPercent_doesNotClipAgainstFullScaleSpeech() {
        val bgm = locateRaw("podcast_bgm_article.wav").readBytes().let { it.copyOfRange(44, it.size) }
        val speech = ShortArray(bgm.size / 2) { (0.70 * Short.MAX_VALUE).toInt().toShort() }
        var peak = 0.0
        for (i in speech.indices) {
            val b = sampleAt(bgm, i) / 32768.0
            val s = speech[i] / 32768.0
            val mixed = s + 0.30 * b
            peak = maxOf(peak, abs(mixed))
        }
        assertTrue(peak <= 0.8913) // -1 dBTP ≈ 0.8913
    }

    private fun locateRaw(name: String): File {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(
            File(cwd, "src/main/res/raw/$name"),
            File(cwd, "app/src/main/res/raw/$name"),
        )
        return candidates.first { it.isFile }
    }

    private fun wavDurationSeconds(name: String): Double {
        val pcm = locateRaw(name).readBytes().let { it.copyOfRange(44, it.size) }
        return pcm.size / 2.0 / 16_000.0
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun sampleAt(pcm: ByteArray, index: Int): Int {
        val i = index * 2
        return ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
    }

    private data class Stats(val peak: Double, val rms: Double)

    private fun pcmStats(pcm: ByteArray): Stats {
        var peak = 0.0
        var sumSq = 0.0
        val n = pcm.size / 2
        for (i in 0 until n) {
            val s = sampleAt(pcm, i) / 32768.0
            peak = maxOf(peak, abs(s))
            sumSq += s * s
        }
        return Stats(peak, sqrt(sumSq / n))
    }
}
