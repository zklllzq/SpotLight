package com.xmankevin.lightspot.data.podcast

import androidx.media3.common.MediaItem

/**
 * 播放命令 → Player 队列：优先用 payload 自带队列（须含目标曲），否则只放目标单曲。
 */
internal fun buildIncomingQueueItems(
    mediaFactory: PodcastMediaItemFactory,
    payload: PodcastPlayCommand,
): List<MediaItem> {
    return if (payload.queue.isNotEmpty()) {
        val mapped = payload.queue.map {
            mediaFactory.buildMediaItem(it.podcastId, it.audioFile, it.title, it.artworkUri)
        }
        if (mapped.any { it.mediaId == payload.podcastId }) {
            mapped
        } else {
            listOf(
                mediaFactory.buildMediaItem(
                    payload.podcastId,
                    payload.audioFile,
                    payload.title,
                    payload.artworkUri,
                )
            )
        }
    } else {
        listOf(
            mediaFactory.buildMediaItem(
                payload.podcastId,
                payload.audioFile,
                payload.title,
                payload.artworkUri,
            )
        )
    }
}
