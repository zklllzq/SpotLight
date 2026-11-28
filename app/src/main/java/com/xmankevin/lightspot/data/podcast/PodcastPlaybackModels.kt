package com.xmankevin.lightspot.data.podcast

/**
 * 低频 transport：切歌 / 播放态 / 时长 / 倒计时。根级 UI 只订这份。
 */
data class PodcastPlaybackTransportState(
    val currentPodcastId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1f,
    val durationMs: Long = 0L,
    val durationUnknown: Boolean = false,
    val autoContinueCountdownSec: Int? = null,
    val mediaTransitionRevision: Long = 0L,
)

/**
 * 高频 current progress：仅当前进度条 / 时间 / 字幕高亮订阅。
 */
data class PodcastCurrentProgressState(
    val podcastId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val durationUnknown: Boolean = false,
    val revision: Long = 0L,
)

fun PodcastPlaybackTransportState.toPlaybackState(positionMs: Long = 0L): PlaybackState =
    PlaybackState(
        isPlaying = isPlaying,
        currentPodcastId = currentPodcastId,
        currentPositionMs = positionMs,
        totalDurationMs = durationMs,
        playbackSpeed = playbackSpeed,
        isBuffering = isBuffering,
        autoContinueCountdownSec = autoContinueCountdownSec,
    )
