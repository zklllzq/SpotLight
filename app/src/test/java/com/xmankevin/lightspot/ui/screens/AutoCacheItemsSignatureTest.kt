package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AutoCacheItemsSignatureTest {

    @Test
    fun `相同列表应生成相同签名`() {
        val a = listOf(feed("a", "2026-03-01 00:00:00"), feed("b", "2026-03-01 01:00:00"))
        val b = listOf(feed("a", "2026-03-01 00:00:00"), feed("b", "2026-03-01 01:00:00"))
        assertEquals(buildAutoCacheItemsSignature(a), buildAutoCacheItemsSignature(b))
    }

    @Test
    fun `标题不变但发布时间变化应生成不同签名`() {
        val a = listOf(feed("a", "2026-03-01 00:00:00"))
        val b = listOf(feed("a", "2026-03-01 00:05:00"))
        assertNotEquals(buildAutoCacheItemsSignature(a), buildAutoCacheItemsSignature(b))
    }

    private fun feed(link: String, pubDate: String): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = pubDate,
        source = "s"
    )
}

