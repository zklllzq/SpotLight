package com.xmankevin.lightspot.data.podcast

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * 通知栏 / 锁屏 / 耳机 transport 进入同一 command actor，禁止裸 Player 先公开新曲 0ms。
 */
@OptIn(UnstableApi::class)
class PodcastSessionGatedPlayer(
    private val hub: PodcastPlaybackCommandHub,
    private val ids: PodcastPlaybackCommandIds,
    player: Player,
) : ForwardingPlayer(player) {
    override fun play() {
        hub.submit(PodcastPlaybackCommand.Resume(ids.next()))
    }

    override fun pause() {
        hub.submit(PodcastPlaybackCommand.Pause(ids.next()))
    }

    override fun stop() {
        hub.submit(PodcastPlaybackCommand.Stop(ids.next(), clearItems = false))
    }

    override fun seekTo(positionMs: Long) {
        val id = currentMediaItem?.mediaId ?: return
        hub.submit(
            PodcastPlaybackCommand.Seek(
                request = SeekAndMaybePlayRequest(
                    commandId = ids.next(),
                    podcastId = id,
                    positionMs = positionMs,
                    wantPlaying = playWhenReady,
                ),
                audioFile = null,
                title = null,
                artworkUri = null,
                playbackSpeed = playbackParameters.speed,
            )
        )
    }

    override fun seekToNextMediaItem() {
        hub.submit(PodcastPlaybackCommand.SkipNext(ids.next()))
    }

    override fun seekToPreviousMediaItem() {
        hub.submit(PodcastPlaybackCommand.SkipPrevious(ids.next()))
    }

    override fun seekToNext() {
        seekToNextMediaItem()
    }

    override fun seekToPrevious() {
        seekToPreviousMediaItem()
    }
}
