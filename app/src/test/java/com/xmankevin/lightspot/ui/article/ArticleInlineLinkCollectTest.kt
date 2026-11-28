package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.collectInlineArticleLinks
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleInlineLinkCollectTest {

    @Test
    fun `段落内 https 链接应被收集`() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(
                    SpanSegment.TextSpan(text = "参见", link = "https://example.com/a")
                )
            )
        )
        assertEquals(setOf("https://example.com/a"), collectInlineArticleLinks(blocks))
    }

    @Test
    fun `列表与引用内链接应被收集`() {
        val blocks = listOf(
            ArticleBlock.QuoteBlock(
                spans = emptyList(),
                children = listOf(
                    ArticleBlock.ParagraphBlock(
                        spans = listOf(SpanSegment.TextSpan(text = "x", link = "https://b.com"))
                    )
                )
            )
        )
        assertTrue(collectInlineArticleLinks(blocks).contains("https://b.com"))
    }
}
