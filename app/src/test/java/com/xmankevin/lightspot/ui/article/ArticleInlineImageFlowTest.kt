package com.xmankevin.lightspot.ui.article

import androidx.compose.ui.unit.Constraints
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleInlineImageFlowTest {
    @Test
    fun imagesLeaveTheTextRun() {
        val spans = listOf(
            SpanSegment.TextSpan("前文"),
            SpanSegment.InlineImageSpan("https://example.com/a.avif"),
            SpanSegment.TextSpan("后文"),
            SpanSegment.InlineImageSpan("https://example.com/b.avif"),
        )
        val chunks = chunkSpansAroundImages(spans)
        assertEquals(4, chunks.size)
        assertEquals("前文", (chunks[0] as ArticleSpanChunk.Text).spans.single().let { (it as SpanSegment.TextSpan).text })
        assertEquals("https://example.com/a.avif", (chunks[1] as ArticleSpanChunk.Image).url)
        assertEquals("后文", (chunks[2] as ArticleSpanChunk.Text).spans.single().let { (it as SpanSegment.TextSpan).text })
        assertEquals("https://example.com/b.avif", (chunks[3] as ArticleSpanChunk.Image).url)
    }

    @Test
    fun consecutiveImagesShareARunBetweenText() {
        val runs = inlineRuns(
            listOf(
                SpanSegment.TextSpan("前文"),
                SpanSegment.InlineImageSpan("https://example.com/a.avif"),
                SpanSegment.InlineImageSpan("https://example.com/b.avif"),
                SpanSegment.TextSpan("后文"),
            ),
        )
        assertEquals(3, runs.size)
        assertEquals(
            listOf("https://example.com/a.avif", "https://example.com/b.avif"),
            (runs[1] as ArticleInlineRun.Images).urls,
        )
    }

    @Test
    fun narrowImageStaysNarrowAndWideImageCapsAtColumn() {
        assertEquals(200 to 100, inlineImageDisplayPx(200, 100, 1080, 160, 96))
        assertEquals(1080 to 540, inlineImageDisplayPx(2000, 1000, 1080, 160, 96))
        assertEquals(160 to 96, inlineImageDisplayPx(0, 0, 1080, 160, 96))
        assertEquals(160 to 96, inlineImageDisplayPx(0, 0, Constraints.Infinity, 160, 96))
    }

    @Test
    fun zeroSizeSlotIsNotInThePrefetchWindow() {
        assertFalse(inlineImageInPrefetchWindow(top = 0f, bottom = 0f, viewHeight = 2400f))
        assertTrue(inlineImageInPrefetchWindow(top = 10f, bottom = 200f, viewHeight = 2400f))
        assertFalse(inlineImageInPrefetchWindow(top = 9000f, bottom = 9200f, viewHeight = 2400f))
        assertTrue(
            inlineImageInPrefetchWindow(
                top = 3000f,
                bottom = 3300f,
                viewHeight = 2400f,
                aheadFraction = 1f,
            ),
        )
        assertFalse(
            inlineImageInPrefetchWindow(
                top = 3000f,
                bottom = 3300f,
                viewHeight = 2400f,
                aheadFraction = 0.15f,
            ),
        )
    }

    @Test
    fun lookaheadCoversOnlyTheNextFewImages() {
        assertEquals(IntRange.EMPTY, inlineLookaheadRange(furthest = -1, urlCount = 40))
        assertEquals(4 until 12, inlineLookaheadRange(furthest = 3, urlCount = 40))
        assertEquals(36 until 40, inlineLookaheadRange(furthest = 35, urlCount = 40))
        assertEquals(IntRange.EMPTY, inlineLookaheadRange(furthest = 39, urlCount = 40))
        assertEquals(8, inlineLookaheadAheadCount(0))
        assertEquals(18, inlineLookaheadAheadCount(10))
        assertEquals(3 until 21, inlineLookaheadRange(furthest = 3, urlCount = 40, ahead = 18, includeLeading = true))
    }

    @Test
    fun bodyRichTextBreaksImagesOutAndSlotDoesNotFillPageWidth() {
        val rich = KotlinAst.functionTail(SourceGuard.readExact("ui/article/NativeArticleRichText.kt"), "ArticleRichText")
        assertTrue(rich.hasCode("inlineRuns("))
        assertTrue(rich.hasCode("ArticleInlinePipelineSlot("))
        val slot = SourceGuard.readFamily("ui/article/ArticleInlineImageFlow.kt")
        assertFalse(slot.hasCode("fillMaxWidth"))
        assertTrue(slot.hasCode("ArticleInScopeStillImage("))
        assertTrue(slot.hasCode("onTap"))
        assertTrue(slot.hasCode("inlineImageShowsCached"))
        assertFalse(slot.hasCode("decodeGranted = false"))
    }

    @Test
    fun cachedInlineImageStaysShownAfterItLeavesTheWindow() {
        assertTrue(inlineImageShowsCached(remembered = true, chromeMounted = false))
        assertTrue(inlineImageShowsCached(remembered = false, chromeMounted = true))
        assertFalse(inlineImageShowsCached(remembered = false, chromeMounted = false))
    }

    @Test
    fun listImagesBecomeTheirOwnLazyRows() {
        val blocks = listOf(
            ArticleBlock.ListBlock(
                ordered = false,
                items = listOf(
                    ListItem(
                        spans = listOf(
                            SpanSegment.TextSpan("说明"),
                            SpanSegment.InlineImageSpan("https://example.com/a.avif"),
                        ),
                    ),
                ),
            ),
        )
        val entries = expandArticleBodyEntries(blocks, listOf("list0"))
        assertTrue(entries.any { it is ArticleBodyLazyEntry.Text })
        assertTrue(entries.any { it is ArticleBodyLazyEntry.Image })
        assertTrue(entries.none { it is ArticleBodyLazyEntry.Whole })
    }

    @Test
    fun lookaheadSuspendsWhenIdleAndYieldsToVisibleHdr() {
        val flow = SourceGuard.readFamily("ui/article/ArticleInlineImageFlow.kt")
        val lookahead = KotlinAst.functionTail(flow, "ArticleInlineLookahead")
        assertFalse("没活时禁止定时轮询", lookahead.hasCode("delay("))
        assertTrue(lookahead.hasCode("snapshotFlow"))
        assertTrue(lookahead.hasCode("ArticleInlineDecodeGate.awaitPrefetchTurn()"))
        val body = SourceGuard.readFamily("ui/article/ArticleBodyImage.kt")
        assertTrue(
            "视口 HDR 解码须占优先权，屏外预取让路",
            body.hasCode("ArticleInlineDecodeGate.withVisibleHdrPriority"),
        )
        assertFalse(body.hasCode("ArticleInlineDecodeGate.isBusy()"))
    }

    @Test
    fun styledBlocksStayWholeSoTheyKeepTheirLook() {
        val image = SpanSegment.InlineImageSpan("https://example.com/a.avif")
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("标题"), image)),
            ArticleBlock.QuoteBlock(spans = listOf(SpanSegment.TextSpan("引用"), image)),
        )
        val entries = expandArticleBodyEntries(blocks, listOf("h", "q"))
        assertTrue(entries.all { it is ArticleBodyLazyEntry.Whole })
        assertFalse(articleBodyHasInlineImage(blocks))
    }

    @Test
    fun paragraphRowsCarryParagraphStyleAndEdges() {
        val paragraph = ArticleBlock.ParagraphBlock(
            spans = listOf(
                SpanSegment.TextSpan("前"),
                SpanSegment.InlineImageSpan("https://example.com/a.avif"),
                SpanSegment.TextSpan("后"),
            ),
            textAlign = 2,
            textIndent = 2f,
        )
        val texts = expandArticleBodyEntries(listOf(paragraph), listOf("p"))
            .filterIsInstance<ArticleBodyLazyEntry.Text>()
        assertEquals(2, texts.size)
        assertTrue(texts.all { it.paragraph == paragraph })
        assertTrue(texts.first().firstInBlock && !texts.first().lastInBlock)
        assertTrue(texts.last().lastInBlock && !texts.last().firstInBlock)
    }

    @Test
    fun textBetweenImagesSharesOneSelectionRow() {
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("标题"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("第一段"))),
            ArticleBlock.ParagraphBlock(
                spans = listOf(
                    SpanSegment.TextSpan("图前"),
                    SpanSegment.InlineImageSpan("https://example.com/a.avif"),
                    SpanSegment.InlineImageSpan("https://example.com/b.avif"),
                    SpanSegment.TextSpan("图后"),
                ),
            ),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("末段"))),
        )
        val rows = groupArticleBodyRows(expandArticleBodyEntries(blocks, listOf("h", "p1", "p2", "p3")))
        assertEquals(
            listOf("TextRun:3", "Image:0", "Image:1", "TextRun:2"),
            rows.map {
                when (it) {
                    is ArticleBodyLazyRow.TextRun -> "TextRun:${it.entries.size}"
                    is ArticleBodyLazyRow.Image -> "Image:${it.ordinal}"
                }
            },
        )
        assertEquals(rows.size, rows.map { it.lazyKey }.toSet().size)
    }

    @Test
    fun splitBodyTextRunsShareSelectionContainer() {
        val rows = KotlinAst.functionTail(SourceGuard.read("ui/article/ArticleBodyLazyRows.kt"), "articleSplitBodyItems")
        assertTrue("两图之间的文字须共用一份选区", rows.hasCode("is ArticleBodyLazyRow.TextRun -> item(") && rows.hasCode("SelectionContainer {"))
        assertFalse("图片行不进选区", KotlinAst.functionTail(SourceGuard.read("ui/article/ArticleBodyLazyRows.kt"), "ArticleBodyLazyImageRow").hasCode("SelectionContainer"))
    }
}
