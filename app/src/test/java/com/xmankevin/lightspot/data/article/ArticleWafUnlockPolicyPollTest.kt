package com.xmankevin.lightspot.data.article

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ArticleWafUnlockPolicyPollTest {

    @Before
    fun resetStores() {
        WafHumanCaptchaHostStore.clearForTests()
        runBlocking { WafChallengeHostRegistry.clearForTests() }
    }

    @After
    fun clearStores() {
        WafHumanCaptchaHostStore.clearForTests()
        runBlocking { WafChallengeHostRegistry.clearForTests() }
    }

    @Test
    fun nonHtml_endsVisibleChallenge() {
        assertTrue(
            ArticleWafUnlockPolicy.shouldEndVisibleChallengeForNonHtml(
                mimeType = "application/pdf",
                mainResourceUrl = "https://example.com/doc",
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldEndVisibleChallengeForNonHtml(
                mimeType = null,
                mainResourceUrl = "https://example.com/a.pdf",
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldEndVisibleChallengeForNonHtml(
                mimeType = "text/html",
                mainResourceUrl = "https://example.com/a",
            ),
        )
    }

    @Test
    fun diagnosticShell_isNotArticleAndFailsPoll() = runBlocking {
        val html = """
            <html><body><h1>BootError</h1><p>wasm.gz failed to download</p></body></html>
        """.trimIndent()
        assertTrue(ArticleWafUnlockPolicy.isClientRenderDiagnosticShell(html))
        assertFalse(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
        // 硬标记：外包再长的营销正文也不能当文章。
        val spaShell = """
            <html><body><article>${"正文段落。".repeat(200)}</article>
            <pre>BootError: Fetching unkernel-up.wasm.gz failed: network error
            The kernel could not be downloaded. Copy diagnostics</pre></body></html>
        """.trimIndent()
        assertTrue(ArticleWafUnlockPolicy.isClientRenderDiagnosticShell(spaShell))
        val round = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = "https://example.com/spa",
                textLength = 40,
                snippet = html,
                html = html,
                tokenImported = false,
                alreadyRequestedVisible = false,
                mainDocumentLoaded = true,
            ),
        )
        assertTrue(round.failAsClientRender)
        assertFalse(round.complete)
    }

    @Test
    fun challengePage_isNotAcceptedAsArticle() {
        val html = """
            <html><body>
            <script src="https://token.awswaf.com/challenge.js"></script>
            <div id="challenge-container"></div>
            ${"x".repeat(2_100)}
            </body></html>
        """.trimIndent()

        assertFalse(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
    }

    @Test
    fun humanVerificationPage_isNotAcceptedAsArticle() {
        val html = """
            <html><head><title>Human Verification</title></head>
            <body>
            <script>window.awsWafCookieDomainList = []; window.gokuProps = {};</script>
            <div id="captcha">${"x".repeat(2_100)}</div>
            </body></html>
        """.trimIndent()
        assertFalse(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
    }

    @Test
    fun resolvedArticleWithWafScriptsInHead_isAccepted() {
        val html = """
            <html><head>
            <script>window.awsWafCookieDomainList = []; window.gokuProps = {};</script>
            <script src="https://token.awswaf.com/challenge.js"></script>
            </head><body><article class="post-content">
            <p>${"Article body. ".repeat(180)}</p>
            </article></body></html>
        """.trimIndent()
        assertFalse(ArticleWafUnlockPolicy.isWafInterstitialDocument(html))
        assertTrue(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
        assertFalse(
            ArticleWafUnlockPolicy.isNetworkChallengeResponse(
                statusCode = 200,
                wafActionHeader = null,
                rawBody = html,
            ),
        )
    }

    @Test
    fun captchaHeader_isStillNetworkChallengeEvenWithShortBody() {
        assertTrue(
            ArticleWafUnlockPolicy.isNetworkChallengeResponse(
                statusCode = 405,
                wafActionHeader = "captcha",
                rawBody = "<html><body>verify</body></html>",
            ),
        )
    }

    @Test
    fun documentClassified_articleTextDoesNotWaitForPageFinished() {
        val html = """
            <html><body><article class="post-content">
            <p>${"Article body. ".repeat(180)}</p>
            </article></body></html>
        """.trimIndent()
        assertTrue(
            ArticleWafUnlockPolicy.isDocumentClassified(
                mainDocumentLoaded = false,
                textLength = ArticleWafUnlockPolicy.ArticleReadyTextLength,
                snippet = null,
                html = html,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.isDocumentClassified(
                mainDocumentLoaded = false,
                textLength = -1,
                snippet = "\n",
                html = null,
            ),
        )
    }

    @Test
    fun resolvedArticleDom_isAccepted() {
        val html = """
            <html><body><article class="post-content">
            <p>${"Article body. ".repeat(180)}</p>
            </article></body></html>
        """.trimIndent()

        assertTrue(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
    }

    @Test
    fun `爱范儿类正文容器也可通过验收 不再只认 Ars`() {
        val html = """
            <html><body><article class="c-article-content">
            <p>${"范儿正文段落内容。".repeat(250)}</p>
            </article></body></html>
        """.trimIndent()

        assertTrue(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
    }

    @Test
    fun `无正文元素时不视为就绪`() {
        assertFalse(ArticleWafUnlockPolicy.isArticleTextReady(textLength = -1, previousTextLength = -1))
    }

    @Test
    fun `正文骨架刚出现时不视为就绪 避免采到渐进渲染中途的 DOM`() {
        assertFalse(ArticleWafUnlockPolicy.isArticleTextReady(textLength = 120, previousTextLength = -1))
        assertFalse(ArticleWafUnlockPolicy.isArticleTextReady(textLength = 900, previousTextLength = 300))
    }

    @Test
    fun `正文文本量充足时立即就绪`() {
        assertTrue(
            ArticleWafUnlockPolicy.isArticleTextReady(
                textLength = ArticleWafUnlockPolicy.ArticleReadyTextLength,
                previousTextLength = 800,
            ),
        )
    }

    @Test
    fun `短文章长度连续两轮不再增长时视为就绪`() {
        assertTrue(
            ArticleWafUnlockPolicy.isArticleTextReady(
                textLength = ArticleWafUnlockPolicy.ArticleStableTextLength,
                previousTextLength = ArticleWafUnlockPolicy.ArticleStableTextLength,
            ),
        )
    }

    @Test
    fun `长度停滞但仍低于最小阈值时不就绪`() {
        assertFalse(ArticleWafUnlockPolicy.isArticleTextReady(textLength = 120, previousTextLength = 120))
    }

    @Test
    fun shouldSampleDocumentHtml_usesSnippetNotCallerBoolean() {
        assertTrue(
            ArticleWafUnlockPolicy.shouldSampleDocumentHtml(
                tokenImported = true,
                snippet = "<title>Article</title>",
                textLength = -1,
                previousTextLength = -1,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldSampleDocumentHtml(
                tokenImported = true,
                snippet = "<title>Human Verification</title>\n<div id=\"captcha\">aws waf</div>",
                textLength = -1,
                previousTextLength = -1,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldSampleDocumentHtml(
                tokenImported = false,
                snippet = null,
                textLength = ArticleWafUnlockPolicy.ArticleReadyTextLength,
                previousTextLength = 0,
            ),
        )
    }

    @Test
    fun interpretPoll_marksStoreAndRequestsVisibleOnHumanCaptcha() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/a/"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = 80,
                snippet = "<title>Human Verification</title>\n<div id=\"captcha\">aws waf</div>",
                html = null,
                tokenImported = false,
                alreadyRequestedVisible = false,
                mainDocumentLoaded = true,
            ),
        )
        assertTrue(result.requestVisible)
        assertFalse(result.complete)
        assertTrue(WafHumanCaptchaHostStore.isMarked(url))
    }

    @Test
    fun interpretPoll_tokenWithoutCaptchaCompletes() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/b/"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = 80,
                snippet = "<title>Article</title>",
                html = null,
                tokenImported = true,
                alreadyRequestedVisible = false,
                mainDocumentLoaded = true,
            ),
        )
        assertTrue(result.complete)
        assertTrue(result.tokenImportedForComplete)
        assertFalse(result.requestVisible)
    }

    @Test
    fun interpretPoll_staleTokenOnKnownHumanCaptchaHostDoesNotComplete() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/stale-token/"
        WafHumanCaptchaHostStore.mark(url)
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = 80,
                snippet = "<title>Article</title>",
                html = null,
                tokenImported = true,
                alreadyRequestedVisible = true,
                mainDocumentLoaded = true,
            ),
        )
        assertFalse(result.complete)
        assertFalse(result.tokenImportedForComplete)
        assertFalse(result.requestVisible)
    }

    @Test
    fun interpretPoll_humanCaptchaTokenAfterLeavingChallengeCompletes() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/after-captcha/"
        WafHumanCaptchaHostStore.mark(url)
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = -1,
                snippet = "<title>Human Verification</title>\n<div id=\"captcha\">aws waf</div>",
                html = null,
                tokenImported = true,
                alreadyRequestedVisible = true,
                mainDocumentLoaded = false,
                leftChallengeDocument = true,
            ),
        )
        assertTrue(result.complete)
        assertTrue(result.tokenImportedForComplete)
        assertFalse(result.requestVisible)
    }

    @Test
    fun interpretPoll_tokenBeforePageLoadDoesNotComplete() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/unloaded/"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = -1,
                snippet = "\n",
                html = null,
                tokenImported = true,
                alreadyRequestedVisible = false,
                mainDocumentLoaded = false,
            ),
        )
        assertFalse(result.complete)
        assertFalse(result.requestVisible)
    }

    @Test
    fun interpretPoll_humanCaptchaHostCompletesOnlyWithArticleHtml() = runBlocking {
        val url = "https://arstechnica.com/gadgets/2026/01/solved/"
        WafHumanCaptchaHostStore.mark(url)
        val html = """
            <html><body><article class="post-content">
            <p>${"Article body. ".repeat(180)}</p>
            </article></body></html>
        """.trimIndent()
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = ArticleWafUnlockPolicy.ArticleReadyTextLength,
                snippet = null,
                html = html,
                tokenImported = true,
                alreadyRequestedVisible = true,
                mainDocumentLoaded = true,
            ),
        )
        assertTrue(result.complete)
        assertTrue(ArticleWafUnlockPolicy.isBrowserResolvedArticleHtml(html))
    }

    private fun turnstilePoll(url: String, elapsedMs: Long) = ArticleWafUnlockPolicy.PollRoundInput(
        articleUrl = url,
        textLength = -1,
        snippet = "Just a moment...\n<div class=\"main-content\"></div>\n${WafChallengeDetector.CLOUDFLARE_TURNSTILE_MARKER}",
        html = null,
        tokenImported = false,
        alreadyRequestedVisible = false,
        mainDocumentLoaded = true,
        elapsedMs = elapsedMs,
    )

    @Test
    fun interpretPoll_cloudflareTurnstile_staysSilentWithinAutoSolveGrace() = runBlocking {
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            turnstilePoll("https://forums.example.com/t/a", ArticleWafUnlockPolicy.CloudflareAutoSolveGraceMs - 1),
        )
        assertFalse(result.requestVisible)
        assertFalse(result.complete)
    }

    @Test
    fun interpretPoll_cloudflareTurnstile_upgradesToVisibleAfterGrace() = runBlocking {
        val url = "https://forums.example.com/t/b"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            turnstilePoll(url, ArticleWafUnlockPolicy.CloudflareAutoSolveGraceMs),
        )
        assertTrue(result.requestVisible)
        assertFalse(result.complete)
        assertTrue(WafHumanCaptchaHostStore.isMarked(url))
    }

    @Test
    fun interpretPoll_turnstileGoneAfterLeavingChallengeDocument_doesNotRequestVisible() = runBlocking {
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            turnstilePoll("https://forums.example.com/t/c", 30_000L).copy(leftChallengeDocument = true),
        )
        assertFalse(result.requestVisible)
    }

    @Test
    fun interpretPoll_turnstileInsideRenderedArticle_doesNotRequestVisible() = runBlocking {
        val url = "https://forums.example.com/t/comment-turnstile"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            turnstilePoll(url, 30_000L).copy(textLength = ArticleWafUnlockPolicy.ArticleStableTextLength),
        )
        assertFalse(result.requestVisible)
        assertFalse(WafHumanCaptchaHostStore.isMarked(url))
    }

    @Test
    fun snippetScript_reportsTurnstileControlsWithTheSharedMarker() {
        assertTrue(ArticleWafUnlockPolicy.CAPTCHA_SNIPPET_SCRIPT.contains("cf-turnstile-response"))
        assertTrue(ArticleWafUnlockPolicy.CAPTCHA_SNIPPET_SCRIPT.contains(WafChallengeDetector.CLOUDFLARE_TURNSTILE_MARKER))
    }

    @Test
    fun interpretPoll_dataDomeCaptchaWidget_requestsVisibleImmediately() = runBlocking {
        val url = "https://www.news.example.com/a/datadome"
        val result = ArticleWafUnlockPolicy.interpretPollRound(
            ArticleWafUnlockPolicy.PollRoundInput(
                articleUrl = url,
                textLength = -1,
                snippet = "news.example.com\n<div></div>\n${WafChallengeDetector.HUMAN_CAPTCHA_WIDGET_MARKER}",
                html = null,
                tokenImported = false,
                alreadyRequestedVisible = false,
                mainDocumentLoaded = true,
            ),
        )
        assertTrue(result.requestVisible)
        assertFalse(result.complete)
    }

    @Test
    fun snippetScript_reportsDataDomeCaptchaIframe() {
        assertTrue(ArticleWafUnlockPolicy.CAPTCHA_SNIPPET_SCRIPT.contains("${WafChallengeDetector.DATADOME_CHALLENGE_HOST}/captcha"))
        assertTrue(ArticleWafUnlockPolicy.CAPTCHA_SNIPPET_SCRIPT.contains(WafChallengeDetector.HUMAN_CAPTCHA_WIDGET_MARKER))
    }

    @Test
    fun directPdfUrl_isNonHtmlArticle() {
        assertTrue(
            ArticleWafUnlockPolicy.isDirectNonHtmlArticleUrl(
                "http://www.johngustafson.net/pdfs/BeatingFloatingPoint.pdf",
            ),
        )
        assertTrue(ArticleWafUnlockPolicy.isNonHtmlContentType("application/pdf"))
        assertFalse(ArticleWafUnlockPolicy.isDirectNonHtmlArticleUrl("https://example.com/post/1"))
        assertFalse(ArticleWafUnlockPolicy.isNonHtmlContentType("text/html; charset=utf-8"))
    }

}
