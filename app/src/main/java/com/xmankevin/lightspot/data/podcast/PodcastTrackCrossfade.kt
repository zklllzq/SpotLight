package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore

/** 与切歌淡入段一致：队列自动切曲复用同一时长。 */
internal fun trackFadeInDurationMs(totalCrossfadeMs: Int): Int {
    val totalMs = totalCrossfadeMs.coerceIn(
        PodcastSettingsDataStore.MIN_TRACK_CROSSFADE_DURATION_MS,
        PodcastSettingsDataStore.MAX_TRACK_CROSSFADE_DURATION_MS,
    )
    return (totalMs * 68) / 100
}

internal fun trackFadeOutDurationMs(totalCrossfadeMs: Int): Int {
    val totalMs = totalCrossfadeMs.coerceIn(
        PodcastSettingsDataStore.MIN_TRACK_CROSSFADE_DURATION_MS,
        PodcastSettingsDataStore.MAX_TRACK_CROSSFADE_DURATION_MS,
    )
    return totalMs - trackFadeInDurationMs(totalMs)
}
