package com.xmankevin.lightspot.data.podcast

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 片头先减弱结束，再接入 TTS+BGM（顺序衔接，不重叠混合）。
 *
 * - PCM：片头尾 × cos(π/2·t) 收到静音，再拼接 TTS 头 × sin(π/2·t) 淡入。
 * - 动态 BGM（独立叠加轨）：片头结束前 [PodcastBgmTimelinePolicy.FADE_MS] 起等功率渐响，片尾同样时长渐隐。
 * - [preRoundAudioBytes] / [narrationStartMs] 对齐片头结束、人声开始。
 */
object PodcastIntroNarrationCrossfade {
    const val DURATION_MS = 1_200L

    fun fadeByteCount(
        sampleRate: Int,
        pcmBytes: Int,
        fadeMs: Long = DURATION_MS,
    ): Int {
        if (sampleRate <= 0 || pcmBytes < 2 || fadeMs <= 0L) return 0
        val evenPcm = pcmBytes and 1.inv()
        val fadeSamples = (sampleRate.toLong() * fadeMs / 1_000L).toInt().coerceAtLeast(1)
        val fadeBytes = (fadeSamples * 2).coerceAtMost(evenPcm)
        return fadeBytes and 1.inv()
    }

    fun overlapByteCount(
        sampleRate: Int,
        introBytes: Int,
        fadeMs: Long = DURATION_MS,
    ): Int = fadeByteCount(sampleRate, introBytes, fadeMs)

    fun fadeInGain(elapsedMs: Long, fadeMs: Long = DURATION_MS): Float {
        if (fadeMs <= 0L) return 1f
        val t = (elapsedMs.toDouble() / fadeMs.toDouble()).coerceIn(0.0, 1.0)
        return sin(PI / 2.0 * t).toFloat()
    }

    fun fadeOutGain(elapsedInFadeMs: Long, fadeMs: Long = DURATION_MS): Float {
        if (fadeMs <= 0L) return 0f
        val t = (elapsedInFadeMs.toDouble() / fadeMs.toDouble()).coerceIn(0.0, 1.0)
        return cos(PI / 2.0 * t).toFloat()
    }

    fun applyEqualPowerFadeOut(
        pcm: ByteArray,
        sampleRate: Int,
        fadeMs: Long = DURATION_MS,
    ): ByteArray {
        val fadeBytes = fadeByteCount(sampleRate, pcm.size, fadeMs)
        if (fadeBytes < 2) return pcm.copyOf()
        val out = pcm.copyOf()
        val fadeSamples = fadeBytes / 2
        val startSample = out.size / 2 - fadeSamples
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val denom = (fadeSamples - 1).coerceAtLeast(1)
        for (i in 0 until fadeSamples) {
            val t = i.toDouble() / denom.toDouble()
            val gain = cos(PI / 2.0 * t)
            val index = (startSample + i) * 2
            buf.position(index)
            val sample = buf.short.toInt()
            buf.position(index)
            buf.putShort(
                (sample * gain).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort(),
            )
        }
        return out
    }

    class Mixer internal constructor(
        val prefix: ByteArray,
        private val fadeInSampleCount: Int,
    ) {
        val preRoundAudioBytes: Long get() = prefix.size.toLong()
        private var fadeInCursor = 0

        @Synchronized
        fun pushTts(chunk: ByteArray): ByteArray {
            val evenChunk = chunk.size and 1.inv()
            if (evenChunk <= 0) return ByteArray(0)
            if (fadeInCursor >= fadeInSampleCount) {
                return if (evenChunk == chunk.size) chunk else chunk.copyOf(evenChunk)
            }
            val out = chunk.copyOf(evenChunk)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            val samples = evenChunk / 2
            val denom = (fadeInSampleCount - 1).coerceAtLeast(1)
            for (i in 0 until samples) {
                if (fadeInCursor >= fadeInSampleCount) break
                val t = fadeInCursor.toDouble() / denom.toDouble()
                val gain = sin(PI / 2.0 * t)
                buf.position(i * 2)
                val sample = buf.short.toInt()
                buf.position(i * 2)
                buf.putShort(
                    (sample * gain).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort(),
                )
                fadeInCursor++
            }
            return out
        }

        @Synchronized
        fun finish(): ByteArray = ByteArray(0)

        companion object {
            fun fromIntro(
                intro: ByteArray,
                sampleRate: Int,
                fadeMs: Long = DURATION_MS,
            ): Mixer {
                if (intro.size < 2) {
                    return Mixer(ByteArray(0), 0)
                }
                val faded = applyEqualPowerFadeOut(intro, sampleRate, fadeMs)
                val fadeSamples = (fadeByteCount(sampleRate, intro.size, fadeMs) / 2).coerceAtLeast(1)
                return Mixer(faded, fadeSamples)
            }
        }
    }
}
