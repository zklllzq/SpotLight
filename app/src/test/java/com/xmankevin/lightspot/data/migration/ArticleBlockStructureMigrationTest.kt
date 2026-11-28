package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.article.ArticleTranslatedBlocksMerge
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBlockStructureMigrationTest {

    @Test
    fun headingWithInlineImage_splitsIntoHeadingAndLinkedCaptionImage() {
        val heading = ArticleBlock.HeadingBlock(
            level = 2,
            spans = listOf(
                SpanSegment.TextSpan("Catching a spy"),
                SpanSegment.InlineImageSpan("https://cdn.example.com/a.jpg"),
                SpanSegment.TextSpan("Credit: "),
                SpanSegment.TextSpan("via affidavit", link = "https://cdn.example.com/doc.pdf"),
            ),
        )
        val result = ArticleBlockStructureMigration.upgradeBlocks(listOf(heading))
        assertTrue(result.changed)
        val outHeading = result.blocks[0] as ArticleBlock.HeadingBlock
        assertEquals("Catching a spy", outHeading.text)
        val image = result.blocks[1] as ArticleBlock.ImageBlock
        assertEquals("https://cdn.example.com/a.jpg", image.url)
        assertEquals("Credit: via affidavit", image.caption)
        assertTrue(image.captionSpans.orEmpty().any { (it as? SpanSegment.TextSpan)?.link?.contains("doc.pdf") == true })
    }

    @Test
    fun decorativeSvg_isDropped_rasterSvgUntouchedByThisStep() {
        val arrow = ArticleBlock.SvgBlock(
            svgContent = """<svg class="gallery-arrow" viewBox="0 0 40 40"><path d="M0 0h8v8z"/></svg>""",
        )
        val chart = ArticleBlock.SvgBlock(
            svgContent = """<svg viewBox="0 0 800 400"><path d="M0 0h800v400z"/></svg>""",
        )
        val result = ArticleBlockStructureMigration.upgradeBlocks(listOf(arrow, chart))
        assertTrue(result.changed)
        assertEquals(listOf<ArticleBlock>(chart), result.blocks)
    }

    @Test
    fun cleanBlocks_areUnchanged() {
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("Title"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Body"))),
        )
        val result = ArticleBlockStructureMigration.upgradeBlocks(blocks)
        assertFalse(result.changed)
        assertTrue(result.blocks === blocks)
    }

    @Test
    fun captionSpans_roundTripThroughCacheJson() {
        val image = ArticleBlock.ImageBlock(
            url = "https://cdn.example.com/a.jpg",
            caption = "Credit: via affidavit",
            captionSpans = listOf(SpanSegment.TextSpan("via affidavit", link = "https://cdn.example.com/doc.pdf")),
        )
        val decoded = ArticleBlockJson.fromJson(ArticleBlockJson.toJson(listOf(image))).single() as ArticleBlock.ImageBlock
        assertEquals(image.captionSpans, decoded.captionSpans)
        val legacy = ArticleBlockJson.fromJson(ArticleBlockJson.toJson(listOf(image.copy(captionSpans = null))))
            .single() as ArticleBlock.ImageBlock
        assertEquals(null, legacy.captionSpans)
    }

    @Test
    fun translatedCaption_keepsTranslatedLinkOrFallsBackToPlainText() {
        val original = listOf(
            ArticleBlock.ImageBlock(
                url = "https://cdn.example.com/a.jpg",
                caption = "Credit: via affidavit",
                captionSpans = listOf(SpanSegment.TextSpan("via affidavit", link = "https://cdn.example.com/doc.pdf")),
            ),
        )
        val linked = ArticleTranslatedBlocksMerge.merge(
            original,
            listOf(
                ArticleBlock.ParagraphBlock(
                    spans = listOf(SpanSegment.TextSpan("来源：宣誓书", link = "https://cdn.example.com/doc.pdf")),
                ),
            ),
        ).single() as ArticleBlock.ImageBlock
        assertEquals("来源：宣誓书", linked.caption)
        assertTrue(linked.captionSpans.orEmpty().isNotEmpty())
        val plain = ArticleTranslatedBlocksMerge.merge(
            original,
            listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("来源：宣誓书")))),
        ).single() as ArticleBlock.ImageBlock
        assertEquals("来源：宣誓书", plain.caption)
        assertTrue(plain.captionSpans.orEmpty().isEmpty())
    }
}
