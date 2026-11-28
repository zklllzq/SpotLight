package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource

class ArticleBlocksTranslationSourceTest {

    @Test
    fun `全文 blocks 明显长于摘要时应优先 blocks`() {
        val article = FeedItem(
            title = "t",
            link = "https://example.com/a",
            description = "短摘要".repeat(10),
            pubDate = "",
            source = "s",
        )
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(SpanSegment.TextSpan(text = "长".repeat(500)))
            )
        )
        assertTrue(
            ArticleBlocksTranslationSource.shouldPreferBlocksForTranslation(
                article,
                blocks,
                ArticleBlocksTranslationSource.toPlainText(blocks).length,
            )
        )
    }

    @Test
    fun `段落与链接导出为 HTML`() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(
                    SpanSegment.TextSpan(text = "见 "),
                    SpanSegment.TextSpan(text = "文档", link = "https://ex.com/d"),
                )
            )
        )
        val html = ArticleBlocksTranslationSource.toHtml(blocks)
        assertTrue(html.contains("<p>"))
        assertTrue(html.contains("""href="https://ex.com/d""""))
    }
}
