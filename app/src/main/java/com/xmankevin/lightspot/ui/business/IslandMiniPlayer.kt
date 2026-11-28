package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.PODCAST_MINI_ANCHOR_KEY
import com.xmankevin.lightspot.ui.unified.UnifiedMiniPlayerBead
import com.xmankevin.lightspot.ui.unified.rememberMiniPlayerRingProgress

/**
 * 正在播放的那一期的迷你播放器。
 * 单击切换播放，长按从这一颗打开全页，双击停止。
 */
@Composable
fun IslandMiniPlayer(
    progress: Float,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    stopCountdown: Boolean = false,
    countdownProgress: Float = 1f,
    growFromBottom: Boolean = false,
) {
    val liveProgress by LocalPodcastPlayback.current.currentProgress.collectAsStateWithLifecycle()
    val target = if (liveProgress.durationMs > 0L) {
        liveProgress.positionMs.toFloat() / liveProgress.durationMs.toFloat()
    } else {
        progress
    }
    val ring = rememberMiniPlayerRingProgress(
        target = target,
        durationMs = liveProgress.durationMs,
        episodeKey = liveProgress.podcastId,
    )
    UnifiedMiniPlayerBead(
        progress = ring,
        isPlaying = isPlaying,
        anchorKey = PODCAST_MINI_ANCHOR_KEY,
        onToggle = onToggle,
        onStop = onStop,
        onOpen = {
            FluxGrowOriginStore.podcastMiniArmed = true
            onOpen()
        },
        modifier = modifier,
        visible = visible,
        stopCountdown = stopCountdown,
        countdownProgress = countdownProgress,
        growFromBottom = growFromBottom,
        cliId = "podcast.mini.toggle",
    )
}
