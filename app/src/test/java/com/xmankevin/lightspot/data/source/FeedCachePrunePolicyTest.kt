package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCachePrunePolicyTest {

    private val oldItem = FeedItem(
        title = "Old",
        link = "https://example.com/old",
        description = "d",
        pubDate = "2020-01-01T00:00:00",
        source = "Src",
    )

    private val recentItem = FeedItem(
        title = "Recent",
        link = "https://example.com/recent",
        description = "d",
        pubDate = "2099-01-01T00:00:00",
        source = "Src",
    )

    @Test
    fun retainLinks_keepFavoritesOnly() {
        val cutoff = 2_000L
        val parse: (String) -> Long = { if (it.startsWith("2020")) 1_000L else 3_000L }
        val (filtered, removed) = FeedCachePrunePolicy.filterItemsForPrune(
            cached = listOf(oldItem, recentItem),
            retainLinks = setOf(oldItem.link),
            cutoffMs = cutoff,
            parsePubDate = parse,
        )
        assertEquals(2, filtered.size)
        assertTrue(oldItem.link in filtered.map { it.link })
        assertTrue(removed.isEmpty())
    }

    @Test
    fun withoutRetain_oldItemsRemoved() {
        val cutoff = 2_000L
        val parse: (String) -> Long = { if (it.startsWith("2020")) 1_000L else 3_000L }
        val (filtered, removed) = FeedCachePrunePolicy.filterItemsForPrune(
            cached = listOf(oldItem, recentItem),
            retainLinks = emptySet(),
            cutoffMs = cutoff,
            parsePubDate = parse,
        )
        assertEquals(1, filtered.size)
        assertEquals(recentItem.link, filtered.single().link)
        assertEquals(setOf(oldItem.link), removed)
    }

    @Test
    fun invalidPubDate_keptWhenNotInRetainSet() {
        val invalid = oldItem.copy(pubDate = "not-a-date")
        val (_, removed) = FeedCachePrunePolicy.filterItemsForPrune(
            cached = listOf(invalid),
            retainLinks = emptySet(),
            cutoffMs = 2_000L,
            parsePubDate = { 0L },
        )
        assertFalse(invalid.link in removed)
    }

    @Test
    fun shouldRemoveForAgePrune_oldNonFavorite() {
        val cutoff = 2_000L
        assertTrue(
            FeedCachePrunePolicy.shouldRemoveForAgePrune(
                oldItem,
                retainLinks = emptySet(),
                cutoffMs = cutoff,
                parsePubDate = { if (it.startsWith("2020")) 1_000L else 3_000L },
            ),
        )
    }

    @Test
    fun shouldRemoveForAgePrune_skipsFavoriteAndRecent() {
        val cutoff = 2_000L
        val parse: (String) -> Long = { if (it.startsWith("2020")) 1_000L else 3_000L }
        assertFalse(
            FeedCachePrunePolicy.shouldRemoveForAgePrune(
                oldItem,
                retainLinks = setOf(oldItem.link),
                cutoffMs = cutoff,
                parsePubDate = parse,
            ),
        )
        assertFalse(
            FeedCachePrunePolicy.shouldRemoveForAgePrune(
                recentItem,
                retainLinks = emptySet(),
                cutoffMs = cutoff,
                parsePubDate = parse,
            ),
        )
    }
}
