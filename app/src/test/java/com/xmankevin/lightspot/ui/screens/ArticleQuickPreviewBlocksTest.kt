package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleQuickPreviewBlocksTest {

    @Test
    fun `空文本不生成预览块`() {
        val blocks = buildQuickPreviewBlocks("")
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun `普通文本按行生成段落预览块且最多三段`() {
        val blocks = buildQuickPreviewBlocks("第一段\n第二段\n第三段\n第四段")
        assertEquals(3, blocks.size)
        val p1 = blocks[0] as ArticleBlock.ParagraphBlock
        val p2 = blocks[1] as ArticleBlock.ParagraphBlock
        val p3 = blocks[2] as ArticleBlock.ParagraphBlock
        assertEquals("第一段", (p1.spans.first() as SpanSegment.TextSpan).text)
        assertEquals("第二段", (p2.spans.first() as SpanSegment.TextSpan).text)
        assertEquals("第三段", (p3.spans.first() as SpanSegment.TextSpan).text)
    }
}

