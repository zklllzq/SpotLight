package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultWritePolicyTest {

    @Test
    fun sameLinkSequence_doesNotReplace() {
        val a = sample("https://a")
        val b = sample("https://b")
        val previous = listOf(a, b)
        val next = listOf(sample("https://a"), sample("https://b"))
        assertFalse(SearchResultWritePolicy.shouldReplaceResults(previous, next))
        assertFalse(SearchResultWritePolicy.shouldReplaceResults(previous, previous))
    }

    @Test
    fun differentSizeOrOrder_replaces() {
        val a = sample("https://a")
        val b = sample("https://b")
        assertTrue(SearchResultWritePolicy.shouldReplaceResults(emptyList(), listOf(a)))
        assertTrue(SearchResultWritePolicy.shouldReplaceResults(listOf(a), emptyList()))
        assertTrue(SearchResultWritePolicy.shouldReplaceResults(listOf(a, b), listOf(b, a)))
        assertTrue(SearchResultWritePolicy.shouldReplaceResults(listOf(a), listOf(b)))
    }

    private fun sample(link: String) = FeedItem(
        title = "t",
        link = link,
        description = "d",
        pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
        source = "s",
    )
}
