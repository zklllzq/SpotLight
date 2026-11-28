package com.xmankevin.lightspot.data.source

import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.data.article.withWafTokenCookie
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
class WafTokenCookieStoreTest {

    @Before
    fun setUp() {
        WafTokenCookieStore.clearForTests()
    }

    @After
    fun tearDown() {
        WafTokenCookieStore.clearForTests()
    }

    @Test
    fun importsOnlyWafTokenFromWebViewCookieHeader() {
        val imported = WafTokenCookieStore.importFromWebView(
            ARS_ARTICLE,
            "session=private; aws-waf-token=proof-token; tracking=ignored",
            nowMs = NOW,
        )

        assertTrue(imported)
        assertEquals(
            "aws-waf-token=proof-token",
            WafTokenCookieStore.cookieHeaderFor(ARS_ARTICLE, nowMs = NOW),
        )
    }

    @Test
    fun exactHostIsolation_doesNotShareAcrossRssSourcesOrSubdomains() {
        WafTokenCookieStore.importFromWebView(
            ARS_ARTICLE,
            "aws-waf-token=ars-token",
            nowMs = NOW,
        )

        assertNull(WafTokenCookieStore.cookieHeaderFor(OTHER_SOURCE_ARTICLE, nowMs = NOW))
        assertNull(WafTokenCookieStore.cookieHeaderFor(ARS_SUBDOMAIN_ARTICLE, nowMs = NOW))
    }

    @Test
    fun tokenExpiresAndIsRemoved() {
        WafTokenCookieStore.importFromWebView(
            ARS_ARTICLE,
            "aws-waf-token=proof-token",
            nowMs = NOW,
        )

        assertNull(WafTokenCookieStore.cookieHeaderFor(ARS_ARTICLE, nowMs = NOW + 31 * 60_000L))
    }

    @Test
    fun interceptorMergesTokenWithoutOverwritingExistingCookies() {
        WafTokenCookieStore.importFromWebView(
            ARS_ARTICLE,
            "aws-waf-token=proof-token",
            nowMs = System.currentTimeMillis(),
        )
        val request = Request.Builder()
            .url(ARS_ARTICLE)
            .header("Cookie", "reader_theme=dark")
            .build()

        val resolved = withWafTokenCookie(request)

        assertEquals("reader_theme=dark; aws-waf-token=proof-token", resolved.header("Cookie"))
    }

    @Test
    fun interceptorDoesNotOverrideCallerWafToken() {
        WafTokenCookieStore.importFromWebView(
            ARS_ARTICLE,
            "aws-waf-token=stored-token",
            nowMs = System.currentTimeMillis(),
        )
        val request = Request.Builder()
            .url(ARS_ARTICLE)
            .header("Cookie", "aws-waf-token=caller-token")
            .build()

        val resolved = withWafTokenCookie(request)

        assertEquals("aws-waf-token=caller-token", resolved.header("Cookie"))
    }

    @Test
    fun malformedOrMissingTokenIsRejected() {
        assertFalse(WafTokenCookieStore.importFromWebView(ARS_ARTICLE, "session=only", nowMs = NOW))
        assertFalse(WafTokenCookieStore.importFromWebView("not a url", "aws-waf-token=x", nowMs = NOW))
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val ARS_ARTICLE = "https://arstechnica.com/gadgets/example/"
        const val ARS_SUBDOMAIN_ARTICLE = "https://news.arstechnica.com/example/"
        const val OTHER_SOURCE_ARTICLE = "https://www.theverge.com/example/"
    }
}
