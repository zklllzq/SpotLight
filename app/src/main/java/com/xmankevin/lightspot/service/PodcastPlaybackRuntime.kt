package com.xmankevin.lightspot.service

import com.xmankevin.lightspot.core.startup.StartupGate
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackController
import com.xmankevin.lightspot.data.podcast.PodcastMediaItemFactory
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandHub
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCommandIds
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackStateStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import kotlinx.coroutines.CoroutineScope

internal object PodcastPlaybackGraph {
    @Volatile
    var runtime: PodcastPlaybackRuntime? = null

    fun require(): PodcastPlaybackRuntime =
        checkNotNull(runtime) { "PodcastPlaybackGraph 尚未装配" }
}

class PodcastPlaybackRuntime(
    val podcastPlaybackStateStore: PodcastPlaybackStateStore,
    val podcastPlaybackCommandHub: PodcastPlaybackCommandHub,
    val podcastPlaybackCommandIds: PodcastPlaybackCommandIds,
    val startupGate: StartupGate,
    val podcastSettingsDataStore: PodcastSettingsDataStore,
    val podcastPlaybackPositionStore: PodcastPlaybackPositionStore,
    val podcastMediaItemFactory: PodcastMediaItemFactory,
    val podcastDataStore: PodcastDataStore,
    val podcastPlaybackController: PodcastPlaybackController,
    val appScope: CoroutineScope,
)
