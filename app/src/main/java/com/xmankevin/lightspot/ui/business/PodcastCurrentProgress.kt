package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.data.podcast.PodcastCurrentProgressState
import com.xmankevin.lightspot.data.podcast.PodcastDisplayedProgressPolicy
import kotlinx.coroutines.flow.flowOf

private val IdlePodcastProgress = PodcastCurrentProgressState()
private val IdlePodcastProgressFlow = flowOf(IdlePodcastProgress)

/**
 * 仅当前条目订阅高频 progress；非当前条目不 collect Store，展示 0。
 * 暂停的当前条目仍算当前，进度条保持记忆位置，不得切到 idle 全零。
 * 切曲后 Store 的 podcastId 尚未对齐本条目时，保持上一帧，禁止闪 0。
 */
@Composable
fun rememberCurrentPodcastProgressMs(isCurrentPodcast: Boolean, entryId: String): Long {
    val liveProgress = LocalPodcastPlayback.current.currentProgress
    val progressFlow = remember(isCurrentPodcast, liveProgress) {
        if (isCurrentPodcast) liveProgress else IdlePodcastProgressFlow
    }
    val live by progressFlow.collectAsStateWithLifecycle(IdlePodcastProgress)
    var heldMs by remember { mutableLongStateOf(0L) }
    val (displayed, nextHeld) = PodcastDisplayedProgressPolicy.resolveDisplayedAndHeldMs(
        isCurrentPodcast = isCurrentPodcast,
        entryId = entryId,
        livePodcastId = live.podcastId,
        livePositionMs = live.positionMs,
        heldMs = heldMs,
    )
    heldMs = nextHeld
    return displayed
}
