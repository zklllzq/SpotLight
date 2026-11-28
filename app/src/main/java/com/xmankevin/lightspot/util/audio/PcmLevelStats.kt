package com.xmankevin.lightspot.util.audio
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 16-bit LE 单声道 PCM 电平统计（与 [com.xmankevin.lightspot.data.podcast.generation.PodcastService] 中 log 口径一致）。
 */
data class PcmLevelStats(
    val frames: Int,
    val maxAbs: Int,
    val rms: Double,
    val maxAbsSecondHalf: Int,
) {
    /** 峰值(归一化) / RMS，过大表示波形稀疏、仅零星脉冲（立体声误当单声道等）。正常语音常见约 5～25。 */
    val crestApprox: Double
        get() {
            val denom = rms * 32768.0
            return if (denom <= 1e-12) Double.POSITIVE_INFINITY else maxAbs / denom
        }
}

fun computePcmLevelStats(pcm: ByteArray): PcmLevelStats? {
    if (pcm.size < 2) return null
    val n = pcm.size / 2
    if (n <= 0) return null
    var maxAbs = 0
    var sumSq = 0.0
    for (idx in 0 until n) {
        val o = idx * 2
        val lower = pcm[o].toInt() and 0xFF
        val upper = pcm[o + 1].toInt() and 0xFF
        val sample = (lower or (upper shl 8)).toShort().toInt()
        val a = abs(sample)
        if (a > maxAbs) maxAbs = a
        val f = sample / 32768.0
        sumSq += f * f
    }
    val rms = sqrt(sumSq / n)
    val half = n / 2
    var maxAbsSecondHalf = 0
    for (idx in half until n) {
        val o = idx * 2
        if (o + 1 >= pcm.size) break
        val lower = pcm[o].toInt() and 0xFF
        val upper = pcm[o + 1].toInt() and 0xFF
        val sample = (lower or (upper shl 8)).toShort().toInt()
        val a = abs(sample)
        if (a > maxAbsSecondHalf) maxAbsSecondHalf = a
    }
    return PcmLevelStats(frames = n, maxAbs = maxAbs, rms = rms, maxAbsSecondHalf = maxAbsSecondHalf)
}

/**
 * 端侧播客/双人 TTS 在合成后写入 [record]，自动化测试用 [take] 读取并清空，避免持久化。
 */
object PodcastOnDevicePcmDiagnostics {
    private val ref = AtomicReference<PcmLevelStats?>(null)

    fun record(stats: PcmLevelStats) {
        ref.set(stats)
    }

    fun take(): PcmLevelStats? = ref.getAndSet(null)
}
