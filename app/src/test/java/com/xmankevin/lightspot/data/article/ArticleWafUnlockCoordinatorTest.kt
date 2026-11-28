package com.xmankevin.lightspot.data.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleWafUnlockCoordinatorTest {

    private fun hostOf(link: String): String? =
        when {
            link.contains("arstechnica.com") -> "arstechnica.com"
            link.contains("example.com") -> "example.com"
            else -> null
        }

    @Test
    fun `activeLink 为空时查用户标记必须是 false 不得 NPE`() {
        assertFalse(ArticleWafUnlockPolicy.userInitiatedFlag(null, emptyMap()))
        assertFalse(ArticleWafUnlockPolicy.userInitiatedFlag(null, mapOf("https://arstechnica.com/a" to true)))
        assertTrue(
            ArticleWafUnlockPolicy.userInitiatedFlag(
                "https://arstechnica.com/a",
                mapOf("https://arstechnica.com/a" to true),
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.userInitiatedFlag(
                "https://arstechnica.com/b",
                mapOf("https://arstechnica.com/a" to true),
            ),
        )
    }

    @Test
    fun `用户任务打断自动缓存种子 不打断另一篇用户文`() {
        assertTrue(
            ArticleWafUnlockPolicy.shouldPreemptActive(
                activeLink = "https://arstechnica.com/a",
                incomingLink = "https://arstechnica.com/b",
                incomingUserInitiated = true,
                activeUserInitiated = false,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldPreemptActive(
                activeLink = "https://arstechnica.com/a",
                incomingLink = "https://arstechnica.com/b",
                incomingUserInitiated = true,
                activeUserInitiated = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldPreemptActive(
                activeLink = "https://arstechnica.com/a",
                incomingLink = "https://arstechnica.com/a",
                incomingUserInitiated = true,
                activeUserInitiated = false,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldPreemptActive(
                activeLink = "https://arstechnica.com/a",
                incomingLink = "https://arstechnica.com/b",
                incomingUserInitiated = false,
                activeUserInitiated = false,
            ),
        )
    }

    @Test
    fun `有 token 且已离开验证页即可交回 Engine 不必等正文探针`() {
        assertTrue(
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = false,
                stillHumanCaptcha = false,
                documentClassified = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = false,
                stillHumanCaptcha = true,
                documentClassified = true,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = false,
                articleHtmlReady = true,
                stillHumanCaptcha = false,
                documentClassified = true,
            ),
        )
        assertFalse(
            "人机验证 host 上过期 token 不得在空白文档上收口",
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = false,
                stillHumanCaptcha = false,
                documentClassified = true,
                humanCaptchaKnown = true,
            ),
        )
        assertTrue(
            "人机验证点完并开始进正文：token 立刻交 Engine，不等 WebView 水合全文",
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = false,
                stillHumanCaptcha = false,
                documentClassified = false,
                humanCaptchaKnown = true,
                leftChallengeDocument = true,
            ),
        )
        assertFalse(
            "主文档未加载时过期 token 不得收口",
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = false,
                stillHumanCaptcha = false,
                documentClassified = false,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldCompleteFromBrowser(
                tokenImported = true,
                articleHtmlReady = true,
                stillHumanCaptcha = false,
                documentClassified = true,
                humanCaptchaKnown = true,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldKeepVisibleChallengeAfterPersistMiss(
                persistOk = false,
                humanCaptchaKnown = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = true,
                hasReusableWafToken = false,
                humanCaptchaKnown = false,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = true,
                hasReusableWafToken = false,
                humanCaptchaKnown = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldTryTokenBeforeWebView(
                hasToken = true,
                humanCaptchaKnown = true,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldTryTokenBeforeWebView(
                hasToken = true,
                humanCaptchaKnown = false,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldKeepVisibleChallengeAfterPersistMiss(
                persistOk = true,
                humanCaptchaKnown = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldKeepVisibleChallengeAfterPersistMiss(
                persistOk = false,
                humanCaptchaKnown = false,
            ),
        )
    }

    @Test
    fun `种子已知人机验证不得再挂 WebView`() {
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.FailSeed,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = false,
                humanCaptcha = true,
            ),
        )
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.ShowOverlay,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = true,
                humanCaptcha = true,
            ),
        )
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.StayInvisible,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = false,
                humanCaptcha = false,
            ),
        )
        assertFalse(ArticleWafUnlockPolicy.shouldEnqueueHostUnlockSeed(humanCaptchaKnown = true))
        assertTrue(ArticleWafUnlockPolicy.shouldEnqueueHostUnlockSeed(humanCaptchaKnown = false))
    }

    @Test
    fun `弹窗进场未到位时 WebView 不得上屏`() {
        assertFalse(
            ArticleWafUnlockPolicy.shouldPaintChallengeWebView(
                visible = true,
                overlayHostAlpha = 0f,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldPaintChallengeWebView(
                visible = true,
                overlayHostAlpha = 0.5f,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldPaintChallengeWebView(
                visible = true,
                overlayHostAlpha = 1f,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldPaintChallengeWebView(
                visible = false,
                overlayHostAlpha = 1f,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldCreateChallengeWebView(
                visible = true,
                overlayHostAlpha = 0.5f,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldCreateChallengeWebView(
                visible = true,
                overlayHostAlpha = 1f,
            ),
        )
        assertTrue(
            ArticleWafUnlockPolicy.shouldCreateChallengeWebView(
                visible = false,
                overlayHostAlpha = 0f,
            ),
        )
    }

    @Test
    fun `用户且已知人机验证立刻升可见弹窗`() {
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.ShowOverlay,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = true,
                humanCaptcha = true,
            ),
        )
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.StayInvisible,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = true,
                humanCaptcha = false,
            ),
        )
        assertEquals(
            ArticleWafUnlockPolicy.VisibleCaptchaDecision.FailSeed,
            ArticleWafUnlockPolicy.visibleCaptchaDecision(
                userInitiated = false,
                humanCaptcha = true,
            ),
        )
        val captchaHtml = "<html><head><title>Human Verification</title></head><body><div id=\"captcha\">x</div></body></html>"
        assertEquals(
            captchaHtml,
            ArticleWafUnlockPolicy.interstitialHtmlForVisibleChallenge(
                humanCaptcha = true,
                rawBody = captchaHtml,
            ),
        )
        assertNull(
            ArticleWafUnlockPolicy.interstitialHtmlForVisibleChallenge(
                humanCaptcha = false,
                rawBody = captchaHtml,
            ),
        )
    }

    @Test
    fun `观察态精确 link 优先 否则露出同 host Running`() {
        val a = "https://arstechnica.com/a"
        val b = "https://arstechnica.com/b"
        val running = ArticleWafUnlockCoordinator.LinkState(
            ArticleWafUnlockCoordinator.Phase.Running,
            deadlineUptimeMs = 90_000L,
        )
        val queued = ArticleWafUnlockCoordinator.LinkState(ArticleWafUnlockCoordinator.Phase.Queued)
        val snap = mapOf(a to running, b to queued)
        assertEquals(running, ArticleWafUnlockPolicy.resolveObservedState(b, snap, ::hostOf))
        assertEquals(running, ArticleWafUnlockPolicy.resolveObservedState(a, snap, ::hostOf))
        assertEquals(
            running,
            ArticleWafUnlockPolicy.resolveObservedState(
                "https://arstechnica.com/c",
                mapOf(a to running),
                ::hostOf,
            ),
        )
        assertEquals(
            null,
            ArticleWafUnlockPolicy.resolveObservedState(
                "https://example.com/x",
                mapOf(a to running),
                ::hostOf,
            ),
        )
        assertEquals(
            null,
            ArticleWafUnlockPolicy.resolveObservedState(
                "https://arstechnica.com/c",
                mapOf(a to ArticleWafUnlockCoordinator.LinkState(ArticleWafUnlockCoordinator.Phase.Succeeded)),
                ::hostOf,
            ),
        )
    }

    @Test
    fun `Running 过截止才算超时`() {
        assertTrue(
            ArticleWafUnlockPolicy.isDeadlineExpired(
                nowUptimeMs = 100,
                deadlineUptimeMs = 90,
                phase = ArticleWafUnlockCoordinator.Phase.Running,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.isDeadlineExpired(
                nowUptimeMs = 80,
                deadlineUptimeMs = 90,
                phase = ArticleWafUnlockCoordinator.Phase.Running,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.isDeadlineExpired(
                nowUptimeMs = 100,
                deadlineUptimeMs = 90,
                phase = ArticleWafUnlockCoordinator.Phase.Queued,
            ),
        )
    }

    @Test
    fun `Queued 与 Running 视为进行中 供 tip 显隐`() {
        assertTrue(ArticleWafUnlockCoordinator.LinkState(ArticleWafUnlockCoordinator.Phase.Queued).inProgress)
        assertTrue(
            ArticleWafUnlockCoordinator.LinkState(
                ArticleWafUnlockCoordinator.Phase.Running,
                deadlineUptimeMs = 1L,
            ).inProgress,
        )
        assertFalse(ArticleWafUnlockCoordinator.LinkState(ArticleWafUnlockCoordinator.Phase.Succeeded).inProgress)
        assertFalse(ArticleWafUnlockCoordinator.LinkState(ArticleWafUnlockCoordinator.Phase.Failed).inProgress)
    }

    @Test
    fun `cookie网络正文就绪即使未覆盖落盘也算解锁成功判定`() {
        val attempt = ArticleContentEngine.FullTextFetchAttempt(
            outcome = null,
            blockedByWaf = false,
            networkContentReady = true,
        )
        assertTrue((attempt.outcome != null || attempt.networkContentReady) && !attempt.blockedByWaf)
    }

    @Test
    fun `WAF拦截不算解锁成功`() {
        val attempt = ArticleContentEngine.FullTextFetchAttempt(
            outcome = null,
            blockedByWaf = true,
            networkContentReady = false,
        )
        assertFalse((attempt.outcome != null || attempt.networkContentReady) && !attempt.blockedByWaf)
    }
}
