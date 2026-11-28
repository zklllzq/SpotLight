package com.xmankevin.lightspot.data.podcast

data class SeekAndMaybePlayRequest(
    val commandId: Long,
    val podcastId: String,
    val positionMs: Long,
    val wantPlaying: Boolean,
)

data class SeekAndMaybePlayPlan(
    val loadMedia: Boolean,
    val seekPositionMs: Long,
    val wantPlaying: Boolean,
    val queuedWhileDisconnected: Boolean,
)

object PodcastSubtitleSeekPolicy {
    fun plan(
        connected: Boolean,
        currentPodcastId: String?,
        hasMedia: Boolean,
        request: SeekAndMaybePlayRequest,
    ): SeekAndMaybePlayPlan {
        val pos = request.positionMs.coerceAtLeast(0L)
        if (!connected) {
            return SeekAndMaybePlayPlan(
                loadMedia = true,
                seekPositionMs = pos,
                wantPlaying = request.wantPlaying,
                queuedWhileDisconnected = true,
            )
        }
        val sameItem = currentPodcastId == request.podcastId && hasMedia
        return SeekAndMaybePlayPlan(
            loadMedia = !sameItem,
            seekPositionMs = pos,
            wantPlaying = request.wantPlaying,
            queuedWhileDisconnected = false,
        )
    }

    /** 未连接时只保留最后一个待执行 seek。 */
    fun coalesceDisconnectedSeek(
        pending: SeekAndMaybePlayRequest?,
        incoming: SeekAndMaybePlayRequest,
    ): SeekAndMaybePlayRequest = incoming.copy(
        commandId = incoming.commandId,
    )

    fun coalesceDisconnectedSeekLast(
        pending: SeekAndMaybePlayRequest?,
        incoming: SeekAndMaybePlayRequest,
    ): SeekAndMaybePlayRequest = incoming
}
