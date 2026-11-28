package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleContentParserBaseHrefTest {
    private fun imageUrls(blocks: List<ArticleBlock>): List<String> = blocks.flatMap { block ->
        when (block) {
            is ArticleBlock.ImageBlock -> listOf(block.url)
            is ArticleBlock.ParagraphBlock -> block.spans.filterIsInstance<SpanSegment.InlineImageSpan>().map { it.url }
            else -> emptyList()
        }
    }

    @Test
    fun rootBaseHrefResolvesImagesFromSiteRoot() {
        val html = """
            <html><head><base href='/'></head><body>
            <p><img src="images/ui-style-guides/amiga/cover.avif"></p>
            </body></html>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://aresluna.org/ui-style-guides/")
        assertEquals(listOf("https://aresluna.org/images/ui-style-guides/amiga/cover.avif"), imageUrls(blocks))
    }

    @Test
    fun bodyFragmentKeepsInjectedAbsoluteBase() {
        val html = """
            <base href="https://aresluna.org/">
            <p><img src="images/ui-style-guides/amiga/cover.avif"></p>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://aresluna.org/ui-style-guides/")
        assertEquals(listOf("https://aresluna.org/images/ui-style-guides/amiga/cover.avif"), imageUrls(blocks))
    }

    @Test
    fun relativeBaseHrefResolvesOnce() {
        val html = """
            <html><head><base href="assets/"></head><body>
            <p><img src="cover.png"></p>
            </body></html>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://example.com/post/")
        assertEquals(listOf("https://example.com/post/assets/cover.png"), imageUrls(blocks))
        assertEquals("https://example.com/post/assets/", htmlDocumentBase(html, "https://example.com/post/"))
    }
}
