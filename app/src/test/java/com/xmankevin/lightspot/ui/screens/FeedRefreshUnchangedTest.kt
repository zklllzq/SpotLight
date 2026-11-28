package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.data.source.shouldDeferFeedCacheReplaceDuringRefresh
import com.xmankevin.lightspot.data.source.uiIsAheadOfFeedSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRefreshUnchangedTest {

    @Test
    fun isFeedUnchangedForRefresh_sameLinksButVisibleFieldsChanged_returnsFalse() {
        val current = listOf(feed("a"), feed("b"))
        val incoming = listOf(
            feed("a").copy(title = "updated title"),
            feed("b"),
        )
        assertFalse(isFeedUnchangedForRefresh(current, incoming))
    }

    @Test
    fun isFeedUnchangedForRefresh_newHeadItem_returnsFalse() {
        val current = listOf(feed("a"), feed("b"))
        val incoming = listOf(feed("c"), feed("a"), feed("b"))
        assertFalse(isFeedUnchangedForRefresh(current, incoming))
    }

    @Test
    fun isFeedUnchangedForRefresh_sameVisibleSignature_returnsTrue() {
        val current = listOf(feed("a"), feed("b"))
        val incoming = listOf(feed("a"), feed("b"))
        assertTrue(isFeedUnchangedForRefresh(current, incoming))
    }

    @Test
    fun isFeedUnchangedForRefresh_reorderedOnly_returnsFalse() {
        val current = listOf(feed("a"), feed("b"))
        val incoming = listOf(feed("b"), feed("a"))
        assertFalse(isFeedUnchangedForRefresh(current, incoming))
    }

    @Test
    fun shouldDeferFeedCacheReplaceDuringRefresh_onlyWhileRefreshingWithItems() {
        assertFalse(shouldDeferFeedCacheReplaceDuringRefresh(isRefreshing = false, currentItems = listOf(feed("a"))))
        assertFalse(shouldDeferFeedCacheReplaceDuringRefresh(isRefreshing = true, currentItems = emptyList()))
        assertTrue(shouldDeferFeedCacheReplaceDuringRefresh(isRefreshing = true, currentItems = listOf(feed("a"))))
        assertTrue(
            shouldDeferFeedCacheReplaceDuringRefresh(
                isRefreshing = false,
                currentItems = listOf(feed("a")),
                uiPerformanceProtected = true,
            ),
        )
    }

    @Test
    fun uiIsAheadOfFeedSnapshot_newLinksMustNotBeReplacedByOlderCache() {
        val ui = listOf(feed("new"), feed("a"), feed("b"))
        val staleCache = listOf(feed("a"), feed("b"))
        assertTrue(uiIsAheadOfFeedSnapshot(ui, staleCache))
        assertFalse(uiIsAheadOfFeedSnapshot(staleCache, ui))
        assertFalse(uiIsAheadOfFeedSnapshot(staleCache, staleCache))
    }

    private fun feed(link: String): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "2026-03-01",
        source = "s",
    )
}
