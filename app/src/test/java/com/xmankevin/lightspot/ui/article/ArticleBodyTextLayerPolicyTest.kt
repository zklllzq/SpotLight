package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBodyTextLayerPolicyTest {

    private fun paragraph(chars: Int) = ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("字".repeat(chars))))
    private fun image(i: Int) = ArticleBlock.ImageBlock(url = "https://e.com/$i.jpg")

    @Test
    fun mediaAndInlineImageBlocksStayOutOfLayers() {
        val inlineImage = ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("a"), SpanSegment.InlineImageSpan("u")))
        assertNull(ArticleBodyTextLayerPolicy.textWeight(image(0)))
        assertNull(ArticleBodyTextLayerPolicy.textWeight(inlineImage))
        assertNull(ArticleBodyTextLayerPolicy.textWeight(ArticleBlock.VideoBlock(url = "v")))
        assertNull(ArticleBodyTextLayerPolicy.textWeight(ArticleBlock.MathBlock("x")))
        assertNull(ArticleBodyTextLayerPolicy.textWeight(ArticleBlock.QuoteBlock(spans = emptyList(), children = listOf(image(1)))))
        assertNull(
            ArticleBodyTextLayerPolicy.textWeight(
                ArticleBlock.ListBlock(false, listOf(ListItem(listOf(SpanSegment.TextSpan("a")), listOf(ListItem(listOf(SpanSegment.InlineImageSpan("u"))))))),
            ),
        )
        assertEquals(3, ArticleBodyTextLayerPolicy.textWeight(ArticleBlock.ListBlock(false, listOf(ListItem(listOf(SpanSegment.TextSpan("abc")))))))

        val blocks = listOf(paragraph(10), image(0), inlineImage, paragraph(10), paragraph(10))
        val segments = ArticleBodyTextLayerPolicy.segments(blocks)
        assertEquals(
            listOf(
                ArticleBodyLayerSegment(0, 1, true),
                ArticleBodyLayerSegment(1, 2, false),
                ArticleBodyLayerSegment(2, 3, false),
                ArticleBodyLayerSegment(3, 5, true),
            ),
            segments,
        )
    }

    @Test
    fun segmentsCoverEveryBlockOnceInOrder() {
        val blocks = (0 until 300).map { if (it % 7 == 3) image(it) else paragraph(37 * (it % 11) + 5) }
        val covered = ArticleBodyTextLayerPolicy.segments(blocks).flatMap { it.start until it.endExclusive }
        assertEquals(blocks.indices.toList(), covered)
    }

    /** 补块只续上最后一组或新开一组：前缀的分组在加长后不变，已挂上的块不会换组。 */
    @Test
    fun appendingBlocksNeverRegroupsEarlierBlocks() {
        val blocks = (0 until 400).map { if (it % 9 == 4) image(it) else paragraph(53 * (it % 13) + 1) }
        val full = ArticleBodyTextLayerPolicy.segments(blocks)
        val groupOfFull = IntArray(blocks.size).also { owner ->
            full.forEach { s -> for (i in s.start until s.endExclusive) owner[i] = s.start }
        }
        for (loaded in listOf(1, 5, 12, 24, 36, 60, 199, 333)) {
            ArticleBodyTextLayerPolicy.segments(blocks.subList(0, loaded)).forEach { s ->
                for (i in s.start until s.endExclusive) {
                    assertEquals("loaded=$loaded block=$i", groupOfFull[i], s.start)
                }
            }
        }
    }

    /** 最坏情况一：1000 个文字块。层数随正文字数增长，不随块数增长。 */
    @Test
    fun thousandTextBlocks_layerCountFollowsTextVolume() {
        val blocks = (0 until 1000).map { paragraph(120) }
        val segments = ArticleBodyTextLayerPolicy.segments(blocks)
        val totalChars = 1000 * 120
        assertTrue(segments.all { it.layered })
        assertTrue(segments.size <= totalChars / ArticleBodyTextLayerPolicy.GROUP_CHAR_BUDGET + 1)
        assertTrue(segments.all { it.endExclusive - it.start <= ArticleBodyTextLayerPolicy.GROUP_MAX_BLOCKS })
    }

    /** 最坏情况二：500 张图与文字逐个交替。图一律不套层；文字组数不超过文字块数，每组都只有一块。 */
    @Test
    fun fiveHundredImagesInterleaved_imagesNeverLayered() {
        val blocks = (0 until 1000).map { if (it % 2 == 0) image(it) else paragraph(80) }
        val segments = ArticleBodyTextLayerPolicy.segments(blocks)
        val layered = segments.filter { it.layered }
        assertEquals(500, layered.size)
        assertTrue(layered.all { it.endExclusive - it.start == 1 && blocks[it.start] is ArticleBlock.ParagraphBlock })
        assertFalse(segments.any { s -> s.layered && (s.start until s.endExclusive).any { blocks[it] is ArticleBlock.ImageBlock } })
    }

    @Test
    fun overBudgetBlockStillGetsItsOwnGroup() {
        val segments = ArticleBodyTextLayerPolicy.segments(listOf(paragraph(5000), paragraph(10)))
        assertEquals(listOf(ArticleBodyLayerSegment(0, 1, true), ArticleBodyLayerSegment(1, 2, true)), segments)
    }
}
