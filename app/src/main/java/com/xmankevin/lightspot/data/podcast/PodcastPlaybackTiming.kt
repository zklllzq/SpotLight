package com.xmankevin.lightspot.data.podcast

object PodcastPlaybackTiming {
    /** Service 内进度 tick；禁止 Controller 再轮询。 */
    const val POSITION_TICK_INTERVAL_MS = 400L

    /** 播放中位置 checkpoint；暂停/切歌/停止/完成/Service 销毁仍立即写盘。 */
    const val PlaybackPositionCheckpointIntervalMs = 15_000L
}
