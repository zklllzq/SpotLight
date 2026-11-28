package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedHtmlRepairTest {

    @Test
    fun `未闭合 strong 应被补齐且可见文字保留`() {
        val raw = "<p>前<b>粗体未闭</p><p>后段</p>"
        val out = TranslatedHtmlRepair.repairTranslatedHtml(raw)
        val text = Jsoup.parseBodyFragment(out).body().text().replace('\u00A0', ' ')
        assertTrue(text.contains("前"))
        assertTrue(text.contains("粗体未闭"))
        assertTrue(text.contains("后段"))
        assertTrue(out.contains("</b>") || out.contains("</strong>"))
    }

    @Test
    fun `模拟切块拼接后单 p 未闭合仍应可解析`() {
        val raw = "<p>第一段完毕</p><p>第二段开始"
        val out = TranslatedHtmlRepair.repairTranslatedHtml(raw)
        assertEquals(2, Jsoup.parseBodyFragment(out).body().select("p").size)
        assertTrue(Jsoup.parseBodyFragment(out).body().text().contains("第二段开始"))
    }

    @Test
    fun `纯文本无标签应基本原样流出`() {
        val raw = "   只有中文与 English 混排   "
        val out = TranslatedHtmlRepair.repairTranslatedHtml(raw)
        assertEquals(raw.trim(), out)
    }

    @Test
    fun `段首泄漏的小写 p 或 pp 应被剥离`() {
        val raw =
            "<p>正常段</p><p>p 对于通过天线</p><p>pp 自\"2026 年 5 月下旬\"起</p>"
        val out = TranslatedHtmlRepair.repairTranslatedHtml(raw)
        val text = Jsoup.parseBodyFragment(out).body().text().replace('\u00A0', ' ')
        assertTrue(text.contains("对于通过天线"))
        assertTrue(text.contains("自\"2026 年 5 月下旬\"起"))
        assertFalse(text.trimStart().startsWith("p "))
        assertFalse(text.contains(" pp "))
        assertFalse(text.startsWith("pp "))
    }

    @Test
    fun `英文段首 Paragraph 不应被误剥`() {
        val raw = "<p>Paragraph one</p>"
        val out = TranslatedHtmlRepair.repairTranslatedHtml(raw)
        assertEquals("<p>Paragraph one</p>", out)
    }
}
