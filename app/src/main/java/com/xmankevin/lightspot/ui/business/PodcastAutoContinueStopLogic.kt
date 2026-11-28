package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.data.podcast.PlaybackState

internal data class PodcastPrimaryTransportVisual(
    val imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    val contentDescription: String,
    val useErrorContainer: Boolean,
    val pulseWhileCountdown: Boolean,
)

internal fun resolvePodcastPrimaryTransportVisual(state: PlaybackState): PodcastPrimaryTransportVisual {
    val countdown = state.autoContinueCountdownSec
    return when {
        state.isPlaying -> PodcastPrimaryTransportVisual(
            imageVector = Icons.Default.Pause,
            contentDescription = "暂停",
            useErrorContainer = false,
            pulseWhileCountdown = false,
        )
        countdown != null -> PodcastPrimaryTransportVisual(
            imageVector = Icons.Default.Stop,
            contentDescription = "停止自动续播",
            useErrorContainer = true,
            pulseWhileCountdown = false,
        )
        else -> PodcastPrimaryTransportVisual(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "播放",
            useErrorContainer = false,
            pulseWhileCountdown = false,
        )
    }
}

internal fun shouldAdvanceAutoContinueOnPrimaryTap(
    currentPodcastId: String?,
    entryId: String,
    autoContinueCountdownSec: Int?,
): Boolean = false
