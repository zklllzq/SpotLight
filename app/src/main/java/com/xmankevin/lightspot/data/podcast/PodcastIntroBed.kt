package com.xmankevin.lightspot.data.podcast

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.podcast.PodcastIntroNarrationCrossfade
import com.xmankevin.lightspot.data.prefs.PodcastType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * 播客片头 bed：按 [PodcastType] 读取 raw intro WAV（16 kHz mono PCM），必要时重采样到 TTS 采样率，
 * 与 TTS 顺序衔接：片头尾等功率减弱到静音后再接人声淡入，并返回 [preRoundAudioBytes]
 *（片头结束、人声/BGM 起点）供字幕 / BGM 时间轴对齐。
 *
 * 排查 prepend 是否生效：`adb logcat -s PodcastIntroBed`
 */
object PodcastIntroBed {
    private const val TAG = "PodcastIntroBed"
    const val SOURCE_SAMPLE_RATE_HZ = 16_000
    const val ASSET_VERSION = 14
    const val INTRO_NARRATION_CROSSFADE_MS = PodcastIntroNarrationCrossfade.DURATION_MS

    data class PrependResult(
        val pcm: ByteArray,
        val preRoundAudioBytes: Long,
    )

    /** 加载片头并构造顺序衔接器；供流式 M4A 与整段 prepend 共用。 */
    fun introNarrationMixer(
        context: Context,
        ttsSampleRate: Int,
        type: PodcastType = PodcastType.ARTICLE,
    ): PodcastIntroNarrationCrossfade.Mixer {
        val intro = loadIntroPcmResampled(context, ttsSampleRate, type) ?: ByteArray(0)
        return PodcastIntroNarrationCrossfade.Mixer.fromIntro(intro, ttsSampleRate)
    }

    fun prependToPcm(
        context: Context,
        ttsPcm: ByteArray,
        ttsSampleRate: Int,
        type: PodcastType = PodcastType.ARTICLE,
    ): PrependResult {
        logI("prependToPcm start: ttsBytes=${ttsPcm.size}, sampleRate=$ttsSampleRate, type=$type")
        val intro = loadIntroPcmResampled(context, ttsSampleRate, type)
        val result = prependIntroPcm(intro, ttsPcm, ttsSampleRate)
        if (result.preRoundAudioBytes > 0L) {
            logI(
                "prependToPcm ok: preRoundBytes=${result.preRoundAudioBytes}, " +
                    "ttsBytes=${ttsPcm.size}, totalBytes=${result.pcm.size}, sampleRate=$ttsSampleRate",
            )
        } else {
            logI("prependToPcm skipped: intro unavailable or empty, ttsBytes=${ttsPcm.size}")
        }
        return result
    }

    internal fun prependIntroPcm(
        introPcm: ByteArray?,
        ttsPcm: ByteArray,
        sampleRate: Int,
        fadeMs: Long = INTRO_NARRATION_CROSSFADE_MS,
    ): PrependResult {
        if (introPcm == null || introPcm.isEmpty()) {
            return PrependResult(ttsPcm, 0L)
        }
        val mixer = PodcastIntroNarrationCrossfade.Mixer.fromIntro(introPcm, sampleRate, fadeMs)
        val mixed = mixer.pushTts(ttsPcm)
        val leftover = mixer.finish()
        val pcm = ByteArray(mixer.prefix.size + mixed.size + leftover.size)
        mixer.prefix.copyInto(pcm)
        mixed.copyInto(pcm, mixer.prefix.size)
        leftover.copyInto(pcm, mixer.prefix.size + mixed.size)
        logI(
            "prependIntroPcm sequential: preRoundBytes=${mixer.preRoundAudioBytes}, ttsBytes=${ttsPcm.size}, " +
                "totalBytes=${pcm.size}, sampleRate=$sampleRate, fadeMs=$fadeMs",
        )
        return PrependResult(pcm, mixer.preRoundAudioBytes)
    }

    internal fun parseWavPcm16Mono(wavBytes: ByteArray): Pair<ByteArray, Int>? {
        if (wavBytes.size < 44) return null
        val buffer = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = ByteArray(4).also { buffer.get(it) }
        if (String(riff) != "RIFF") return null
        buffer.int
        val wave = ByteArray(4).also { buffer.get(it) }
        if (String(wave) != "WAVE") return null
        var sampleRate = SOURCE_SAMPLE_RATE_HZ
        var dataOffset = 44
        var pos = 12
        while (pos < wavBytes.size - 8) {
            buffer.position(pos)
            val chunkId = ByteArray(4).also { buffer.get(it) }
            val chunkSize = buffer.int
            when (String(chunkId)) {
                "fmt " -> {
                    buffer.short
                    buffer.short
                    sampleRate = buffer.int
                }
                "data" -> {
                    dataOffset = pos + 8
                    break
                }
            }
            pos += 8 + chunkSize
        }
        if (dataOffset >= wavBytes.size) return null
        val pcm = wavBytes.copyOfRange(dataOffset, wavBytes.size)
        if (pcm.isEmpty() || pcm.size % 2 != 0) return null
        return pcm to sampleRate
    }

    internal fun resamplePcm16Mono(pcm: ByteArray, fromRate: Int, toRate: Int): ByteArray {
        if (fromRate == toRate || pcm.size < 2) return pcm
        val inSamples = pcm.size / 2
        val outSamples = (inSamples.toLong() * toRate / fromRate).toInt().coerceAtLeast(1)
        val inBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteArray(outSamples * 2)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outSamples) {
            val srcPos = i.toDouble() * fromRate / toRate
            val idx = srcPos.toInt().coerceIn(0, inSamples - 1)
            val frac = (srcPos - idx).coerceIn(0.0, 1.0)
            inBuf.position(idx * 2)
            val s0 = inBuf.short.toInt()
            val s1 = if (idx + 1 < inSamples) {
                inBuf.position((idx + 1) * 2)
                inBuf.short.toInt()
            } else {
                s0
            }
            val sample = (s0 + (s1 - s0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            outBuf.putShort(sample.toShort())
        }
        return out
    }

    internal fun applyTailFadeOut(pcm: ByteArray, sampleRate: Int, fadeMs: Long): ByteArray {
        if (pcm.size < 2 || fadeMs <= 0L) return pcm
        val out = pcm.copyOf()
        val fadeSamples = (sampleRate.toLong() * fadeMs / 1000L).toInt().coerceAtLeast(1)
        val sampleCount = out.size / 2
        val fadeCount = fadeSamples.coerceAtMost(sampleCount)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until fadeCount) {
            val sampleIndex = sampleCount - fadeCount + i
            buf.position(sampleIndex * 2)
            val s = buf.short.toInt()
            val gain = 1f - i.toFloat() / fadeCount
            buf.position(sampleIndex * 2)
            buf.putShort((s * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        return out
    }

    fun rawResIdFor(type: PodcastType): Int = when (type) {
        PodcastType.ARTICLE -> R.raw.podcast_intro_article
        PodcastType.DAILY -> R.raw.podcast_intro_daily
        PodcastType.TOPIC -> R.raw.podcast_intro_topic
    }

    fun bgmRawResIdFor(type: PodcastType): Int = when (type) {
        PodcastType.ARTICLE -> R.raw.podcast_bgm_article
        PodcastType.DAILY -> R.raw.podcast_bgm_daily
        PodcastType.TOPIC -> R.raw.podcast_bgm_topic
    }

    private fun loadIntroPcmResampled(context: Context, targetSampleRate: Int, type: PodcastType): ByteArray? {
        val ids = listOf(rawResIdFor(type), R.raw.podcast_intro_bed).distinct()
        for (resId in ids) {
            val loaded = loadIntroPcmResampled(context, targetSampleRate, resId)
            if (loaded != null && loaded.isNotEmpty()) return loaded
        }
        return null
    }

    private fun loadIntroPcmResampled(context: Context, targetSampleRate: Int, resId: Int): ByteArray? {
        return runCatching {
            context.resources.openRawResource(resId).use { stream ->
                val wav = stream.readBytes()
                val parsed = parseWavPcm16Mono(wav)
                if (parsed == null) {
                    logW("intro load failed: wav parse error, wavBytes=${wav.size}")
                    return@runCatching null
                }
                val (pcm, srcRate) = parsed
                val resampled = resamplePcm16Mono(pcm, srcRate, targetSampleRate)
                logI(
                    "intro loaded: wavBytes=${wav.size}, pcmBytes=${pcm.size}, srcRate=$srcRate, " +
                        "targetRate=$targetSampleRate, outBytes=${resampled.size}, " +
                        "resampled=${srcRate != targetSampleRate}",
                )
                resampled
            }
        }.onFailure { e ->
            logW("intro load failed: ${e.message}", e)
        }.getOrNull()
    }

    private fun logI(message: String) {
        runCatching { Log.i(TAG, message) }
    }

    private fun logW(message: String, throwable: Throwable? = null) {
        runCatching {
            if (throwable != null) Log.w(TAG, message, throwable) else Log.w(TAG, message)
        }
    }
}
