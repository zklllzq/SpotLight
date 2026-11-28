package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.prefs.PodcastEntry

/**
 * 播客全屏「自动续播跟随」判定（纯逻辑，便于单测）。
 *
 * 场景区分：
 * - 自动续播切歌：用户当前正看着「正在播放的那条」的全屏，播放器自动推进到下一首时，全屏应跟随更新为新曲。
 * - 用户手动打开另一条：用户在 A 仍加载/播放/暂停时，点开了 B 的全屏，此时**不应**把全屏强行切回正在播放的 A。
 *
 * @param playingId 当前播放器加载/播放的条目 id（可能处于暂停态，仍非空）。
 * @param shownId 当前全屏正在展示的条目 id。
 * @param lastPlaybackIdForExpandFollow 「展示当前条目时的播放 id」快照：仅当它等于 [shownId] 时，
 *        说明用户看的就是此前正在播放的那条，才允许在 [playingId] 变化后跟随。
 */
fun shouldFollowPlaybackAdvanceForExpandedPodcast(
    playingId: String?,
    shownId: String?,
    lastPlaybackIdForExpandFollow: String?,
): Boolean {
    if (playingId == null || shownId == null) return false
    // 展示的就是正在播放的那条：无需跟随（已一致）。
    if (playingId == shownId) return false
    // 展示的并非「此前正在播放的那条」→ 用户手动打开了别的，不跟随。
    if (shownId != lastPlaybackIdForExpandFollow) return false
    return true
}

/**
 * 全屏上一首/下一首以「全屏正展示的这条」为准。
 * 只有播放器里装的正是这条时，才交给播放器切队列（播放态跟着走）；
 * 否则播放器里是别的条目（或没装），只把全屏换到相邻那条，不动播放器，点播放再播这条。
 */
fun shouldFullScreenSkipDrivePlayer(playingId: String?, shownId: String?): Boolean =
    playingId != null && playingId == shownId

/**
 * 切歌后全局 [shown] 可能晚一帧才跟随。全屏滑块若仍按旧条目判定「非当前→0」，会先归零再跳到记忆位置。
 * 在 composition 内解析应展示的条目；找不到新曲时保持 [shown]。
 */
fun resolveExpandedPodcastEntryForPlaybackFollow(
    shown: PodcastEntry?,
    playingId: String?,
    lastPlaybackIdForExpandFollow: String?,
    queue: List<PodcastEntry>,
): PodcastEntry? {
    val current = shown ?: return null
    if (!shouldFollowPlaybackAdvanceForExpandedPodcast(
            playingId = playingId,
            shownId = current.id,
            lastPlaybackIdForExpandFollow = lastPlaybackIdForExpandFollow,
        )
    ) {
        return current
    }
    return queue.firstOrNull { it.id == playingId } ?: current
}
