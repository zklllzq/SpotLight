package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.article.readabilityBlocksIfBothFail
import com.xmankevin.lightspot.data.parser.ArticleContentQualityReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RssFeedReadingTest {

    private fun parse(xml: String, source: String, feedUrl: String) =
        runBlocking { parseRss(xml, source, feedUrl) }

    @Test
    fun contentEncodedReplacesShortDescription() {
        val xml = """
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
            <channel><item>
            <title>爱范儿全文</title>
            <link>https://www.ifanr.com/1701692</link>
            <description><![CDATA[<p>导语只有一句。</p><p><img src="https://s3.ifanr.com/lead.jpg"></p>]]></description>
            <content:encoded><![CDATA[<p><img src="https://s3.ifanr.com/hero.jpg"></p><p>第一段正文。</p><p>第二段正文。</p><p>第三段正文。</p><p>第四段正文。</p><p>第五段正文。</p>]]></content:encoded>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "爱范儿", "https://www.ifanr.com/feed").single()
        val html = item.descriptionHtml.orEmpty()
        assertTrue(html, html.contains("第五段正文"))
        assertTrue(html.contains("hero.jpg"))
    }

    @Test
    fun everySourceCopiesBodyImageUrls() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>爱范儿</title>
            <link>https://www.ifanr.com/a</link>
            <description><![CDATA[<img src="https://img.example/1.jpg"><img src="https://img.example/2.jpg">]]></description>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "爱范儿", "https://www.ifanr.com/feed").single()
        assertEquals(listOf("https://img.example/1.jpg", "https://img.example/2.jpg"), item.imageUrls)
        assertEquals("https://img.example/1.jpg", item.imageUrl)
    }

    @Test
    fun audioEnclosureIsNotUsedAsCover() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>声音</title>
            <link>https://example.com/a</link>
            <enclosure url="https://cdn.example/a.mp3" type="audio/mpeg"/>
            <description><![CDATA[<img src="https://cdn.example/cover.jpg">]]></description>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "播客", "https://example.com/feed").single()
        assertEquals("https://cdn.example/cover.jpg", item.imageUrl)
    }

    @Test
    fun untypedEnclosureStaysImage() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>图</title>
            <link>https://example.com/a</link>
            <enclosure url="https://cdn.example/plain.jpg"/>
            <description>没有正文图</description>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "源", "https://example.com/feed").single()
        assertEquals("https://cdn.example/plain.jpg", item.imageUrl)
    }

    @Test
    fun imageEnclosureAfterBodyStillWinsCover() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>附件封面</title>
            <link>https://example.com/a</link>
            <description><![CDATA[<img src="https://cdn.example/body.jpg">]]></description>
            <enclosure url="https://cdn.example/cover.jpg" type="image/jpeg"/>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "源", "https://example.com/feed").single()
        assertEquals("https://cdn.example/cover.jpg", item.imageUrl)
        assertEquals(listOf("https://cdn.example/body.jpg"), item.imageUrls)
    }

    @Test
    fun relativeBaseHrefMatchesArticleParsing() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>基准</title>
            <link>https://example.com/news/a</link>
            <description><![CDATA[<base href="/"><img src="img/a.jpg">]]></description>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "源", "https://example.com/feed").single()
        assertEquals("https://example.com/img/a.jpg", item.imageUrls.single())
        assertEquals("https://example.com/img/a.jpg", item.imageUrl)
    }

    @Test
    fun absoluteImageUrlIsUnchanged() {
        val resolved = resolveRssImageUrl("https://cdn.example/a.jpg", "https://base.example/", "https://example.com/a")
        assertEquals("https://cdn.example/a.jpg", resolved)
    }

    @Test
    fun relativeImageUsesArticleLink() {
        val xml = """
            <rss version="2.0"><channel><item>
            <title>相对</title>
            <link>https://example.com/news/a</link>
            <description><![CDATA[<img src="/photos/a.jpg">]]></description>
            </item></channel></rss>
        """.trimIndent()
        val item = parse(xml, "源", "https://example.com/feed").single()
        assertEquals("https://example.com/photos/a.jpg", item.imageUrls.single())
    }

    @Test
    fun emptyRssDoesNotInventItems() {
        val xml = """<rss version="2.0"><channel><title>空</title></channel></rss>"""
        assertTrue(parse(xml, "空", "https://example.com/feed").isEmpty())
    }

    @Test
    fun rdfUsesLibraryItems() {
        val xml = """
            <?xml version="1.0"?>
            <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/">
              <channel rdf:about="https://example.com/">
                <title>RDF</title>
                <link>https://example.com/</link>
                <description>d</description>
              </channel>
              <item rdf:about="https://example.com/a">
                <title>一条</title>
                <link>https://example.com/a</link>
                <description>正文</description>
              </item>
            </rdf:RDF>
        """.trimIndent()
        val items = parse(xml, "订阅名", "https://example.com/rdf")
        assertEquals(1, items.size)
        assertEquals("一条", items.single().title)
        assertEquals("https://example.com/a", items.single().link)
        assertEquals("订阅名", items.single().source)
        assertEquals("https://example.com/rdf", items.single().sourceUrl)
    }

    @Test
    fun jsonFeedMapsItems() {
        val json = """
            {"version":"https://jsonfeed.org/version/1.1","title":"J","items":[
              {"id":"1","url":"https://example.com/j","title":"JSON","content_html":"<p>hi</p><img src=\"https://cdn.example/j.jpg\">","date_published":"2026-01-01T00:00:00Z"}
            ]}
        """.trimIndent()
        val item = parse(json, "JSON源", "https://example.com/feed.json").single()
        assertEquals("JSON", item.title)
        assertEquals("https://example.com/j", item.link)
        assertEquals("https://cdn.example/j.jpg", item.imageUrls.single())
        assertEquals("JSON源", item.source)
    }

    @Test
    fun jsonFeedHtmlOnlyStillHasSummary() {
        val json = """
            {"version":"https://jsonfeed.org/version/1","items":[
              {"id":"1","url":"https://example.com/j?a=1&b=2","title":"只有 HTML","content_html":"<p>正文摘要</p>"}
            ]}
        """.trimIndent()
        val item = parse(json, "JSON源", "https://example.com/feed.json").single()
        assertEquals("正文摘要", item.description)
        assertEquals("https://example.com/j?a=1&b=2", item.link)
    }

    @Test
    fun jsonFeedTitleDecodesEscapes() {
        val json = """{"version":"https://jsonfeed.org/version/1.1","items":[{"title":"条目"}],"title":"\u4e2d\u6587 \"源\""}"""
        assertEquals("中文 \"源\"", RssFeedTitleFetch.titleFromDocument(json))
    }

    @Test
    fun oEmbedJsonIsNotAFeedCandidate() {
        val html = """
            <html><head>
            <link rel="alternate" type="application/rss+xml" href="https://site.example/feed/">
            <link rel="alternate" type="application/json+oembed" href="https://site.example/wp-json/oembed/1.0/embed?url=x">
            <link rel="alternate" type="application/json" href="https://site.example/wp-json/wp/v2/posts/1">
            </head></html>
        """.trimIndent()
        assertEquals(listOf("https://site.example/feed/"), RssFeedDiscoveryPolicy.candidates(html, "https://site.example/"))
    }

    @Test
    fun atomCoverFillKeepsExistingBody() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/">
              <title>A</title>
              <entry>
                <title>视频</title>
                <link href="https://example.com/v"/>
                <content type="html">原有正文</content>
                <media:group><media:thumbnail url="https://cdn.example/thumb.jpg"/></media:group>
              </entry>
            </feed>
        """.trimIndent()
        val item = parse(xml, "源", "https://example.com/atom").single()
        assertEquals("原有正文", item.description)
        assertEquals("https://cdn.example/thumb.jpg", item.imageUrl)
    }

    @Test
    fun manyFeedCandidatesAreNotChosen() {
        val html = """
            <html><head>
            <link rel="alternate" type="application/rss+xml" href="https://a.example/feed">
            <link rel="alternate" type="application/atom+xml" href="https://b.example/feed">
            </head><body></body></html>
        """.trimIndent()
        assertEquals(2, RssFeedDiscoveryPolicy.candidates(html, "https://site.example/").size)
    }

    @Test
    fun oneFeedCandidateIsKept() {
        val html = """
            <html><head>
            <link rel="alternate" type="application/rss+xml" href="/rss.xml">
            </head></html>
        """.trimIndent()
        assertEquals(listOf("https://site.example/rss.xml"), RssFeedDiscoveryPolicy.candidates(html, "https://site.example/"))
    }

    @Test
    fun feedSchemeBecomesHttps() {
        assertEquals("https://example.com/rss", RssFeedDiscoveryPolicy.normalizeInput("feed://example.com/rss"))
        assertEquals("https://example.com/rss", RssFeedDiscoveryPolicy.normalizeInput("feed:https://example.com/rss"))
    }

    @Test
    fun passingRssBodyDoesNotRunReadability() {
        val passing = ArticleContentQualityReport(score = 80, textLength = 500, paragraphCount = 4, imageCount = 1, rejectReason = null)
        val failing = ArticleContentQualityReport(score = 10, textLength = 10, paragraphCount = 0, imageCount = 0, rejectReason = "TEXT_TOO_SHORT")
        assertNull(
            readabilityBlocksIfBothFail(
                link = "https://example.com/a",
                title = "标题",
                html = "<html><body><article><p>不应该被抽</p></article></body></html>",
                rssQuality = passing,
                pageQuality = failing,
            ),
        )
    }
}
