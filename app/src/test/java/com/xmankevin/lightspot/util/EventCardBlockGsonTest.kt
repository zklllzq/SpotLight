package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class EventCardBlockGsonTest {

    @Test
    fun eventCardBlock_gson_round_trip() {
        val original = ArticleBlock.EventCardBlock(eventId = 123, iframeTitle = "发布会有")
        val json = ArticleBlockJson.toJson(listOf(original))
        val decoded = ArticleBlockJson.fromJsonWithoutUpgrade(json)
        assertEquals(1, decoded.size)
        val result = decoded[0] as? ArticleBlock.EventCardBlock
        assertNotNull(result)
        assertEquals(123, result!!.eventId)
        assertEquals("发布会有", result.iframeTitle)
    }

    @Test
    fun embedWebBlock_raw_round_trip_without_auto_upgrade() {
        val original = ArticleBlock.EmbedWebBlock(
            url = "https://example.com/embed",
            title = "其他嵌入",
        )
        val json = ArticleBlockJson.toJson(listOf(original))
        val decoded = ArticleBlockJson.fromJsonWithoutUpgrade(json)
        val result = decoded[0] as? ArticleBlock.EmbedWebBlock
        assertNotNull(result)
        assertEquals(original.url, result!!.url)
    }
}
