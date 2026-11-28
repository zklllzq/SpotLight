package com.xmankevin.lightspot.data.article

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientRenderedShellPolicyTest {

    private fun wrap(html: String) = "<base href=\"https://example.com/\">$html"

    @Test
    fun emptyRootWithModuleScript_isShell() {
        val doc = Jsoup.parse(
            """<html><head><meta name="description" content="一段描述"><script type="module" src="/a.js"></script></head>
               <body><noscript>请开启 JavaScript</noscript><div id="root"></div></body></html>""",
        )
        val page = ClientRenderedShellPolicy.inspect(doc, ::wrap)
        assertNotNull(page)
        assertNull(page!!.embeddedBodyHtml)
    }

    @Test
    fun serverRenderedArticle_isNotShell() {
        val text = "正文内容。".repeat(80)
        val doc = Jsoup.parse("<html><body><article><p>$text</p></article><script src=\"/a.js\"></script></body></html>")
        assertNull(ClientRenderedShellPolicy.inspect(doc, ::wrap))
    }

    @Test
    fun pageWithoutScript_isNotShell() {
        assertNull(ClientRenderedShellPolicy.inspect(Jsoup.parse("<html><body></body></html>"), ::wrap))
    }

    @Test
    fun shellWithEmbeddedJsonLd_carriesWrappedBody() {
        val text = (1..40).joinToString("\\n") { "第${it}段，这里是足够长的一段正文内容用来通过最小字数门槛。" }
        val doc = Jsoup.parse(
            """<html><head><script type="application/ld+json">{"@type":"Article","articleBody":"$text"}</script></head>
               <body><div id="root"></div></body></html>""",
        )
        val page = ClientRenderedShellPolicy.inspect(doc, ::wrap)
        assertNotNull(page)
        val html = page!!.embeddedBodyHtml
        assertNotNull(html)
        assertTrue(html!!.startsWith("<base href=\"https://example.com/\"><article><p>"))
    }

    @Test
    fun scriptAndNoscriptTextDoesNotCountAsVisible() {
        val doc = Jsoup.parse(
            "<html><body><script>${"x".repeat(5000)}</script><noscript>${"y".repeat(500)}</noscript></body></html>",
        )
        assertEquals(0, ClientRenderedShellPolicy.visibleTextLength(doc))
        assertFalse(ClientRenderedShellPolicy.visibleTextLength(doc) >= ClientRenderedShellPolicy.ShellVisibleTextMaxChars)
    }

    @Test
    fun browserOnlyStatuses_areBotBlocksNotRealFailures() {
        listOf(403, 429, 503).forEach { assertTrue(ClientRenderedShellPolicy.isBrowserOnlyHttpStatus(it)) }
        listOf(200, 301, 401, 404, 410, 500, 502).forEach {
            assertFalse(ClientRenderedShellPolicy.isBrowserOnlyHttpStatus(it))
        }
    }
}
