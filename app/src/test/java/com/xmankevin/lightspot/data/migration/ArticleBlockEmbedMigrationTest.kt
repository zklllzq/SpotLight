package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBlockEmbedMigrationTest {

    @Test
    fun upgradeBlocks_converts_event_card_embed() {
        val blocks = listOf(
            ArticleBlock.EmbedWebBlock(
                url = "https://img.ithome.com/app/calendar/event_card.html?id=3995",
                title = "WWDC",
            )
        )
        val result = ArticleBlockEmbedMigration.upgradeBlocks(blocks)
        assertTrue(result.changed)
        assertEquals(1, result.blocks.size)
        val card = result.blocks[0] as ArticleBlock.EventCardBlock
        assertEquals(3995, card.eventId)
        assertEquals("WWDC", card.iframeTitle)
    }

    @Test
    fun upgradeBlocks_splits_multi_id() {
        val blocks = listOf(
            ArticleBlock.EmbedWebBlock(
                url = "https://img.ithome.com/app/calendar/event_card.html?id=1,2",
                title = "双日程",
            )
        )
        val result = ArticleBlockEmbedMigration.upgradeBlocks(blocks)
        assertTrue(result.changed)
        assertEquals(2, result.blocks.size)
        assertEquals(1, (result.blocks[0] as ArticleBlock.EventCardBlock).eventId)
        assertEquals(2, (result.blocks[1] as ArticleBlock.EventCardBlock).eventId)
    }

    @Test
    fun upgradeBlocks_recurses_collapsible() {
        val blocks = listOf(
            ArticleBlock.CollapsibleBlock(
                summary = "折叠",
                children = listOf(
                    ArticleBlock.EmbedWebBlock(
                        url = "https://img.ithome.com/app/calendar/event_card.html?id=9",
                    )
                ),
            )
        )
        val result = ArticleBlockEmbedMigration.upgradeBlocks(blocks)
        assertTrue(result.changed)
        val child = (result.blocks[0] as ArticleBlock.CollapsibleBlock).children.single()
        assertTrue(child is ArticleBlock.EventCardBlock)
    }

    @Test
    fun upgradeBlocks_leaves_non_event_embed() {
        val blocks = listOf(
            ArticleBlock.EmbedWebBlock(url = "https://example.com/widget", title = "x")
        )
        val result = ArticleBlockEmbedMigration.upgradeBlocks(blocks)
        assertFalse(result.changed)
        assertTrue(result.blocks[0] is ArticleBlock.EmbedWebBlock)
    }

    @Test
    fun fromJson_upgrades_embed_on_read() {
        val json = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.EmbedWebBlock(
                    url = "https://img.ithome.com/app/calendar/event_card.html?id=42",
                )
            )
        )
        val parsed = ArticleBlockJson.fromJson(json)
        assertEquals(1, parsed.size)
        assertTrue(parsed[0] is ArticleBlock.EventCardBlock)
    }
}
