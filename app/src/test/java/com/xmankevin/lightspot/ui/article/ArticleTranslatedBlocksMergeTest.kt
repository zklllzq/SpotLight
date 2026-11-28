package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleTranslatedBlocksMerge
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleTranslatedBlocksMergeTest {

    @Test
    fun merge_keepsImageBetweenTranslatedParagraphs_andUsesTranslatedCaption() {
        val original = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Before image."))),
            ArticleBlock.ImageBlock(
                url = "https://cdn.example.com/car.jpg",
                caption = "The Ford is curvy. Credit: Photographer",
            ),
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("LMDh"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("After image."))),
        )
        val translated = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("图片前的译文。"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("福特轮廓圆润。来源：摄影师"))),
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("LMDh"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("图片后的译文。"))),
        )
        val merged = ArticleTranslatedBlocksMerge.merge(original, translated)
        assertEquals(4, merged.size)
        assertTrue(merged[0] is ArticleBlock.ParagraphBlock)
        assertEquals("图片前的译文。", (merged[0] as ArticleBlock.ParagraphBlock).spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text })
        val img = merged[1] as ArticleBlock.ImageBlock
        assertEquals("https://cdn.example.com/car.jpg", img.url)
        assertEquals("福特轮廓圆润。来源：摄影师", img.caption)
        assertTrue(merged[2] is ArticleBlock.HeadingBlock)
        assertTrue(merged[3] is ArticleBlock.ParagraphBlock)
    }

    @Test
    fun merge_blankOriginalBlockDoesNotConsumeTranslatedQueue() {
        // 原文空白段不消耗译文队列：否则其后所有块错位，尾部块轮空回退成英文原文
        val original = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("First paragraph."))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(" "))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Second paragraph."))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Third paragraph."))),
        )
        val translated = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("第一段译文。"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("第二段译文。"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("第三段译文。"))),
        )
        val merged = ArticleTranslatedBlocksMerge.merge(original, translated)
        assertEquals(4, merged.size)
        fun text(b: ArticleBlock) =
            (b as ArticleBlock.ParagraphBlock).spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertEquals("第一段译文。", text(merged[0]))
        assertEquals(" ", text(merged[1]))
        assertEquals("第二段译文。", text(merged[2]))
        assertEquals("第三段译文。", text(merged[3]))
    }

    @Test
    fun merge_keepsOriginalBlocksWhenTranslatedQueueRunsOut() {
        // 部分成功/结构错位时译文队列比原文短：剩余原文块必须原样保留，禁止从界面消失
        val original = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("First paragraph."))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Second paragraph."))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Third paragraph."))),
        )
        val translated = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("第一段译文。"))),
        )
        val merged = ArticleTranslatedBlocksMerge.merge(original, translated)
        assertEquals(3, merged.size)
        fun text(b: ArticleBlock) =
            (b as ArticleBlock.ParagraphBlock).spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertEquals("第一段译文。", text(merged[0]))
        assertEquals("Second paragraph.", text(merged[1]))
        assertEquals("Third paragraph.", text(merged[2]))
    }

    @Test
    fun merge_keepsVideoAndDoesNotDropTrailingText() {
        val original = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Intro"))),
            ArticleBlock.VideoBlock(url = "https://cdn.example.com/v.mp4"),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Outro"))),
        )
        val translated = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("引言"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("视频"))),
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("结尾"))),
        )
        val merged = ArticleTranslatedBlocksMerge.merge(original, translated)
        assertEquals(3, merged.size)
        assertTrue(merged[1] is ArticleBlock.VideoBlock)
        assertEquals("https://cdn.example.com/v.mp4", (merged[1] as ArticleBlock.VideoBlock).url)
        assertEquals(
            "结尾",
            (merged[2] as ArticleBlock.ParagraphBlock).spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text },
        )
    }
}
