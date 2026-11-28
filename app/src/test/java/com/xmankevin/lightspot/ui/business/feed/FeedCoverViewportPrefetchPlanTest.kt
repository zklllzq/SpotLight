package com.xmankevin.lightspot.ui.business.feed

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedCoverViewportPrefetchPlanTest {

    private fun index(count: Int, noCoverAt: Set<Int> = emptySet()) = FeedCoverPrefetchIndex(
        (0 until count).map { i ->
            FeedCoverPrefetchEntry("k$i", if (i in noCoverAt) null else "https://img/$i.jpg")
        },
    )

    private fun urls(vararg positions: Int) = positions.map { "https://img/$it.jpg" }

    @Test
    fun visibleSpan_ignoresNonCardKeys() {
        val idx = index(20)
        assertEquals(FeedCoverVisibleSpan(3, 5), visibleFeedCoverSpan(idx, listOf("header", "k3", "k4", "k5", "spacer")))
        assertEquals(FeedCoverVisibleSpan.None, visibleFeedCoverSpan(idx, listOf("summary_section", "header")))
    }

    @Test
    fun scrollingDown_prefetchesAheadThenBehind_nearestFirst() {
        val plan = planFeedCoverPrefetch(index(30), FeedCoverVisibleSpan(10, 13), towardStart = false)
        assertEquals(urls(14, 15, 16, 17, 18, 19, 20, 21, 9, 8, 7), plan)
    }

    @Test
    fun scrollingUp_prefetchesAboveFirst() {
        val plan = planFeedCoverPrefetch(index(30), FeedCoverVisibleSpan(10, 13), towardStart = true)
        assertEquals(urls(9, 8, 7, 6, 5, 4, 3, 2, 14, 15, 16), plan)
    }

    @Test
    fun clampsAtListEdges() {
        val plan = planFeedCoverPrefetch(index(6), FeedCoverVisibleSpan(1, 3), towardStart = false)
        assertEquals(urls(4, 5, 0), plan)
    }

    @Test
    fun noVisibleCard_prefetchesListStart() {
        val plan = planFeedCoverPrefetch(index(20), FeedCoverVisibleSpan.None, towardStart = false, ahead = 4)
        assertEquals(urls(0, 1, 2, 3), plan)
    }

    @Test
    fun skipsCardsWithoutCover_andDedupesSharedUrls() {
        val idx = FeedCoverPrefetchIndex(
            listOf(
                FeedCoverPrefetchEntry("a", "https://img/same.jpg"),
                FeedCoverPrefetchEntry("b", null),
                FeedCoverPrefetchEntry("c", "https://img/same.jpg"),
                FeedCoverPrefetchEntry("d", "https://img/d.jpg"),
            ),
        )
        val plan = planFeedCoverPrefetch(idx, FeedCoverVisibleSpan.None, towardStart = false)
        assertEquals(listOf("https://img/same.jpg", "https://img/d.jpg"), plan)
    }

    @Test
    fun entries_keepNonHttpCardsAsNullToPreserveOrder() {
        val items = listOf(
            FeedItem(title = "a", link = "l1", description = "", pubDate = "", source = "s", imageUrl = " https://x/1.png "),
            FeedItem(title = "b", link = "l2", description = "", pubDate = "", source = "s", imageUrl = "/local/2.png"),
        )
        val entries = feedCoverPrefetchEntries(items) { "feed_${it.link}" }
        assertEquals(listOf("feed_l1", "feed_l2"), entries.map { it.lazyKey })
        assertEquals("https://x/1.png", entries[0].coverUrl)
        assertNull(entries[1].coverUrl)
    }
}
