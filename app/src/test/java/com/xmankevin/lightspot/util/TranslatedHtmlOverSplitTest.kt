package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedHtmlOverSplitTest {

    private fun pCount(html: String): Int =
        Jsoup.parse(TranslatedHtmlOverSplit.mergeContinuationParagraphs(html))
            .select("div.ls-translated-html p").size

    private fun wrap(vararg paragraphs: String): String =
        """<div class="ls-translated-html">""" +
            paragraphs.joinToString("") { "<p>$it</p>" } +
            "</div>"

    @Test
    fun merge_joinsWhenPreviousHasNoSentenceStop() {
        val dangling = wrap(
            "两位参议员和苏珊·柯林斯（",
            "共和党，缅因州）——插入条款。",
            "这是下一段完整句。",
        )
        val danglingPs = Jsoup.parse(TranslatedHtmlOverSplit.mergeContinuationParagraphs(dangling))
            .select("div.ls-translated-html p")
        assertEquals(2, danglingPs.size)
        assertTrue(danglingPs[0].text().contains("柯林斯（共和党，缅因州）"))

        val partyParen = wrap(
            "反对声浪促成帕蒂·默里和苏珊·柯林斯",
            "(R-缅因州)——在预算协议中加入条款。",
            "这是下一段完整句。",
        )
        val partyPs = Jsoup.parse(TranslatedHtmlOverSplit.mergeContinuationParagraphs(partyParen))
            .select("div.ls-translated-html p")
        assertEquals(2, partyPs.size)
        assertTrue(partyPs[0].text().contains("柯林斯(R-缅因州)"))

        val midName = wrap(
            "反对声浪促成帕蒂·穆瑞和苏珊·柯林",
            "斯 (R -缅因州) ——加入条款。",
            "这是下一段完整句。",
        )
        val midPs = Jsoup.parse(TranslatedHtmlOverSplit.mergeContinuationParagraphs(midName))
            .select("div.ls-translated-html p")
        assertEquals(2, midPs.size)
        assertTrue(midPs[0].text().contains("柯林斯"))
        assertTrue(midPs[1].text().contains("下一段完整句"))

        val latinMid = wrap(
            "反对声浪促成 Susan Co",
            "llins（共和党 -缅因州）加入条款。",
            "这是下一段完整句。",
        )
        val latinPs = Jsoup.parse(TranslatedHtmlOverSplit.mergeContinuationParagraphs(latinMid))
            .select("div.ls-translated-html p")
        assertEquals(2, latinPs.size)
        assertTrue(latinPs[0].text().contains("Susan Collins"))
        assertTrue(latinPs[1].text().contains("下一段完整句"))
    }

    @Test
    fun merge_keepsBreakOnlyAfterSentenceStop() {
        assertEquals(2, pCount(wrap("第一段已经写完。", "第二段也是完整句。")))
        assertEquals(2, pCount(wrap("参议院通过了法案。", "共和党议员表示反对。")))
        assertEquals(2, pCount(wrap("参议院通过了法案。", "（路透社）随后有人表态。")))
        assertEquals(2, pCount(wrap("参议院通过了法案。", "(R-缅因州)有人另发声明。")))
        assertEquals(2, pCount(wrap("他说完了。」", "下一段另起。")))
    }
}
