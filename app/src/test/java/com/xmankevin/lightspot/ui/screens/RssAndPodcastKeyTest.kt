package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.source.FeedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RssAndPodcastKeyTest {

    @Test
    fun buildRssSourceItemKey_isStableForSameSourceAndIndex() {
        val source = FeedSource("https://example.com/rss", "Example")

        assertEquals(
            buildRssSourceItemKey(source, 3),
            buildRssSourceItemKey(source, 3)
        )
    }

    @Test
    fun rssSettingsLazyKeysForMotion_countLabelThenSourceKeys() {
        val a = FeedSource("https://a.example/rss", "A")
        val b = FeedSource("https://b.example/rss", "B")
        assertEquals(
            listOf(
                "rss_source_count",
                buildRssSourceItemKey(a, 1),
                buildRssSourceItemKey(b, 0),
            ),
            rssSettingsLazyKeysForMotion(listOf(a to 1, b to 0)),
        )
    }

    @Test
    fun buildRssSourceItemKey_distinguishesSameSourceWithDifferentOriginalIndex() {
        val source = FeedSource("https://example.com/rss", "Example")

        assertNotEquals(
            buildRssSourceItemKey(source, 1),
            buildRssSourceItemKey(source, 2)
        )
    }

    @Test
    fun buildPodcastSubtitleSegmentKey_includesIndexAndStartTime() {
        assertEquals(
            "subtitle_4_1200",
            buildPodcastSubtitleSegmentKey(
                text = "hello",
                startMs = 1200L,
                index = 4
            )
        )
        assertNotEquals(
            buildPodcastSubtitleSegmentKey("a", 0L, 0),
            buildPodcastSubtitleSegmentKey("b", 0L, 1),
        )
    }

    @Test
    fun buildPodcastSubtitleSegmentKey_fallsBackToContentAndIndex() {
        assertEquals(
            buildPodcastSubtitleSegmentKey("hello", null, 4),
            buildPodcastSubtitleSegmentKey("hello", null, 4)
        )
        assertNotEquals(
            buildPodcastSubtitleSegmentKey("hello", null, 4),
            buildPodcastSubtitleSegmentKey("world", null, 4)
        )
    }
}
