package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
class ArticleBlockSidecarPersistenceTest {

    @Test
    fun prepareBlocksForCache_offloadsLargeSvgToSidecar() {
        val dir = File.createTempFile("sidecar", "").apply { delete(); mkdirs() }
        val store = SvgMarkupSidecarStore(dir)
        val markup = "x".repeat(ArticleBlockSidecarPersistence.MAX_SVG_INLINE_IN_BLOCK_JSON + 1)
        val blocks = listOf(ArticleBlock.SvgBlock(svgContent = markup))
        val prepared = ArticleBlockSidecarPersistence.prepareBlocksForCache("https://a", blocks, store)
        val svg = prepared.single() as ArticleBlock.SvgBlock
        assertTrue(svg.svgContent.isEmpty())
        assertTrue(!svg.svgSidecarKey.isNullOrBlank())
        assertEquals(markup, ArticleBlockSidecarPersistence.resolveSvgMarkup(svg, store))
    }

    @Test
    fun parserLimit_constant_is512k() {
        assertEquals(512_000, ArticleBlockSidecarPersistence.MAX_INLINE_SVG_MARKUP_CHARS)
    }
}
