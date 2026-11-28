package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ArticleBlockListKeysTest {

    @Test
    fun articleBlockStableKey_isStableForSameContent() {
        val block = ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan("hello"))
        )

        assertEquals(
            articleBlockStableKey(block, 3),
            articleBlockStableKey(block, 3)
        )
    }

    @Test
    fun articleBlockStableKey_distinguishesDifferentContentAtSameIndex() {
        val a = ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan("hello"))
        )
        val b = ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan("world"))
        )

        assertNotEquals(
            articleBlockStableKey(a, 2),
            articleBlockStableKey(b, 2)
        )
    }

    @Test
    fun buildArticleBlockStableKeys_keepsExistingKeyWhenDifferentBlockInsertedBeforeIt() {
        val a = ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan("hello"))
        )
        val b = ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan("world"))
        )
        val x = ArticleBlock.HeadingBlock(
            level = 2,
            spans = listOf(SpanSegment.TextSpan("title"))
        )

        val original = buildArticleBlockStableKeys(listOf(a, b))
        val inserted = buildArticleBlockStableKeys(listOf(x, a, b))

        assertEquals(original[0], inserted[1])
        assertEquals(original[1], inserted[2])
    }

    @Test
    fun computeInitialRenderBlockCount_对重内容应更保守() {
        val heavy = listOf(
            ArticleBlock.VideoBlock(url = "https://example.com/v.mp4"),
            ArticleBlock.ImageBlock(url = "https://example.com/a.jpg"),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p1"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p2"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p3"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p4"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p5"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("p6"))),
        )
        val light = List(8) {
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("l$it")))
        }

        val heavyCount = computeInitialRenderBlockCount(heavy)
        val lightCount = computeInitialRenderBlockCount(light)

        assertTrue("重内容首屏应不多于轻内容", heavyCount <= lightCount)
    }

    @Test
    fun computeInitialRenderBlockCount_应夹在合理范围内() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("a"))),
            ArticleBlock.ImageBlock(url = "https://example.com/i.jpg"),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("b")))
        )

        val count = computeInitialRenderBlockCount(blocks)
        assertTrue(count in 1..blocks.size)
    }
}
