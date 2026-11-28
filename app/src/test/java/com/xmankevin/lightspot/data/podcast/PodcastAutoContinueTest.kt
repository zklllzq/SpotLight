package com.xmankevin.lightspot.data.podcast

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastAutoContinueTest {

    @Test
    fun hasNextInPlayerQueue_requiresLaterItem() {
        assertFalse(hasNextInPlayerQueue(mediaItemCount = 0, currentMediaItemIndex = 0))
        assertFalse(hasNextInPlayerQueue(mediaItemCount = 1, currentMediaItemIndex = 0))
        assertTrue(hasNextInPlayerQueue(mediaItemCount = 2, currentMediaItemIndex = 0))
        assertFalse(hasNextInPlayerQueue(mediaItemCount = 2, currentMediaItemIndex = 1))
    }

    @Test
    fun isStoppedAtEndOfCurrentMediaItem_stateEndedOrReadyAtTail() {
        assertTrue(
            isStoppedAtEndOfCurrentMediaItem(
                playbackState = Player.STATE_ENDED,
                currentPositionMs = 0L,
                durationMs = 60_000L,
            )
        )
        assertTrue(
            isStoppedAtEndOfCurrentMediaItem(
                playbackState = Player.STATE_READY,
                currentPositionMs = 59_600L,
                durationMs = 60_000L,
            )
        )
        assertFalse(
            isStoppedAtEndOfCurrentMediaItem(
                playbackState = Player.STATE_READY,
                currentPositionMs = 30_000L,
                durationMs = 60_000L,
            )
        )
    }

    @Test
    fun shouldStartAutoContinueCountdown_whenPlaybackStopsAtEndWithNextQueued() {
        assertTrue(
            shouldStartAutoContinueCountdown(
                wasPlaying = true,
                isPlaying = false,
                playbackState = Player.STATE_ENDED,
                currentPositionMs = 0L,
                durationMs = 60_000L,
                mediaItemCount = 3,
                currentMediaItemIndex = 0,
            )
        )
        assertTrue(
            shouldStartAutoContinueCountdown(
                wasPlaying = true,
                isPlaying = false,
                playbackState = Player.STATE_READY,
                currentPositionMs = 59_900L,
                durationMs = 60_000L,
                mediaItemCount = 2,
                currentMediaItemIndex = 0,
            )
        )
        assertTrue(
            shouldStartAutoContinueCountdown(
                wasPlaying = false,
                isPlaying = false,
                playbackState = Player.STATE_ENDED,
                currentPositionMs = 0L,
                durationMs = 60_000L,
                mediaItemCount = 2,
                currentMediaItemIndex = 0,
            )
        )
        assertTrue(
            shouldStartAutoContinueCountdown(
                wasPlaying = true,
                isPlaying = true,
                playbackState = Player.STATE_ENDED,
                currentPositionMs = 0L,
                durationMs = 60_000L,
                mediaItemCount = 2,
                currentMediaItemIndex = 0,
            )
        )
        assertTrue(
            shouldStartAutoContinueCountdown(
                wasPlaying = false,
                isPlaying = false,
                playbackState = Player.STATE_READY,
                currentPositionMs = 59_900L,
                durationMs = 60_000L,
                mediaItemCount = 2,
                currentMediaItemIndex = 0,
                playWhenReadyChangeReason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
            )
        )
        assertFalse(
            shouldStartAutoContinueCountdown(
                wasPlaying = false,
                isPlaying = false,
                playbackState = Player.STATE_READY,
                currentPositionMs = 59_900L,
                durationMs = 60_000L,
                mediaItemCount = 2,
                currentMediaItemIndex = 0,
                playWhenReadyChangeReason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
            )
        )
        assertFalse(
            shouldStartAutoContinueCountdown(
                wasPlaying = true,
                isPlaying = false,
                playbackState = Player.STATE_ENDED,
                currentPositionMs = 0L,
                durationMs = 60_000L,
                mediaItemCount = 1,
                currentMediaItemIndex = 0,
            )
        )
    }
}
