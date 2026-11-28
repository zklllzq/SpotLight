package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.translate.reflowTranslatedBodyForDisplay
import com.xmankevin.lightspot.data.llm.translate.translatedBodyToHtml
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.parser.ArticleContentParser
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleHtmlBuilderTranslatedBodyTest {

    @Test
    fun `无双换行时多行纯文本合并为单段避免句中软换行误分段`() {
        val html = translatedBodyToHtml("第一行\n第二行\n第三行")
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
        val t = doc.select("div.ls-translated-html p").first()!!.text()
        assertTrue(t.contains("第一行") && t.contains("第二行") && t.contains("第三行"))
    }

    @Test
    fun `sourceHtml 两段但译文无合法段界时保持单段`() {
        val src = "<p>${"a".repeat(50)}</p><p>${"b".repeat(50)}</p>"
        val translated = "中".repeat(100)
        val html = translatedBodyToHtml(translated, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
    }

    @Test
    fun `缓存译文为单 p 且无合法段界时不按原文块数硬切`() {
        val src = "<p>${"a".repeat(30)}</p><p>${"b".repeat(30)}</p><p>${"c".repeat(30)}</p>"
        val oneParagraphHtml =
            """<div class="ls-translated-html"><p>${"译".repeat(90)}</p></div>"""
        val html = translatedBodyToHtml(oneParagraphHtml, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
    }

    @Test
    fun `双换行仍拆成多段`() {
        val html = translatedBodyToHtml("段一\n\n段二")
        val doc = Jsoup.parse(html)
        assertEquals(2, doc.select("div.ls-translated-html p").size)
    }

    @Test
    fun `HTML 片段含双 br 时拆成多段`() {
        val html = translatedBodyToHtml(
            """第一段。<br><br>第二段含<a href="https://x">链</a>。""",
        )
        val doc = Jsoup.parse(html)
        assertEquals(2, doc.select("div.ls-translated-html p").size)
        assertEquals(1, doc.select("div.ls-translated-html p a").size)
    }

    @Test
    fun `含链接单 p 无合法段界时保持单段并保留链`() {
        val src = "<p>${"a".repeat(40)}</p><p>${"b".repeat(40)}</p>"
        val onePWithLink =
            """<div class="ls-translated-html"><p>开头<a href="https://example.com">链接</a>${"后文".repeat(55)}</p></div>"""
        val html = translatedBodyToHtml(onePWithLink, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
        assertEquals(1, doc.select("div.ls-translated-html a").size)
    }

    @Test
    fun `单行 p 含 strong 无合法段界时保持单段`() {
        val src = "<p>${"源".repeat(40)}</p><p>${"源".repeat(40)}</p>"
        val oneParagraphHtml =
            """<div class="ls-translated-html"><p>前导<strong>${"粗".repeat(20)}</strong>${"译".repeat(60)}</p></div>"""
        val html = translatedBodyToHtml(oneParagraphHtml, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
        assertEquals(1, doc.select("div.ls-translated-html strong").size)
    }

    @Test
    fun `混排文字与链接包在单 p 内便于行内解析`() {
        val html = translatedBodyToHtml("AMD将于发布其<a href=\"https://ex\">Ryzen 处理器</a>。后续文字。")
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
        assertEquals(1, doc.select("div.ls-translated-html p a").size)
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val paras = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>()
        assertEquals("应为一个段落块，含行内链与前后文", 1, paras.size)
        assertTrue("span 数应大于 1（前后文 + 链）", paras[0].spans.size >= 2)
    }

    @Test
    fun `Ars类单 p 译文含 a 无合法段界时保持单段且保留链`() {
        val n = 5
        val per = 40
        val src = buildString { repeat(n) { append("<p>${"段".repeat(per)}</p>") } }
        val plainLen = n * per
        val linkStart = 12
        val linkText = "天线"
        val afterLink = plainLen - linkStart - linkText.length
        require(afterLink >= 0)
        val oneP =
            """<div class="ls-translated-html"><p>${"导".repeat(linkStart)}<a href="https://arstechnica.com/x">$linkText</a>${"随".repeat(afterLink)}</p></div>"""
        val html = translatedBodyToHtml(oneP, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(1, doc.select("div.ls-translated-html p").size)
        assertTrue("译文链应保留", doc.select("div.ls-translated-html a").size >= 1)
    }

    @Test
    fun `比例切段不在中文逗号处断开`() {
        val src = "<p>${"a".repeat(40)}</p><p>${"b".repeat(40)}</p>"
        val translated = "四年中的第四次，NBC 将其价格上调。" + "译".repeat(70)
        val html = translatedBodyToHtml(translated, sourceBlocksHtmlForAlignment = src)
        val ps = Jsoup.parse(html).select("div.ls-translated-html p")
        assertEquals(2, ps.size)
        assertTrue(
            "逗号不得被当成段界",
            ps[0].text().contains("四年中的第四次，NBC 将其价格上调。"),
        )
    }

    @Test
    fun `展示回流已有多段时不压平只回填链接`() {
        val src = "<p><a href=\"https://a.example/x\">Peacock</a> raised prices.</p><p>${"b".repeat(40)}</p>"
        val cached =
            """<div class="ls-translated-html"><p>四年来第四次，Peacock 提高了价格。</p><p>${"译".repeat(40)}</p></div>"""
        val html = reflowTranslatedBodyForDisplay(cached, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(2, doc.select("div.ls-translated-html p").size)
        assertTrue("应回填原文 href", doc.select("div.ls-translated-html a[href=https://a.example/x]").size >= 1)
        assertTrue(doc.select("div.ls-translated-html p")[0].text().contains("四年来第四次"))
    }

    @Test
    fun `展示回流单段缓存仍按原文块数重切并回填链接`() {
        val src = "<p><a href=\"https://a.example/x\">Peacock</a> raised prices.</p><p>${"b".repeat(40)}</p>"
        val cached =
            """<div class="ls-translated-html"><p>四年来第四次，Peacock 提高了价格。${"译".repeat(50)}</p></div>"""
        val html = reflowTranslatedBodyForDisplay(cached, sourceBlocksHtmlForAlignment = src)
        val doc = Jsoup.parse(html)
        assertEquals(2, doc.select("div.ls-translated-html p").size)
        assertTrue("应回填原文 href", doc.select("div.ls-translated-html a[href]").size >= 1)
    }

    @Test
    fun `译文段数少于原文时仍按原文块重切并回填链接`() {
        val src =
            "<p>On Tuesday the House <a href=\"https://ex/stopgap\">passed a stopgap measure</a> " +
                "through early December and Trump is expected to sign it.</p>" +
                "<p>This is a normal part of recent years and the House adopted the Senate bill.</p>" +
                "<p>From the perspective of scientists that adoption was a very good thing.</p>" +
                "<p>The Senate bill <a href=\"https://ex/august\">passed in early August</a> blocks OMB. " +
                "The rule was <a href=\"https://ex/catastrophic\">widely decried as catastrophic</a> for science.</p>" +
                "<p>Patty Murray and Susan Collins inserted language before December 11.</p>" +
                "<p>The bill passed 90-6 in the Senate and 370-48 in the House.</p>"
        val dest =
            """<div class="ls-translated-html">""" +
                "<p>周二众议院通过了一项临时措施，确保美国政府在 12 月初延续拨款。</p>" +
                "<p>这是近年来美国政府运作的一个正常部分。从科学家角度看这一通过是件好事。</p>" +
                "<p>参议院于 8 月初通过的预算案阻止管理和预算办公室。拟议规则被广泛批评为对科学灾难性的。两位参议员将条款纳入协议。</p>" +
                "<p>该法案以 90-6 的差距通过参议院，以 370-48 的差距通过众议院。</p>" +
                "</div>"
        val html = translatedBodyToHtml(dest, sourceBlocksHtmlForAlignment = src)
        val linked = com.xmankevin.lightspot.data.llm.translate.HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(html, src)
        val doc = Jsoup.parse(linked)
        assertTrue(doc.select("div.ls-translated-html p").size >= 4)
        assertTrue("passed a stopgap measure", linked.contains("""href="https://ex/stopgap""""))
        assertTrue("passed in early August", linked.contains("""href="https://ex/august""""))
        assertTrue("widely decried as catastrophic", linked.contains("""href="https://ex/catastrophic""""))
    }

    @Test
    fun `过碎括号续写段会并回上一段`() {
        val dest =
            """<div class="ls-translated-html">""" +
                """<p>两位参议员和苏珊·柯林斯（</p>""" +
                """<p>共和党，缅因州）插入条款。</p>""" +
                """<p>这是下一段完整句。</p>""" +
                "</div>"
        val html = translatedBodyToHtml(dest)
        val ps = Jsoup.parse(html).select("div.ls-translated-html p")
        assertEquals(2, ps.size)
        assertTrue(ps[0].text().contains("柯林斯（共和党，缅因州）"))
        assertTrue(ps[1].text().contains("下一段完整句"))
    }

    @Test
    fun `过碎英文名中间切开会并回且按原文切开也不切词中`() {
        val dest =
            """<div class="ls-translated-html">""" +
                """<p>反对声浪促成 Susan Co</p>""" +
                """<p>llins（共和党 -缅因州）加入条款。</p>""" +
                """<p>这是下一段完整句。</p>""" +
                "</div>"
        val html = translatedBodyToHtml(dest)
        val ps = Jsoup.parse(html).select("div.ls-translated-html p")
        assertEquals(2, ps.size)
        assertTrue(ps[0].text().contains("Susan Collins"))
        assertTrue(ps[1].text().contains("下一段完整句"))

        val src = "<p>${"a".repeat(40)}</p><p>${"b".repeat(40)}</p>"
        val oneP =
            """<div class="ls-translated-html"><p>反对声浪促成 Susan Collins（共和党 -缅因州）加入条款${"译".repeat(40)}</p></div>"""
        val realigned = translatedBodyToHtml(oneP, sourceBlocksHtmlForAlignment = src)
        val realignedPs = Jsoup.parse(realigned).select("div.ls-translated-html p")
        if (realignedPs.size >= 2) {
            assertTrue("不得切在英文名中间", realignedPs[0].text().contains("Collins") || !realignedPs[0].text().contains("Susan Co"))
            assertTrue(realignedPs.none { it.text().startsWith("llins") })
        }
    }

    @Test
    fun `过碎党派括号开在下一段时也会并回`() {
        val dest =
            """<div class="ls-translated-html">""" +
                """<p>两位参议员和苏珊·柯林斯</p>""" +
                """<p>(共和党缅因州)——插入条款。</p>""" +
                """<p>这是下一段完整句。</p>""" +
                "</div>"
        val html = translatedBodyToHtml(dest)
        val ps = Jsoup.parse(html).select("div.ls-translated-html p")
        assertEquals(2, ps.size)
        assertTrue(ps[0].text().contains("柯林斯(共和党缅因州)"))
        assertTrue(ps[1].text().contains("下一段完整句"))
    }
}