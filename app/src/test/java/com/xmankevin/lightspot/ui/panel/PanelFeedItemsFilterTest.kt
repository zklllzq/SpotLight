package com.xmankevin.lightspot.ui.panel

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelFeedItemsFilterTest {

    @Test
    fun filterSelectableFeedItems_excludesNotInterestedAndPlaceholders() {
        val stub = NotInterestedFeedItemRecovery.buildLinkOnlyFeedItem("https://ni.example/stub")
        val ok = FeedItem(
            title = "OK",
            link = "https://example.com/ok",
            description = "d",
            pubDate = "Wed, 01 Apr 2026 10:00:00 +0800",
            source = "x",
        )
        val filtered = PanelFeedItemsFilter.filterSelectableFeedItems(
            rawItems = listOf(stub, ok),
            notInterestedLinks = setOf("https://blocked.example"),
        )
        assertEquals(listOf(ok.link), filtered.map { it.link })
    }

    @Test
    fun resolveInsightScopeItems_preservesLinkOrder() {
        val a = sample("https://a", "A")
        val b = sample("https://b", "B")
        val resolved = PanelFeedItemsFilter.resolveInsightScopeItems(
            allItems = listOf(a, b),
            articleLinks = listOf("https://b", "https://missing", "https://a"),
        )
        assertEquals(listOf("https://b", "https://a"), resolved.map { it.link })
    }

    @Test
    fun filterSelectableFeedItems_sortsNewestFirst() {
        val older = sample("https://old", "Old", "Tue, 31 Mar 2026 10:00:00 +0800")
        val newer = sample("https://new", "New", "Wed, 01 Apr 2026 10:00:00 +0800")
        val filtered = PanelFeedItemsFilter.filterSelectableFeedItems(
            rawItems = listOf(older, newer),
            notInterestedLinks = emptySet(),
        )
        assertTrue(filtered.first().link == "https://new")
    }

    private fun sample(link: String, title: String, pubDate: String = "Tue, 31 Mar 2026 10:00:00 +0800") =
        FeedItem(
            title = title,
            link = link,
            description = "d",
            pubDate = pubDate,
            source = "x",
        )
}
