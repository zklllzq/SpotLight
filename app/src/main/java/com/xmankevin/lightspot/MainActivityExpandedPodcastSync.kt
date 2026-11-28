package com.xmankevin.lightspot

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.data.prefs.PodcastEntry

/**
 * 全屏播客展开态与数据源 / 播放器同步：
 * - 条目从 DataStore 消失时收起并清队列；
 * - 自动续播切歌时按 [com.xmankevin.lightspot.ui.adaptive.shouldFollowPlaybackAdvanceForExpandedPodcast] 跟随更新展示条目。
 * 各展开态均以壳层持有的 [MutableState] 传入，本组件只读写、不新建真相源。
 */
@Composable
internal fun ExpandedPodcastEntrySyncEffects(
    context: Context,
    podcasts: List<PodcastEntry>,
    playbackState: PlaybackState,
    expandedPodcastEntryLive: PodcastEntry?,
    expandedPodcastEntry: MutableState<PodcastEntry?>,
    expandedPodcastEntryId: MutableState<String?>,
    expandedPodcastList: MutableState<List<PodcastEntry>?>,
    expandedPodcastArtworkUri: MutableState<Uri?>,
    lastExpandedPodcastEntry: MutableState<PodcastEntry?>,
    lastPlaybackIdForExpandFollow: MutableState<String?>,
) {
    LaunchedEffect(expandedPodcastEntryId.value, podcasts) {
        val id = expandedPodcastEntryId.value ?: return@LaunchedEffect
        val resolved = podcasts.find { it.id == id }
        if (resolved == null) {
            if (lastPlaybackIdForExpandFollow.value == id) {
                lastPlaybackIdForExpandFollow.value = null
            }
            expandedPodcastList.value = expandedPodcastList.value?.filterNot { it.id == id }
            expandedPodcastEntry.value = null
            expandedPodcastEntryId.value = null
            lastExpandedPodcastEntry.value = null
            return@LaunchedEffect
        }
        expandedPodcastEntry.value = resolved
        lastExpandedPodcastEntry.value = resolved
    }

    LaunchedEffect(expandedPodcastEntry.value?.id) {
        lastPlaybackIdForExpandFollow.value = playbackState.currentPodcastId
    }

    // 自动续播切歌时同步全屏展示的条目，避免仍显示上一首字幕/标题。
    LaunchedEffect(
        playbackState.currentPodcastId,
        expandedPodcastEntryLive,
        expandedPodcastList.value,
        podcasts,
    ) {
        val playingId = playbackState.currentPodcastId ?: return@LaunchedEffect
        val shown = expandedPodcastEntryLive ?: return@LaunchedEffect
        if (playingId == shown.id) {
            lastPlaybackIdForExpandFollow.value = playingId
            return@LaunchedEffect
        }
        // 仅当「当前全屏展示的就是此前正在播放的那条」时，才在自动续播切歌后跟随更新为新曲；
        // 若用户手动打开了另一条（与正在播放/暂停的不同），不要强行切回正在播放的那条。
        if (!com.xmankevin.lightspot.ui.adaptive.shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = playingId,
                shownId = shown.id,
                lastPlaybackIdForExpandFollow = lastPlaybackIdForExpandFollow.value,
            )
        ) {
            return@LaunchedEffect
        }
        val queue = expandedPodcastList.value
            ?: podcasts.sortedByDescending { it.generatedAt ?: it.createdAt }
        val target = queue.find { it.id == playingId } ?: return@LaunchedEffect
        expandedPodcastEntry.value = target
        expandedPodcastEntryId.value = target.id
        lastExpandedPodcastEntry.value = target
        expandedPodcastArtworkUri.value = resolvePodcastArtworkUri(context, target)
        lastPlaybackIdForExpandFollow.value = playingId
    }
}
