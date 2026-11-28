package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastExpandFollowTest {

    /** 播放器里装的是 A（暂停也算），全屏展示 B：上一首/下一首只换全屏，不让播放器在 A 的队列里跳。 */
    @Test
    fun fullScreenSkip_drivesPlayerOnlyWhenPlayerHoldsShownEntry() {
        assertFalse(shouldFullScreenSkipDrivePlayer(playingId = "A", shownId = "B"))
        assertFalse(shouldFullScreenSkipDrivePlayer(playingId = null, shownId = "B"))
        assertTrue(shouldFullScreenSkipDrivePlayer(playingId = "B", shownId = "B"))
    }

    /** 用户在 A 仍加载/暂停时点开了 B 的全屏：不得强行切回正在播放的 A。 */
    @Test
    fun doesNotFollow_whenUserOpenedDifferentPodcastThanPlaying() {
        // 展示 B；播放/暂停的是 A；展示 B 时记录的播放快照是 A（B 从不是在播那条）。
        assertFalse(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = "A",
                shownId = "B",
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    /** 自动续播：用户正看着在播的 A，播放器推进到 N，应跟随到 N。 */
    @Test
    fun follows_whenAutoContinueAdvancesWhileViewingPlayingTrack() {
        assertTrue(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = "N",
                shownId = "A",
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    /** 展示的就是在播的那条：无需跟随。 */
    @Test
    fun doesNotFollow_whenShownEqualsPlaying() {
        assertFalse(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = "A",
                shownId = "A",
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    /** 无播放（playingId 为 null）：不跟随。 */
    @Test
    fun doesNotFollow_whenNothingPlaying() {
        assertFalse(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = null,
                shownId = "B",
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    /** 未展示任何全屏（shownId 为 null）：不跟随。 */
    @Test
    fun doesNotFollow_whenNothingShown() {
        assertFalse(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = "A",
                shownId = null,
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    /** 用户打开 B 后又恰好开始播放 B（B 成为在播）：此时展示==在播，归入「无需跟随」。 */
    @Test
    fun doesNotFollow_whenUserOpenedAndThenPlayedSamePodcast() {
        assertFalse(
            shouldFollowPlaybackAdvanceForExpandedPodcast(
                playingId = "B",
                shownId = "B",
                lastPlaybackIdForExpandFollow = "A",
            ),
        )
    }

    @Test
    fun resolve_followsToNextInQueue_whenViewingPlayingTrack() {
        val shown = entry("A")
        val next = entry("N")
        val resolved = resolveExpandedPodcastEntryForPlaybackFollow(
            shown = shown,
            playingId = "N",
            lastPlaybackIdForExpandFollow = "A",
            queue = listOf(shown, next),
        )
        assertEquals("N", resolved?.id)
    }

    @Test
    fun resolve_keepsShown_whenUserOpenedDifferentPodcast() {
        val shown = entry("B")
        val playing = entry("A")
        val resolved = resolveExpandedPodcastEntryForPlaybackFollow(
            shown = shown,
            playingId = "A",
            lastPlaybackIdForExpandFollow = "A",
            queue = listOf(playing, shown),
        )
        assertEquals("B", resolved?.id)
    }

    @Test
    fun resolve_keepsShown_whenNextMissingFromQueue() {
        val shown = entry("A")
        val resolved = resolveExpandedPodcastEntryForPlaybackFollow(
            shown = shown,
            playingId = "N",
            lastPlaybackIdForExpandFollow = "A",
            queue = listOf(shown),
        )
        assertEquals("A", resolved?.id)
    }

    private fun entry(id: String) = PodcastEntry(
        id = id,
        type = PodcastType.ARTICLE,
        style = PodcastStyle.SINGLE_NARRATE,
        title = id,
        status = PodcastStatus.SUCCESS,
        createdAt = 0L,
    )
}
