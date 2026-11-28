package com.xmankevin.lightspot.data.podcast

import android.net.Uri
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class PodcastPlayCommand(
    val commandId: Long,
    val podcastId: String,
    val audioFile: File,
    val startPositionMs: Long?,
    val title: String?,
    val artworkUri: Uri?,
    val playbackSpeed: Float,
    val queue: List<PodcastQueueItem>,
    val applyMemory: Boolean,
)

sealed class PodcastPlaybackCommand {
    abstract val commandId: Long

    data class Play(val payload: PodcastPlayCommand) : PodcastPlaybackCommand() {
        override val commandId: Long get() = payload.commandId
    }

    data class Pause(override val commandId: Long) : PodcastPlaybackCommand()
    data class Resume(override val commandId: Long) : PodcastPlaybackCommand()
    data class Stop(override val commandId: Long, val clearItems: Boolean) : PodcastPlaybackCommand()
    data class Seek(val request: SeekAndMaybePlayRequest, val audioFile: File?, val title: String?, val artworkUri: Uri?, val playbackSpeed: Float) : PodcastPlaybackCommand() {
        override val commandId: Long get() = request.commandId
    }
    data class SkipNext(override val commandId: Long) : PodcastPlaybackCommand()
    data class SkipPrevious(override val commandId: Long) : PodcastPlaybackCommand()
    data class SetSpeed(override val commandId: Long, val speed: Float) : PodcastPlaybackCommand()
    data class HandleDeleted(override val commandId: Long, val podcastId: String) : PodcastPlaybackCommand()
    data class StartAutoContinue(override val commandId: Long) : PodcastPlaybackCommand()
    data class CancelAutoContinue(override val commandId: Long, val resetToStart: Boolean) : PodcastPlaybackCommand()
    data class FadeVolume(override val commandId: Long, val target: Float, val durationMs: Int, val done: kotlinx.coroutines.CompletableDeferred<Unit>) : PodcastPlaybackCommand()
    data class BgmPreview(override val commandId: Long, val owner: String, val revision: Long, val percent: Int) : PodcastPlaybackCommand()
    data class BgmPreviewInvalidate(override val commandId: Long, val owner: String) : PodcastPlaybackCommand()
}

class PodcastPlaybackCommandIds {
    private val seq = AtomicLong(0L)
    fun next(): Long = seq.incrementAndGet()
}
