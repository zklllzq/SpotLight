package com.xmankevin.lightspot.native

/**
 * TTS 合成结果：16-bit LE 单声道 PCM 与采样率（Hz）。
 * 播客端侧走 [SystemTtsService]，云端为 mp3 经解码后的 PCM 等。
 */
data class TtsAudioResult(
    val pcm: ByteArray,
    val sampleRate: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as TtsAudioResult
        if (sampleRate != other.sampleRate) return false
        if (!pcm.contentEquals(other.pcm)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = sampleRate
        result = 31 * result + pcm.contentHashCode()
        return result
    }
}
