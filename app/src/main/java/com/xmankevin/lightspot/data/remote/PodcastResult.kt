package com.xmankevin.lightspot.data.remote

/**
 * 单轮播客元数据：来自事件 360 PodcastRoundStart 的 response_meta_json。
 * @param audioByteSize 该轮 361 事件累计音频字节数，用于全屏按字节比例计算段起始时间。
 */
data class PodcastRound(
    val roundId: String,
    val speaker: String,
    val text: String,
    val audioByteSize: Long = 0L,
    val charEndTimesMs: List<Long>? = null,
)

/**
 * 播客合成结果：音频字节与按轮次顺序的字幕文本（引擎实际朗读内容）。
 * @param preRoundAudioBytes 首段对话前的音频字节（如 head music），用于时间轴偏移。
 */
data class PodcastResult(val audioBytes: ByteArray, val rounds: List<PodcastRound>, val preRoundAudioBytes: Long = 0L) {
    val script: String get() = rounds.joinToString("\n") { it.text.trim() }.trim()
    override fun equals(other: Any?) = other is PodcastResult && audioBytes.contentEquals(other.audioBytes) && rounds == other.rounds && preRoundAudioBytes == other.preRoundAudioBytes
    override fun hashCode() = 31 * (31 * audioBytes.contentHashCode() + rounds.hashCode()) + preRoundAudioBytes.hashCode()
}
