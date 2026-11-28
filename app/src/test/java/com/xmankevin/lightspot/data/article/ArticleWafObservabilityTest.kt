package com.xmankevin.lightspot.data.article

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ArticleWafObservabilityTest {

    @Before
    fun setUp() {
        ArticleWafObservability.resetForTests()
    }

    @After
    fun tearDown() {
        ArticleWafObservability.resetForTests()
    }

    @Test
    fun cookieReuseRate_usesOnlyDecidedOriginResponses() {
        ArticleWafObservability.recordCookieReuseAttempt(ARTICLE)
        ArticleWafObservability.recordCookieReuseSuccess(ARTICLE)
        ArticleWafObservability.recordCookieReuseAttempt(ARTICLE)
        ArticleWafObservability.recordCookieReuseRejected(ARTICLE)
        ArticleWafObservability.recordCookieReuseAttempt(ARTICLE)
        ArticleWafObservability.recordCookieReuseOtherFailure(ARTICLE)

        assertEquals(3, ArticleWafObservability.cookieReuseAttemptCount.get())
        assertEquals(1, ArticleWafObservability.cookieReuseOtherFailureCount.get())
        assertEquals(50.0, ArticleWafObservability.cookieReuseHitRatePercent() ?: -1.0, 0.001)
    }

    @Test
    fun cookieReuseRate_isUnknownBeforeOriginDecision() {
        ArticleWafObservability.recordCookieReuseAttempt(ARTICLE)
        ArticleWafObservability.recordCookieReuseOtherFailure(ARTICLE)

        assertNull(ArticleWafObservability.cookieReuseHitRatePercent())
    }

    @Test
    fun webViewMetrics_distinguishTokenImportedAndMissing() {
        ArticleWafObservability.recordWebViewAttempt(ARTICLE)
        ArticleWafObservability.recordWebViewResolved(ARTICLE, tokenImported = true)
        ArticleWafObservability.recordWebViewAttempt(OTHER_ARTICLE)
        ArticleWafObservability.recordWebViewResolved(OTHER_ARTICLE, tokenImported = false)
        ArticleWafObservability.recordWebViewAttempt(THIRD_ARTICLE)
        ArticleWafObservability.recordWebViewFailed(THIRD_ARTICLE)

        assertEquals(3, ArticleWafObservability.webViewAttemptCount.get())
        assertEquals(2, ArticleWafObservability.webViewSuccessCount.get())
        assertEquals(1, ArticleWafObservability.webViewFailureCount.get())
        assertEquals(1, ArticleWafObservability.tokenImportedCount.get())
        assertEquals(1, ArticleWafObservability.tokenMissingCount.get())
        assertEquals(200.0 / 3.0, ArticleWafObservability.webViewSuccessRatePercent() ?: -1.0, 0.001)
    }

    @Test
    fun browserDomInadequate_countsByReasonWithoutAffectingCookieRate() {
        ArticleWafObservability.recordBrowserDomInadequate(ARTICLE, reason = "quality_rejected")
        ArticleWafObservability.recordBrowserDomInadequate(ARTICLE, reason = "no_blocks")
        ArticleWafObservability.recordBrowserDomInadequate(ARTICLE, reason = "challenge_blank")

        assertEquals(3, ArticleWafObservability.browserDomInadequateCount.get())
        assertNull(ArticleWafObservability.cookieReuseHitRatePercent())
        assertNull(ArticleWafObservability.tokenFallbackHitRatePercent())
    }

    @Test
    fun tokenFallbackRate_usesOnlyTerminalOutcomes() {
        ArticleWafObservability.recordTokenFallbackAttempt(ARTICLE)
        ArticleWafObservability.recordTokenFallbackSuccess(ARTICLE)
        ArticleWafObservability.recordTokenFallbackAttempt(OTHER_ARTICLE)
        ArticleWafObservability.recordTokenFallbackFailure(OTHER_ARTICLE)
        // 无 token 可兜底：只记失败，不计入 attempt。
        ArticleWafObservability.recordTokenFallbackFailure(THIRD_ARTICLE)

        assertEquals(2, ArticleWafObservability.tokenFallbackAttemptCount.get())
        assertEquals(1, ArticleWafObservability.tokenFallbackSuccessCount.get())
        assertEquals(2, ArticleWafObservability.tokenFallbackFailureCount.get())
        assertEquals(100.0 / 3.0, ArticleWafObservability.tokenFallbackHitRatePercent() ?: -1.0, 0.001)
    }

    @Test
    fun tokenFallbackRate_isUnknownBeforeTerminalOutcome() {
        ArticleWafObservability.recordTokenFallbackAttempt(ARTICLE)
        assertNull(ArticleWafObservability.tokenFallbackHitRatePercent())
    }

    private companion object {
        const val ARTICLE = "https://arstechnica.com/example/"
        const val OTHER_ARTICLE = "https://www.theverge.com/example/"
        const val THIRD_ARTICLE = "https://example.org/article/"
    }
}
