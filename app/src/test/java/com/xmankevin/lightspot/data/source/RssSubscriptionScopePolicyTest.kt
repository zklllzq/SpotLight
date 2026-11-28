package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssSubscriptionScopePolicyTest {

    private val ithome = FeedSource("https://www.ithome.com/rss", "IT之家")
    private val tmt = FeedSource("https://www.tmtpost.com/rss.xml", "钛媒体")

    @Test
    fun dropsUnfavoritedItemsOfUnsubscribedSource_keepsFavoritesAndSubscribed() {
        val cached = listOf(
            item("gone", "US Top News and Analysis", "https://example.com/rss/"),
            item("fav", "US Top News and Analysis", "https://example.com/rss/"),
            item("stay", "IT之家", "https://ithome.com/rss/"),
            item("stay-by-name", "钛媒体", null),
        )
        val removing = RssSubscriptionScopePolicy.unfavoritedOutsideSubscriptions(
            cached = cached,
            favorites = setOf("fav"),
            sources = listOf(ithome, tmt),
        )
        assertEquals(setOf("gone"), removing)
    }

    @Test
    fun editedSourceUrlStillMatchesByName() {
        val cached = listOf(item("old-url", "IT之家", "http://old.ithome.com/feed"))
        val removing = RssSubscriptionScopePolicy.unfavoritedOutsideSubscriptions(
            cached = cached,
            favorites = emptySet(),
            sources = listOf(ithome),
        )
        assertTrue(removing.isEmpty())
    }

    @Test
    fun emptySubscriptionListRemovesNothing() {
        val removing = RssSubscriptionScopePolicy.unfavoritedOutsideSubscriptions(
            cached = listOf(item("a", "IT之家", null)),
            favorites = emptySet(),
            sources = emptyList(),
        )
        assertTrue(removing.isEmpty())
    }

    private fun item(link: String, source: String, sourceUrl: String?) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = source,
        sourceUrl = sourceUrl,
    )
}
