package com.xmankevin.lightspot.data.podcast

import androidx.media3.common.Player

/** 播放器队列中是否还有下一曲（比 [Player.hasNextMediaItem] 更直接，避免 ENDED 态边界差异）。 */
internal fun hasNextInPlayerQueue(mediaItemCount: Int, currentMediaItemIndex: Int): Boolean {
    if (mediaItemCount <= 1) return false
    if (currentMediaItemIndex < 0) return false
    return currentMediaItemIndex < mediaItemCount - 1
}

/** 当前是否停在当前媒体末尾（含 STATE_ENDED 与 READY 且 position 贴尾）。 */
internal fun isStoppedAtEndOfCurrentMediaItem(
    playbackState: Int,
    currentPositionMs: Long,
    durationMs: Long,
): Boolean {
    if (playbackState == Player.STATE_ENDED) return true
    if (durationMs <= 0L) return false
    if (playbackState != Player.STATE_READY) return false
    return currentPositionMs >= (durationMs - 500L).coerceAtLeast(0L)
}

/**
 * 是否为「自然播完」而不是用户中途暂停。
 *
 * `pauseAtEndOfMediaItems` 时，非末曲常先 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，此时
 * `isPlaying` 可能仍为 true，或 transport 已先被写成未在播（`wasPlaying=false`）。
 */
internal fun isNaturalPlaybackEnd(
    wasPlaying: Boolean,
    isPlaying: Boolean,
    playbackState: Int,
    currentPositionMs: Long,
    durationMs: Long,
    playWhenReadyChangeReason: Int? = null,
): Boolean {
    if (playbackState == Player.STATE_ENDED) return true
    if (playWhenReadyChangeReason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
        return true
    }
    if (!wasPlaying || isPlaying) return false
    return isStoppedAtEndOfCurrentMediaItem(playbackState, currentPositionMs, durationMs)
}

/**
 * 自然播完且队列仍有下一曲时，应触发自动续播倒计时。
 */
internal fun shouldStartAutoContinueCountdown(
    wasPlaying: Boolean,
    isPlaying: Boolean,
    playbackState: Int,
    currentPositionMs: Long,
    durationMs: Long,
    mediaItemCount: Int,
    currentMediaItemIndex: Int,
    playWhenReadyChangeReason: Int? = null,
): Boolean {
    if (!hasNextInPlayerQueue(mediaItemCount, currentMediaItemIndex)) return false
    return isNaturalPlaybackEnd(
        wasPlaying = wasPlaying,
        isPlaying = isPlaying,
        playbackState = playbackState,
        currentPositionMs = currentPositionMs,
        durationMs = durationMs,
        playWhenReadyChangeReason = playWhenReadyChangeReason,
    )
}
