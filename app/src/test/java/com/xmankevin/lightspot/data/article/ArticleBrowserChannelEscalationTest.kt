package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBrowserChannelEscalationTest {

    private fun paragraph(text: String) = ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text)))

    @Test
    fun rssFullBody_doesNotEscalate() {
        val blocks = (1..12).map { paragraph("这是 RSS 自带的完整正文第${it}段，内容足够长，描述了事件的来龙去脉与各方回应。") }
        assertFalse(ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(blocks, "标题"))
    }

    @Test
    fun summaryOnly_escalates() {
        val blocks = listOf(paragraph("一句摘要，告诉你发生了什么，但没有展开细节。"), paragraph("Article URL: https://example.com"))
        assertTrue(ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(blocks, "标题"))
        assertTrue(ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(emptyList(), "标题"))
    }

    @Test
    fun pdfUrl_detectedForInAppViewer() {
        assertTrue(ArticleWafUnlockPolicy.isPdfArticleUrl("https://example.com/paper.pdf"))
        assertTrue(ArticleWafUnlockPolicy.isPdfArticleUrl("https://example.com/a.PDF?x=1"))
        assertFalse(ArticleWafUnlockPolicy.isPdfArticleUrl("https://example.com/story.htm"))
        assertTrue(ArticleWafUnlockPolicy.isPdfContentType("application/pdf"))
        assertTrue(ArticleWafUnlockPolicy.isPdfContentType("application/pdf; charset=binary"))
        assertFalse(ArticleWafUnlockPolicy.isPdfContentType("text/html"))
    }

    @Test
    fun escalateUsesScoreOnly_notRejectReasonOr() {
        // 旧逻辑：rejectReason != null || score < 80 —— rejectReason 会单独强行 escalate。
        // 现逻辑：只认 CurrentFullBodyMinScore（产品已确认的质量门分数）。
        val full = (1..12).map { paragraph("这是 RSS 自带的完整正文第${it}段，内容足够长，描述了事件的来龙去脉与各方回应。") }
        assertFalse(ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(full, "标题"))
        val thin = listOf(paragraph("短"), paragraph("也短"))
        assertTrue(ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(thin, "标题"))
    }
}
