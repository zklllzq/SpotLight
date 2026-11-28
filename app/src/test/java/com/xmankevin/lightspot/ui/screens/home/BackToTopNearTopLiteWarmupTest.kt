package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackToTopNearTopLiteWarmupTest {

    @Test
    fun topFeedLiteWarmupItems_takesFirstNineAcrossSections() {
        val sections = listOf(
            "A" to listOf(item("1", "t1"), item("2", "t2")),
            "B" to (3..12).map { item(it.toString(), "t$it") },
        )
        val out = topFeedLiteWarmupItems(sections, readLinks = setOf("1", "3"), limit = 9)
        assertEquals(9, out.size)
        assertEquals("t1", out.first().title)
        assertTrue(out[0].isRead)
        assertFalse(out[1].isRead)
        assertTrue(out[2].isRead)
        assertEquals("t9", out.last().title)
    }

    private fun item(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "",
        source = "s",
    )
}
