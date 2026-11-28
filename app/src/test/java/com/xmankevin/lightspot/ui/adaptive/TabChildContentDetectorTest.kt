package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabChildContentDetectorTest {

    @Test
    fun settingsHasChild_whenSubPageOrStackOverlay() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.InferenceTaskDetail("t1")))
        assertTrue(TabChildContentDetector.settingsHasChild(null, stack))
        assertTrue(TabChildContentDetector.settingsHasChild("inference_tasks", ChildPaneStackState(listOf(ChildPaneRoute.None))))
    }

    @Test
    fun podcastHasChild_whenExpandedOrStack() {
        val entry = PodcastEntry(
            id = "p1",
            type = PodcastType.ARTICLE,
            style = com.xmankevin.lightspot.data.prefs.PodcastStyle.SINGLE_NARRATE,
            title = "t",
            status = com.xmankevin.lightspot.data.prefs.PodcastStatus.SUCCESS,
            createdAt = 0L,
        )
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        assertTrue(TabChildContentDetector.podcastHasChild(entry, stack))
        assertFalse(TabChildContentDetector.podcastHasChild(null, stack))
    }

    @Test
    fun homeHasChild_whenArticleSelected() {
        val item = FeedItem("t", "https://x", "", "d", "s")
        assertTrue(TabChildContentDetector.homeHasChild(item))
        assertFalse(TabChildContentDetector.homeHasChild(null))
    }
}
