package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotInterestedFeedItemRecoveryTest {

    @Test
    fun isPlaceholderFeedItem_detectsStubFields() {
        val stub = NotInterestedFeedItemRecovery.buildLinkOnlyFeedItem("https://example.com/a")
        assertTrue(NotInterestedFeedItemRecovery.isPlaceholderFeedItem(stub))
        assertFalse(
            NotInterestedFeedItemRecovery.isPlaceholderFeedItem(
                stub.copy(source = "36氪", pubDate = "2026-06-01T12:00:00"),
            ),
        )
    }

    @Test
    fun isPlaceholderFeedItem_detectsContentlessLinkOnlyStub() {
        val dirty = FeedItem(
            title = "article-slug",
            link = "https://news.com/article-slug",
            description = "article-slug",
            pubDate = "2026-06-01T12:00:00",
            source = NotInterestedFeedItemRecovery.PLACEHOLDER_SOURCE,
        )
        assertTrue(NotInterestedFeedItemRecovery.isPlaceholderFeedItem(dirty))
        assertFalse(
            NotInterestedFeedItemRecovery.isPlaceholderFeedItem(
                dirty.copy(source = "36氪", description = "完整摘要正文"),
            ),
        )
        assertFalse(
            NotInterestedFeedItemRecovery.isPlaceholderFeedItem(
                dirty.copy(source = "36氪", title = "真实标题", description = "真实标题"),
            ),
        )
    }
}
