package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCacheItemsPersistenceTest {

    private fun item(link: String, day: Int, htmlLen: Int = 0): FeedItem {
        val html = if (htmlLen <= 0) null else "x".repeat(htmlLen)
        return FeedItem(
            title = "t",
            link = link,
            description = "d",
            pubDate = "Thu, ${day.toString().padStart(2, '0')} Jan 2026 12:00:00 +0000",
            source = "s",
            descriptionHtml = html,
        )
    }

    @Test
    fun `超过条数上限时保留 retention 并截断超长 HTML`() {
        val many = (1..2500).map { i -> item("u$i", day = i % 28 + 1) }
        // 超过 MAX_FEED_DESCRIPTION_HTML_CHARS 时才截断，须大于上限
        val hugeHtml = item("keep", day = 15, htmlLen = 200_000)
        val out = FeedCacheItemsPersistence.prepareForPreferences(many + hugeHtml, setOf("keep"))
        assertEquals(FeedCacheItemsPersistence.MAX_FEED_ITEMS_IN_PREFERENCES, out.size)
        assertTrue(out.any { it.link == "keep" })
        val kept = out.first { it.link == "keep" }
        assertEquals(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS, kept.descriptionHtml?.length)
    }

    @Test
    fun `条数未超上限时原序按日期倒序`() {
        val a = item("a", day = 1)
        val b = item("b", day = 2)
        val out = FeedCacheItemsPersistence.prepareForPreferences(listOf(a, b), emptySet())
        assertEquals(listOf("b", "a"), out.map { it.link })
    }

    @Test
    fun `estimatedTotalCharWeight 统计各字段长度`() {
        val one = item("a", day = 1, htmlLen = 10_000)
        assertTrue(FeedCacheItemsPersistence.estimatedTotalCharWeight(listOf(one)) >= 10_000)
    }
}
