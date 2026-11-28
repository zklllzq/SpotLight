package com.xmankevin.lightspot.data.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddedArticleDataPolicyTest {

    private val sentence = "这是一段用来凑够字数的正文，它描述了台风过后温室里发生的一切。"
    private val longText = (1..30).joinToString("\n") { "$sentence 第${it}段。" }
    private val longHtml = (1..30).joinToString("") { "<p>$sentence 第${it}段。</p>" }

    private fun doc(head: String, body: String = "<div id=\"root\"></div>") =
        Jsoup.parse("<html><head>$head</head><body>$body</body></html>")

    @Test
    fun jsonLd_articleBody_isSplitIntoParagraphs() {
        val json = """{"@context":"https://schema.org","@type":"BlogPosting","articleBody":${quote(longText)}}"""
        val html = EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/ld+json">$json</script>"""))
        assertNotNull(html)
        assertTrue(html!!.startsWith("<p>"))
        assertEquals(30, Regex("<p>").findAll(html).count())
    }

    @Test
    fun jsonLd_graphWithArticleNode_isFound() {
        val json = """{"@graph":[{"@type":"WebSite"},{"@type":["Thing","NewsArticle"],"articleBody":${quote(longText)}}]}"""
        assertNotNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/ld+json">$json</script>""")))
    }

    @Test
    fun jsonLd_shortArticleBody_isRejectedAsExcerpt() {
        val json = """{"@type":"Article","articleBody":"只是一句导语。"}"""
        assertNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/ld+json">$json</script>""")))
    }

    @Test
    fun jsonLd_nonArticleType_isIgnored() {
        val json = """{"@type":"Product","articleBody":${quote(longText)}}"""
        assertNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/ld+json">$json</script>""")))
    }

    @Test
    fun nextData_pickLongestHtmlBodyField() {
        val json = """{"props":{"pageProps":{"post":{"title":"x","contentHtml":${quote(longHtml)},"excerpt":"<p>短</p>"}}}}"""
        val html = EmbeddedArticleDataPolicy.extractHtml(
            doc("""<script id="__NEXT_DATA__" type="application/json">$json</script>"""),
        )
        assertEquals(longHtml, html)
    }

    @Test
    fun stateBlob_plainTextBodyWithoutBlockTags_isIgnored() {
        val json = """{"post":{"body":${quote(longText.replace("\n", " "))}}}"""
        assertNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/json">$json</script>""")))
    }

    @Test
    fun nuxtPureJsonAssignment_isRead() {
        val json = """{"data":[{"content":${quote(longHtml)}}]}"""
        val html = EmbeddedArticleDataPolicy.extractHtml(doc("<script>window.__NUXT__=$json;</script>"))
        assertEquals(longHtml, html)
    }

    @Test
    fun nuxtFunctionWrapper_isAbandoned() {
        val html = EmbeddedArticleDataPolicy.extractHtml(
            doc("""<script>window.__NUXT__=(function(a){return {content:"${longHtml.replace("\"", "'")}"}}(1));</script>"""),
        )
        assertNull(html)
    }

    @Test
    fun brokenJson_neverThrows() {
        assertNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/json">{"a":</script>""")))
        assertNull(EmbeddedArticleDataPolicy.extractHtml(doc("""<script type="application/ld+json"></script>""")))
    }

    @Test
    fun doesNotMutateDocument() {
        val d = doc("""<script type="application/ld+json">{"@type":"Article","articleBody":${quote(longText)}}</script>""")
        val before = d.outerHtml()
        EmbeddedArticleDataPolicy.extractHtml(d)
        assertEquals(before, d.outerHtml())
    }

    private fun quote(text: String): String =
        "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}
