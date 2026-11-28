package com.xmankevin.lightspot.data.podcast

/**
 * 当前条目进度条展示：非当前归零；切曲后 Store 的 id 尚未对齐时保持上一帧，禁止闪 0。
 */
object PodcastDisplayedProgressPolicy {
    fun resolveDisplayedAndHeldMs(
        isCurrentPodcast: Boolean,
        entryId: String,
        livePodcastId: String?,
        livePositionMs: Long,
        heldMs: Long,
    ): Pair<Long, Long> {
        if (!isCurrentPodcast) return 0L to 0L
        if (livePodcastId == entryId) return livePositionMs to livePositionMs
        return heldMs to heldMs
    }
}
