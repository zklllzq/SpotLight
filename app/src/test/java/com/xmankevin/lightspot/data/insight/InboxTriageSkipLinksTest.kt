package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.filterTriageSkipLinksForFeed
import com.xmankevin.lightspot.data.insight.triage.resolveInboxTriageSkipLinksForFeed
class InboxTriageSkipLinksTest {

    private fun item(link: String) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = "test",
    )

    @Test
    fun resolveInboxTriageSkipLinksForFeed_keepsOnlyLinksStillInFeed() {
        val feed = listOf(item("a"), item("b"))
        val buckets = mapOf(
            InboxTriageBucketsResult.BUCKET_SKIP to listOf(item("a"), item("gone")),
        )
        assertEquals(setOf("a"), resolveInboxTriageSkipLinksForFeed(feed, buckets))
    }

    @Test
    fun filterTriageSkipLinksForFeed_limitsToCurrentFeed() {
        val feed = listOf(item("a"))
        assertEquals(setOf("a"), filterTriageSkipLinksForFeed(feed, setOf("a", "b")))
        assertTrue(filterTriageSkipLinksForFeed(emptyList(), setOf("a")).isEmpty())
    }
}
