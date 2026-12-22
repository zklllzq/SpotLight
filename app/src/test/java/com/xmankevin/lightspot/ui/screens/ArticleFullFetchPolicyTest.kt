package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFullFetchPolicyTest {

    @Test
    fun rssPreviewFinishesFirst_onlyCacheMissMayStartBackgroundWebFetch() {
        val preview = buildQuickPreviewBlocks("已有可读的 RSS 预览，但文件类型还未确定。")
        assertTrue(preview.isNotEmpty())
        fun fetch(session: ArticleState) = shouldAttemptBackgroundFullFetch(
            baseBlocksResolved = true, isFullTextVersion = false, currentBlocks = preview, title = "标题", session = session,
        )
        val checking = ArticleState(openingBodyCachePending = true)
        assertFalse(fetch(checking))
        val resolved = checking.copy(openingBodyCachePending = false)
        assertFalse(fetch(resolved.copy(fileBody = ArticleFileBody.PdfLoading(true))))
        assertFalse(fetch(resolved.copy(fileBody = ArticleFileBody.PdfReady("content://local/document"))))
        assertFalse(fetch(resolved.copy(preloadedBlocksSettled = true)))
        assertFalse(fetch(resolved.copy(wafUnlockInProgress = true)))
        assertTrue(fetch(resolved))
    }

    @Test
    fun `基础块未解析完成时不触发全文抓取`() {
        assertFalse(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = false,
                isFullTextVersion = false,
                title = "标题",
                currentBlocks = listOf(ArticleBlock.ParagraphBlock(emptyList()))
            )
        )
    }

    @Test
    fun `标成全文但只有短预览时仍要补全文`() {
        assertTrue(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = true,
                title = "标题",
                currentBlocks = listOf(ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan("只有导语。"))))
            )
        )
    }

    @Test
    fun `已经是完整正文时不再补全文`() {
        val paragraph = "这是一段足够长的正文，用来确认完整文章不会在打开时再抓一次。".repeat(8)
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("标题"))),
            ArticleBlock.ImageBlock(url = "https://img.example/a.jpg"),
        ) + List(6) { ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan(paragraph))) }
        assertFalse(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = true,
                title = "标题",
                currentBlocks = blocks,
            )
        )
    }

    @Test
    fun `单图无文本时仍允许全文抓取（RSS缩略图场景）`() {
        // 修复前：任何 ImageBlock 直接 return false；修复后：需结合文本量判断
        assertTrue(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = false,
                title = "标题",
                currentBlocks = listOf(ArticleBlock.ImageBlock(url = "https://a.b/c.jpg"))
            )
        )
    }

    @Test
    fun `图片加丰富文本时仍触发全文抓取 直到命中全文标记`() {
        assertTrue(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = false,
                title = "标题",
                currentBlocks = listOf(
                    ArticleBlock.ImageBlock(url = "https://a.b/c.jpg")
                )
            )
        )
    }

    @Test
    fun `仅文本基础块时允许后台全文抓取`() {
        assertTrue(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = false,
                title = "标题",
                currentBlocks = listOf(ArticleBlock.ParagraphBlock(emptyList()))
            )
        )
    }

    @Test
    fun `空块列表时在基础块已解析后仍触发全文抓取`() {
        assertTrue(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = false,
                title = "标题",
                currentBlocks = emptyList()
            )
        )
    }

    @Test
    fun `浏览器解锁产出不合格但已握有 token 时带 token 重试一次`() {
        assertTrue(
            shouldRetryFullTextWithWafToken(alreadyRetried = false, hasReusableWafToken = true)
        )
    }

    @Test
    fun `没有可复用 token 时不重试 直接判定解锁失败`() {
        assertFalse(
            shouldRetryFullTextWithWafToken(alreadyRetried = false, hasReusableWafToken = false)
        )
    }

    @Test
    fun `已重试过时不再重试 避免 WebView 与 OkHttp 互相触发`() {
        assertFalse(
            shouldRetryFullTextWithWafToken(alreadyRetried = true, hasReusableWafToken = true)
        )
    }

    @Test
    fun `判断是否已完整时按文章标题计分，与开篇合并同一口径`() {
        val paragraph = "标题命中时这份正文就够完整，不该再补抓一次全文。".repeat(20)
        val blocks = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("哈苏新机发布会全记录"))),
        ) + List(5) { ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan(paragraph))) }
        fun fetch(title: String?) = shouldAttemptBackgroundFullFetch(
            baseBlocksResolved = true, isFullTextVersion = true, currentBlocks = blocks, title = title,
        )
        assertFalse(fetch("哈苏新机发布会全记录"))
        assertTrue(fetch(null))
    }
}
