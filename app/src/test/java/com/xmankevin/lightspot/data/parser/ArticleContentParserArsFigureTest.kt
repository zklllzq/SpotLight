package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentParserArsFigureTest {

    @Test
    fun ars_figure_svg_wrapper_resolves_to_image_block() {
        val html = javaClass.getResource("/parser/ars-figure-svg-wrapper.html")!!.readText()
        val link =
            "https://arstechnica.com/gadgets/2026/06/five-things-i-like-and-one-thing-i-still-want-in-the-macos-27-golden-gate-beta/"
        val blocks = ArticleContentParser.parse(html, link)
        val images = blocks.filterIsInstance<ArticleBlock.ImageBlock>()
        assertTrue("expected at least 2 image blocks, got ${images.size}", images.size >= 2)
        assertEquals(
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-tahoe-clear.jpg",
            images[0].url,
        )
        assertEquals("Andrew Cunningham", images[0].caption)
        assertEquals(
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-golden-gate-1200.jpg",
            images[1].url,
        )
        assertEquals("Andrew Cunningham", images[1].caption)
    }

    @Test
    fun ars_picture_prefers_largest_raster_over_svg_placeholder_src() {
        val html = """
            <article class="post-content">
              <figure>
                <picture>
                  <img src="https://cdn.arstechnica.net/wp-content/uploads/placeholder.svg"
                       srcset="https://cdn.arstechnica.net/wp-content/uploads/a-640.jpg 640w,
                               https://cdn.arstechnica.net/wp-content/uploads/a-1200.jpg 1200w"/>
                </picture>
              </figure>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://arstechnica.com/")
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.arstechnica.net/wp-content/uploads/a-1200.jpg", image.url)
    }

    @Test
    fun splitPostContent_keepsLaterParagraphs_andDropsGalleryArrowSvg() {
        val html = """
            <article>
              <div class="post-content">
                <p>First section stays.</p>
                <svg class="ars-gallery-caption-arrow" viewBox="0 0 40 40" xmlns="http://www.w3.org/2000/svg">
                  <path d="M32 16h8v8h-8zm-8 8h8v8h-8z"/>
                </svg>
              </div>
              <div class="post-content">
                <p>Second section must remain.</p>
              </div>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://arstechnica.com/story")
        val text = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>()
            .flatMap { it.spans }
            .filterIsInstance<com.xmankevin.lightspot.data.model.SpanSegment.TextSpan>()
            .joinToString(" ") { it.text }
        assertTrue(text.contains("First section stays."))
        assertTrue(text.contains("Second section must remain."))
        assertTrue(blocks.none { it is ArticleBlock.SvgBlock })
    }

    @Test
    fun headingWrappingFigure_keepsTitleThenClickableImageAndCredit() {
        val html = """
            <article>
              <div class="post-content">
                <h2>Catching an accused AI spy<figure>
                  <a href="https://cdn.example.com/full.jpg">
                    <img src="https://cdn.example.com/small.jpg" width="640" height="448"/>
                  </a>
                  <figcaption>Credit: <a href="https://cdn.example.com/doc.pdf">via source affidavit</a></figcaption>
                </figure></h2>
                <p>The paragraph after the figure stays.</p>
              </div>
            </article>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://example.com/story")
        val heading = blocks.filterIsInstance<ArticleBlock.HeadingBlock>().single()
        val headingText = heading.spans.filterIsInstance<com.xmankevin.lightspot.data.model.SpanSegment.TextSpan>()
            .joinToString("") { it.text }
        assertTrue(headingText.contains("Catching an accused AI spy"))
        assertTrue(!headingText.contains("Credit"))
        assertTrue(heading.spans.none { it is com.xmankevin.lightspot.data.model.SpanSegment.InlineImageSpan })
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.example.com/small.jpg", image.url)
        assertTrue(image.caption.orEmpty().contains("via source affidavit"))
        val creditLink = image.captionSpans.orEmpty()
            .filterIsInstance<com.xmankevin.lightspot.data.model.SpanSegment.TextSpan>()
            .mapNotNull { it.link }
        assertTrue(creditLink.any { it.contains("doc.pdf") })
        val headingAt = blocks.indexOf(heading)
        val imageAt = blocks.indexOf(image)
        assertTrue(headingAt >= 0 && imageAt > headingAt)
    }
}
