package com.xmankevin.lightspot.data.source

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.article.withDefaultWebHeaders
class WebScraperHeadersTest {

    @Test
    fun defaults_doNotDuplicateCallerBrowserUserAgent() {
        val callerUa = "caller-browser-ua"
        val request = Request.Builder()
            .url("https://arstechnica.com/example/")
            .header("User-Agent", callerUa)
            .build()

        val resolved = withDefaultWebHeaders(request)

        assertEquals(listOf(callerUa), resolved.headers("User-Agent"))
        assertEquals("text/html,application/xhtml+xml", resolved.header("Accept"))
        assertEquals("en-US,en;q=0.9", resolved.header("Accept-Language"))
    }

    @Test
    fun defaults_supplySingleBrowserUserAgentWhenCallerHasNone() {
        val request = Request.Builder()
            .url("https://arstechnica.com/example/")
            .build()

        val resolved = withDefaultWebHeaders(request)

        assertEquals(listOf(ARTICLE_BROWSER_USER_AGENT), resolved.headers("User-Agent"))
    }
}
