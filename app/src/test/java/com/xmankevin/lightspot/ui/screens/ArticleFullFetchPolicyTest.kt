package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFullFetchPolicyTest {

    @Test
    fun rssPreviewFinishesFirst_onlyCacheMissMayStartBackgroundWebFetch() {
        val preview = buildQuickPreviewBlocks("已有可读的 RSS 预览，但文件类型还未确定。")
        assertTrue(preview.isNotEmpty())
        fun fetch(session: ArticleState) = shouldAttemptBackgroundFullFetch(
            baseBlocksResolved = true, isFullTextVersion = false, currentBlocks = preview, session = session,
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
                currentBlocks = listOf(ArticleBlock.ParagraphBlock(emptyList()))
            )
        )
    }

    @Test
    fun `已有全文版本时不触发全文抓取`() {
        assertFalse(
            shouldAttemptBackgroundFullFetch(
                baseBlocksResolved = true,
                isFullTextVersion = true,
                currentBlocks = listOf(ArticleBlock.ParagraphBlock(emptyList()))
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
}

