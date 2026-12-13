package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleBodyReadabilityPolicy.hasContent
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.DefinitionItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyIllustration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentKeyTest {
    @Test
    fun metadataAndShellAreNotPreviewButShortTextAndMediaAre() {
        val metadata = buildQuickPreviewBlocks(
            "Article URL: https://example.org/a\nComments URL: https://example.org/discuss\nPoints: 45\n# Comments: 12",
        )
        assertFalse(hasContent(metadata, "报道"))
        assertFalse(hasContent(listOf(ArticleBlock.ParagraphBlock(listOf(
            SpanSegment.TextSpan("Article URL：https://example.org/a Comments URL: https://example.org/b Points: 7 Comments: 4"),
        ))), "报道"))
        assertEquals(
            buildQuickPreviewBlocks("已开通。"),
            buildQuickPreviewBlocks("Article URL: <a href='https://example.org'>查看原文</a>\nComments URL: 讨论\n已开通。"),
        )
        assertFalse(hasContent(buildQuickPreviewBlocks("请启用 JavaScript"), "报道"))
        assertFalse(hasContent(buildQuickPreviewBlocks("https://example.org/"), "报道"))
        assertFalse(hasContent(buildQuickPreviewBlocks("报道"), "报道"))
        assertTrue(hasContent(metadata + buildQuickPreviewBlocks("已开通。"), "报道"))
        assertTrue(hasContent(buildQuickPreviewBlocks("详见 https://example.org"), "报道"))
        assertTrue(hasContent(listOf(ArticleBlock.ImageBlock("https://example.org/a.jpg")), "报道"))
        assertTrue(hasContent(listOf(
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.InlineImageSpan("https://example.org/b.jpg"))),
        ), "报道"))
    }

    @Test
    fun rssEnvelopeDoesNotBecomeBodyWhenWrappedOrDecorated() {
        val url = "https://example.org/discussion"
        val label = listOf(SpanSegment.TextSpan("Article\u00a0"), SpanSegment.TextSpan("URL：", bold = true))
        val link = listOf(SpanSegment.TextSpan("点此查看", link = url), SpanSegment.LinkDecorationSpan("↗", url))
        val score = listOf(SpanSegment.TextSpan("▲ 22 points • # Comments：7"))
        val metadata = listOf(
            ArticleBlock.QuoteBlock(emptyList(), children = listOf(
                ArticleBlock.ListBlock(false, listOf(ListItem(label, children = listOf(ListItem(link))))),
            )),
            ArticleBlock.DefinitionListBlock(listOf(DefinitionItem(label, listOf(link, score)))),
            ArticleBlock.TableBlock(listOf(TableRow(listOf(TableCell(label), TableCell(link))))),
            ArticleBlock.CollapsibleBlock("Comments URL", listOf(ArticleBlock.ParagraphBlock(link))),
            ArticleBlock.ParagraphBlock(label + link),
            ArticleBlock.ParagraphBlock(listOf(SpanSegment.LinkDecorationSpan("🔗"))),
            ArticleBlock.DividerBlock,
        )
        metadata.forEach { assertFalse(it.toString(), hasContent(listOf(it), "标题")) }
        assertFalse(hasContent(metadata, "标题"))
        assertFalse(hasContent(buildQuickPreviewBlocks(
            "【Article&nbsp;URL】 → example.org/a\n• Comments\u200bURL: $url ↗\n# Comments: 1,234",
        ), "标题"))
        assertFalse(hasContent(buildQuickPreviewBlocks("Article\nURL：\n$url"), "标题"))
        assertFalse(hasContent(buildQuickPreviewBlocks("🔗 ▲ | • → ↗️ —"), "标题"))
        val news = listOf(SpanSegment.TextSpan("已恢复。", link = url))
        assertTrue(hasContent(metadata + ArticleBlock.ListBlock(false, listOf(ListItem(news))), "标题"))
        assertTrue(hasContent(listOf(ArticleBlock.QuoteBlock(news)), "标题"))
        assertTrue(hasContent(listOf(ArticleBlock.TableBlock(listOf(TableRow(listOf(TableCell(news)))))), "标题"))
        assertTrue(hasContent(buildQuickPreviewBlocks("42"), "标题"))
    }

    @Test
    fun noEmptyOrFailureBeforeLastSourceSettles() {
        val done = ArticleState(preloadedBlocksSettled = true)
        fun key(state: ArticleState, pending: Boolean = false, translation: Boolean = false) =
            buildArticleContentKey(
                "test", true, false, null, false,
                settled = articleBodySettled(state, pending, translation),
                failed = state.bodyLoadFailed,
            ).substringBefore('_')
        assertEquals("loading", key(ArticleState()))
        assertEquals("loading", key(done, pending = true))
        assertEquals("loading", key(done, translation = true))
        assertEquals("loading", key(done.copy(isArticleReloading = true)))
        val failed = done.copy(bodyLoadFailed = true)
        assertEquals("loading", key(failed.copy(wafUnlockInProgress = true)))
        assertEquals("loading", key(failed, pending = true))
        assertEquals("empty", key(done))
        assertEquals("failed", key(failed))
        val preview = buildQuickPreviewBlocks("今天起恢复通车")
        assertTrue(buildArticleContentKey("test", true, false, preview, false, settled = false, failed = true)
            .startsWith("blocks_"))
    }

    @Test
    fun onlyPdfFirstDrawReleasesPageAndTerminalFailuresAreStatic() {
        fun page(body: ArticleFileBody?, drawn: Boolean = false, failed: Boolean = false) =
            articleEmptyPage("file_pdf_1", body, drawn, failed)
        val ready = ArticleFileBody.PdfReady("content://local/test")
        for (body in listOf(null, ArticleFileBody.PdfLoading(), ArticleFileBody.PdfLoading(true), ready)) {
            assertEquals(UnifiedEmptyIllustration.Loading, page(body)?.illustration)
            assertEquals("正在加载 PDF", page(body)?.text)
            assertEquals(page(body), articleEmptyPage("file_pdf_loading_1", body, false, false))
        }
        val download = page(ArticleFileBody.PdfLoading(false))
        assertEquals(UnifiedEmptyIllustration.Loading, download?.illustration)
        assertEquals("正在下载并加载 PDF 文件", download?.text)
        assertEquals(null, page(ready, drawn = true))
        assertEquals(UnifiedEmptyIllustration.Failed, page(ready, failed = true)?.illustration)
        assertEquals(UnifiedEmptyIllustration.Failed,
            articleEmptyPage("file_failed_1", ArticleFileBody.PdfFailed, false, false)?.illustration)
        assertEquals(UnifiedEmptyIllustration.Empty, articleEmptyPage("empty_1", null, false, false)?.illustration)
        assertEquals(UnifiedEmptyIllustration.Failed, articleEmptyPage("failed_1", null, false, false)?.illustration)
        assertEquals(null, articleEmptyPage("blocks_1_false", null, false, false))
    }

    @Test
    fun `翻译待加载时应返回 translation_pending`() {
        val link = "https://example.com/a"
        val key = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = true,
            blocks = null,
            usingTranslatedBody = false
        )
        assertEquals("translation_pending_${link.hashCode()}", key)
    }

    @Test
    fun `磁盘水合与进场错峰不亮灯且不提前挂载正文`() {
        val link = "https://example.com/hydr"
        val cached = buildQuickPreviewBlocks("已开通。")
        val holds = listOf(
            buildArticleContentKey(link, true, false, null, false, cachePending = true),
            buildArticleContentKey(link, true, false, cached, true, translationDiskHydrationPending = true),
            buildArticleContentKey(link, true, false, cached, false, heavyReady = false),
            buildArticleContentKey(link, true, false, cached, true, browserPending = true, heavyReady = false),
        )
        holds.forEach { key ->
            assertEquals("overlay_enter_hold_${link.hashCode()}", key)
            assertEquals(null, articleEmptyPage(key, null, false, false))
        }
        val ready = buildArticleContentKey(link, true, false, cached, true)
        assertEquals("blocks_${link.hashCode()}_true", ready)
        assertEquals(null, articleEmptyPage(ready, null, false, false))
        val miss = buildArticleContentKey(link, true, false, null, false, heavyReady = false)
        assertEquals(UnifiedEmptyIllustration.Loading, articleEmptyPage(miss, null, false, false)?.illustration)
    }

    @Test
    fun browserProgressAndFailureOnlyReplaceAnEmptyBody() {
        val preview = buildQuickPreviewBlocks("真实预览")
        val loading = buildArticleContentKey("a", true, false, null, false, browserPending = true)
        assertTrue(loading.startsWith("browser_loading_"))
        val render = articleEmptyPage(loading, null, false, false, browserRemainingSeconds = 9, clientRender = true)
        assertEquals(UnifiedEmptyIllustration.Loading, render?.illustration)
        assertEquals("正在渲染原网页并加载全文，预计还需 9 秒", render?.text)
        assertEquals("正在通过源站验证并加载全文，请稍候", articleEmptyPage(loading, null, false, false)?.text)
        // 可读摘要保留在屏上，网页渲染期间和失败后都不被空页盖住（登记表 V-44）。
        val shown = buildArticleContentKey("a", true, false, preview, false, browserPending = true)
        assertTrue(shown.startsWith("blocks_"))
        assertEquals(null, articleEmptyPage(shown, null, false, false))
        val failure = buildArticleContentKey("a", true, false, null, false, settled = true, failed = true)
        assertEquals(UnifiedEmptyIllustration.Failed, articleEmptyPage(failure, null, false, false)?.illustration)
        assertEquals(loading, buildArticleContentKey("a", true, false, null, false, clientRenderFailed = true))
        assertEquals(failure, buildArticleContentKey("a", true, false, null, false, settled = true, clientRenderFailed = true))
        assertEquals(shown, buildArticleContentKey("a", true, false, preview, false, clientRenderFailed = true))
        assertEquals(shown, buildArticleContentKey("a", true, false, preview, false, settled = true, clientRenderFailed = true))
    }

    @Test
    fun browserProgressOnlyBindsToEmptyPageAndHeavyGateStaysConnected() {
        val screen = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreen.kt"), "ArticleScreen")
        val list = KotlinAst.function(KotlinAst.parseMain("ui/article/ArticleBlockList.kt"), "ArticleBlockList")
        val page = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenPlaceholders.kt"), "articleEmptyPage")
        val body = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenAnimatedBody.kt"), "ArticleScreenAnimatedBody")
        assertEquals(0, KotlinAst.callCount(list, "UnifiedTipBanner"))
        assertEquals(0, KotlinAst.callCount(list, "UnifiedTip"))
        assertEquals(1, KotlinAst.callCount(page, "articleFullTextUnlockTipText"))
        assertTrue(screen.text.hasCode("heavyReady = effectiveHeavy"))
        assertTrue(screen.text.hasCode("browserPending = wafUnlockInProgress"))
        assertTrue(screen.text.hasCode("currentSession?.openingBodyCachePending"))
        val overlay = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenAnimatedBody.kt"), "ArticleEmptyPageOverlay")
        // 倒计时只在空页面浮层里读取，每秒刷新不重组整个正文。
        assertTrue(body.text.hasCode("browserRemainingSeconds = wafRemainingSeconds.takeIf { wafUnlockInProgress }"))
        assertEquals(0, KotlinAst.referenceCount(body, "intValue"))
        assertTrue(overlay.text.hasCode("browserRemainingSeconds = browserRemainingSeconds?.intValue ?: 0"))
        assertTrue(body.text.hasCode("clientRender = uiState.article.wafUnlockClientRender"))
    }

    @Test
    fun `同链接同译文态时不同列表实例应得到相同 key`() {
        val link = "https://example.com/b"
        val blocksA = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(SpanSegment.TextSpan(text = "same content"))
            )
        )
        val blocksB = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(SpanSegment.TextSpan(text = "same content"))
            )
        )

        val keyA = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocksA,
            usingTranslatedBody = false
        )
        val keyB = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocksB,
            usingTranslatedBody = false
        )

        assertEquals(keyA, keyB)
    }

    @Test
    fun `不同 blocks 数量应得到相同 key，避免 Crossfade 闪烁`() {
        val link = "https://example.com/d"
        val smallBlocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "a")))
        )
        val largeBlocks = List(25) {
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "block $it")))
        }

        val keySmall = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = smallBlocks,
            usingTranslatedBody = false
        )
        val keyLarge = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = largeBlocks,
            usingTranslatedBody = false
        )

        assertEquals(keySmall, keyLarge)
    }

    @Test
    fun `摘要阶段与全文就绪阶段应得到相同 blocks key 以原地 diff`() {
        val link = "https://example.com/fullflip"
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "x")))
        )
        val keyPartial = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false,
            browserPending = true,
        )
        val keyFull = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false,
        )
        assertEquals(keyPartial, keyFull)
    }

    @Test
    fun `译文态切换应改变 blocks key`() {
        val link = "https://example.com/c"
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "x")))
        )
        val keyOrig = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false
        )
        val keyTranslated = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = true
        )
        assertNotEquals(keyOrig, keyTranslated)
    }
}
