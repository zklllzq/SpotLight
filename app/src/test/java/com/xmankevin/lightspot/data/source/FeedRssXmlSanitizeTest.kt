package com.xmankevin.lightspot.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

class FeedRssXmlSanitizeTest {

    @Test
    fun sanitize_repairsBareAmpersandOutsideCdata_preservesCdata() {
        val raw = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("rss/ifanr_bare_ampersand.xml"),
        ).bufferedReader().readText()
        assertTrue(raw.contains("ABC&</image>"))

        val fixed = sanitizeRssXmlBareAmpersands(raw)
        assertFalse(fixed.contains("ABC&</image>"))
        assertTrue(fixed.contains("ABC&amp;</image>"))
        // CDATA 内的 & 保持原样
        assertTrue(fixed.contains("<![CDATA[d3 & more]]>"))
        // 已转义实体不被二次转义
        assertFalse(fixed.contains("&amp;amp;"))
    }

    @Test
    fun sanitize_allowsDomParserToReadAllItems() {
        val raw = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("rss/ifanr_bare_ampersand.xml"),
        ).bufferedReader().readText()

        assertTrue(
            "raw feed with bare '&' must fail strict XML parse",
            runCatching { parseRssItemTitles(raw) }.isFailure,
        )

        val fixed = sanitizeRssXmlBareAmpersands(raw)
        assertEquals(listOf("ok1", "broken", "ok3"), parseRssItemTitles(fixed))
    }

    @Test
    fun entityEnd_recognizesCommonEntities() {
        assertEquals(5, rssXmlEntityEndExclusive("&amp;x", 0))
        assertEquals(4, rssXmlEntityEndExclusive("&lt;", 0))
        assertEquals(null, rssXmlEntityEndExclusive("ABC&</image>", 3))
    }

    private fun parseRssItemTitles(xml: String): List<String> {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(xml.byteInputStream(Charsets.UTF_8))
        val nodes = doc.getElementsByTagName("item")
        val titles = mutableListOf<String>()
        for (i in 0 until nodes.length) {
            val item = nodes.item(i) as Element
            val titleNodes = item.getElementsByTagName("title")
            titles += titleNodes.item(0)?.textContent?.trim().orEmpty()
        }
        return titles
    }
}
