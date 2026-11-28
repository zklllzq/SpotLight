package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBlockSvgImageMigrationTest {

    private val embeddedMarkup = """
        <svg xmlns="http://www.w3.org/2000/svg" width="1280" height="720">
          <image href="https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-tahoe-clear.jpg"/>
        </svg>
    """.trimIndent()

    @Test
    fun upgradeBlocks_converts_svg_with_embedded_raster() {
        val blocks = listOf(
            ArticleBlock.SvgBlock(
                svgContent = embeddedMarkup,
                width = 1280,
                height = 720,
            ),
        )
        val result = ArticleBlockSvgImageMigration.upgradeBlocks(blocks)
        assertTrue(result.changed)
        val image = result.blocks.single() as ArticleBlock.ImageBlock
        assertEquals(
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-tahoe-clear.jpg",
            image.url,
        )
        assertEquals(1280, image.width)
        assertEquals(720, image.height)
    }

    @Test
    fun upgradeBlocks_uses_sidecar_resolver_when_inline_empty() {
        val blocks = listOf(
            ArticleBlock.SvgBlock(
                svgContent = "",
                width = 800,
                height = 450,
                svgSidecarKey = "sidecar-1",
            ),
        )
        val result = ArticleBlockSvgImageMigration.upgradeBlocks(blocks) { block ->
            if (block.svgSidecarKey == "sidecar-1") embeddedMarkup else null
        }
        assertTrue(result.changed)
        assertTrue(result.blocks.single() is ArticleBlock.ImageBlock)
    }

    @Test
    fun upgradeBlocks_leaves_pure_vector_svg() {
        val blocks = listOf(
            ArticleBlock.SvgBlock(
                svgContent = """<svg xmlns="http://www.w3.org/2000/svg"><rect width="10" height="10" fill="red"/></svg>""",
            ),
        )
        val result = ArticleBlockSvgImageMigration.upgradeBlocks(blocks)
        assertFalse(result.changed)
        assertTrue(result.blocks.single() is ArticleBlock.SvgBlock)
    }

    @Test
    fun upgradeBlocks_recurses_collapsible() {
        val blocks = listOf(
            ArticleBlock.CollapsibleBlock(
                summary = "折叠",
                children = listOf(
                    ArticleBlock.SvgBlock(svgContent = embeddedMarkup),
                ),
            ),
        )
        val result = ArticleBlockSvgImageMigration.upgradeBlocks(blocks)
        assertTrue(result.changed)
        val child = (result.blocks.single() as ArticleBlock.CollapsibleBlock).children.single()
        assertTrue(child is ArticleBlock.ImageBlock)
    }

    @Test
    fun fromJson_upgrades_svg_on_read() {
        val json = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.SvgBlock(svgContent = embeddedMarkup),
            ),
        )
        val parsed = ArticleBlockJson.fromJson(json)
        assertEquals(1, parsed.size)
        assertTrue(parsed.single() is ArticleBlock.ImageBlock)
    }

    @Test
    fun cacheUpgrade_chains_embed_and_svg() {
        val json = ArticleBlockJson.toJson(
            listOf(
                ArticleBlock.EmbedWebBlock(
                    url = "https://img.ithome.com/app/calendar/event_card.html?id=7",
                ),
                ArticleBlock.SvgBlock(svgContent = embeddedMarkup),
            ),
        )
        val upgrade = ArticleBlockCacheUpgrade.upgradeBlocks(ArticleBlockJson.fromJsonWithoutUpgrade(json))
        assertTrue(upgrade.changed)
        assertTrue(upgrade.blocks[0] is ArticleBlock.EventCardBlock)
        assertTrue(upgrade.blocks[1] is ArticleBlock.ImageBlock)
    }
}
