package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.media.ArticleMediaSidecarBuilder
import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleMediaSidecarParserTest {

    @Test
    fun lazy_data_original_preferred_over_placeholder_src() {
        val html = """
            <div class="post-content">
              <img src="https://cdn.example.com/placeholder.svg"
                   data-original="https://cdn.example.com/uploads/hero-1200.jpg"/>
            </div>
        """.trimIndent()
        val link = "https://example.com/post"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val image = parsed.blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.example.com/uploads/hero-1200.jpg", image.url)
    }

    @Test
    fun heic_parent_chain_records_fetch_url_in_hints() {
        val html = """
            <figure>
              <a href="https://cdn.example.com/album/shot.heic">
                <img src="https://cdn.example.com/album/shot-640.jpg"/>
              </a>
            </figure>
        """.trimIndent()
        val link = "https://example.com/live"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val image = parsed.blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        val hint = parsed.mediaHints[image.url]
        assertNotNull(hint)
        assertEquals("https://cdn.example.com/album/shot.heic", hint?.fetchUrl)
        assertTrue(hint?.heicHint == true)
    }

    @Test
    fun paired_heic_and_mov_stored_in_sidecar_builder() {
        val html = """
            <figure>
              <img src="https://cdn.example.com/live/still.heic"/>
              <a href="https://cdn.example.com/live/still.mov">Download</a>
            </figure>
        """.trimIndent()
        val link = "https://example.com/pair"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(parsed.blocks, link)
        val sidecar = ArticleMediaSidecarBuilder.merge(link, resolved, parsed.mediaHints)
        val image = resolved.filterIsInstance<ArticleBlock.ImageBlock>().single()
        val entry = sidecar[image.url]
        assertNotNull(entry)
        assertEquals("https://cdn.example.com/live/still.mov", entry?.pairedVideoUrl)
        assertTrue(entry?.heicHint == true)
    }

    @Test
    fun picture_prefers_largest_srcset_candidate() {
        val html = """
            <picture>
              <source srcset="https://cdn.example.com/a-640.jpg 640w, https://cdn.example.com/a-1600.jpg 1600w"/>
              <img src="https://cdn.example.com/placeholder.svg"/>
            </picture>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.example.com/a-1600.jpg", image.url)
    }
}
