package com.xmankevin.lightspot.data.search

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSearchCandidatePartitionTest {

    private fun item(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "",
        source = "s",
    )

    @Test
    fun layer2_only_from_keyword_matched_not_raw_tail() {
        val matched = listOf(
            item("https://a/1", "A"),
            item("https://a/2", "B"),
        )
        val rawTailUnmatched = item("https://noise", "无关")
        val recent = listOf(rawTailUnmatched, item("https://a/3", "C"))
        val out = partitionCloudSemanticCandidates(
            keywordMatchedSorted = matched,
            recentCandidates = recent,
            n1 = 1,
            recentCap = 10,
            maxTotal = 50,
            includeRecentItem = { it.link.startsWith("https://a/") },
        )
        assertEquals(listOf("https://a/1", "https://a/2", "https://a/3"), out.map { it.link })
        assertTrue(out.none { it.link == "https://noise" })
    }

    @Test
    fun recent_filtered_by_predicate() {
        val matched = listOf(item("https://a/1", "A"))
        val recent = listOf(item("https://b/1", "B"), item("https://a/2", "Hit"))
        val out = partitionCloudSemanticCandidates(
            keywordMatchedSorted = matched,
            recentCandidates = recent,
            n1 = 20,
            recentCap = 20,
            maxTotal = 50,
            includeRecentItem = { it.title == "Hit" },
        )
        assertEquals(listOf("https://a/1", "https://a/2"), out.map { it.link })
    }
}
