package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCacheItemsPersistenceTest {

    private fun item(
        link: String,
        day: Int,
        htmlLen: Int = 0,
        description: String = "d",
        imageCount: Int = 0,
    ): FeedItem {
        val html = if (htmlLen <= 0) null else "x".repeat(htmlLen)
        return FeedItem(
            title = "t",
            link = link,
            description = description,
            pubDate = "Thu, ${day.toString().padStart(2, '0')} Jan 2026 12:00:00 +0000",
            source = "s",
            descriptionHtml = html,
            imageUrls = (1..imageCount).map { "https://img/$link/$it" },
        )
    }

    @Test
    fun `超过旧条数上限时仍全部保留且不截断超长字段`() {
        val many = (1..2500).map { i -> item("u$i", day = i % 28 + 1) }
        val hugeHtml = item(
            link = "keep",
            day = 15,
            htmlLen = 200_000,
            description = "d".repeat(5_000),
            imageCount = 20,
        )
        val out = FeedCacheItemsPersistence.prepareForSave(many + hugeHtml)
        assertEquals(2501, out.size)
        assertTrue(out.any { it.link == "keep" })
        val kept = out.first { it.link == "keep" }
        assertEquals(200_000, kept.descriptionHtml?.length)
        assertEquals(5_000, kept.description.length)
        assertEquals(20, kept.imageUrls.size)
    }

    @Test
    fun `写入后按日期倒序`() {
        val a = item("a", day = 1)
        val b = item("b", day = 2)
        val out = FeedCacheItemsPersistence.prepareForSave(listOf(a, b))
        assertEquals(listOf("b", "a"), out.map { it.link })
    }

    @Test
    fun `estimatedTotalCharWeight 统计各字段长度`() {
        val one = item("a", day = 1, htmlLen = 10_000)
        assertTrue(FeedCacheItemsPersistence.estimatedTotalCharWeight(listOf(one)) >= 10_000)
    }
}
