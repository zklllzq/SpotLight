package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ReadableTranslatedBlocksTest {
    private fun paragraph(text: String) = listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text))))

    @Test
    fun resolvedTranslationWinsAndUnreadableFallsBackToPreloaded() {
        val resolved = paragraph("研究发现睡眠不足会削弱记忆巩固。")
        val preloaded = paragraph("预载的译文正文，同样可以阅读。")
        assertSame(resolved, readableTranslatedBlocks(resolved, preloaded, "睡眠研究"))
        assertSame(preloaded, readableTranslatedBlocks(paragraph("睡眠研究"), preloaded, "睡眠研究"))
        assertSame(preloaded, readableTranslatedBlocks(null, preloaded, "睡眠研究"))
    }

    @Test
    fun nothingReadableIsNullSoThePageTreatsItAsAFailedTranslation() {
        assertNull(readableTranslatedBlocks(emptyList(), paragraph("睡眠研究"), "睡眠研究"))
        assertNull(readableTranslatedBlocks(null, null, "睡眠研究"))
    }
}
