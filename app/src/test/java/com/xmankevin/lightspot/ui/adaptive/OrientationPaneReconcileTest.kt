package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab

import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationPaneReconcileTest {

    private val playingEntry = PodcastEntry(
        id = "podcast-a",
        type = PodcastType.ARTICLE,
        style = com.xmankevin.lightspot.data.prefs.PodcastStyle.SINGLE_NARRATE,
        title = "A",
        status = com.xmankevin.lightspot.data.prefs.PodcastStatus.SUCCESS,
        createdAt = 0L,
    )
    private val playingState = PlaybackState(
        currentPodcastId = "podcast-a",
        isPlaying = true,
        currentPositionMs = 0L,
        totalDurationMs = 60_000L,
    )

    @Test
    fun shouldReconcile_whenLandscapePlayingFromOtherTab() {
        assertTrue(
            shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.PODCAST,
                expandedPodcastEntry = playingEntry,
                expandedPodcastSourceTab = ArticlePresentationTab.HOME,
                playbackState = playingState,
            ),
        )
    }

    @Test
    fun shouldNotReconcile_whenAlreadyOnPodcastTabSource() {
        assertFalse(
            shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.PODCAST,
                expandedPodcastEntry = playingEntry,
                expandedPodcastSourceTab = ArticlePresentationTab.PODCAST,
                playbackState = playingState,
            ),
        )
    }

    @Test
    fun shouldNotReconcile_whenNotPlaying() {
        assertFalse(
            shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.PODCAST,
                expandedPodcastEntry = playingEntry,
                expandedPodcastSourceTab = ArticlePresentationTab.HOME,
                playbackState = playingState.copy(isPlaying = false),
            ),
        )
    }

    @Test
    fun reconcile_adoptsPlayingEntry_withoutTouchingStack() {
        // 播客全屏统一由全局 expandedPodcastEntry 竖向层承载，reconcile 只 adopt，不再操作子栈。
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        var adopted: PodcastEntry? = null

        reconcilePodcastTabWithCrossTabPlayingPodcast(
            useNavigationRail = true,
            selectedTab = ArticlePresentationTab.PODCAST,
            expandedPodcastEntry = playingEntry,
            expandedPodcastSourceTab = ArticlePresentationTab.HOME,
            playbackState = playingState,
            podcastChildStack = stack,
            onAdoptForPodcastTab = { adopted = it },
        )

        assertEquals(playingEntry, adopted)
        assertEquals(ChildPaneRoute.None, stack.top)
    }

    @Test
    fun shouldReconcile_whenLandscapePlayingFromSettingsTab() {
        assertTrue(
            shouldReconcilePodcastTabWithCrossTabPlayingPodcast(
                useNavigationRail = true,
                selectedTab = ArticlePresentationTab.PODCAST,
                expandedPodcastEntry = playingEntry,
                expandedPodcastSourceTab = ArticlePresentationTab.SETTINGS,
                playbackState = playingState,
            ),
        )
    }

    @Test
    fun reconcile_adoptsPlayingEntry_withoutTouchingStack_fromSettingsTab() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        var adopted: PodcastEntry? = null

        reconcilePodcastTabWithCrossTabPlayingPodcast(
            useNavigationRail = true,
            selectedTab = ArticlePresentationTab.PODCAST,
            expandedPodcastEntry = playingEntry,
            expandedPodcastSourceTab = ArticlePresentationTab.SETTINGS,
            playbackState = playingState,
            podcastChildStack = stack,
            onAdoptForPodcastTab = { adopted = it },
        )

        assertEquals(playingEntry, adopted)
        assertEquals(ChildPaneRoute.None, stack.top)
    }
}
