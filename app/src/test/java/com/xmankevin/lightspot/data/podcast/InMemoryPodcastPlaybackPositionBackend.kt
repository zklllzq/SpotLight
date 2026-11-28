package com.xmankevin.lightspot.data.podcast

import java.util.concurrent.ConcurrentHashMap

class InMemoryPodcastPlaybackPositionBackend : PodcastPlaybackPositionBackend {
    private val map = ConcurrentHashMap<String, PodcastPlaybackPositionRecord>()

    override suspend fun loadAll(): Map<String, PodcastPlaybackPositionRecord> = HashMap(map)

    override suspend fun put(record: PodcastPlaybackPositionRecord) {
        map[record.podcastId] = record
    }

    override suspend fun delete(podcastId: String) {
        map.remove(podcastId)
    }
}
