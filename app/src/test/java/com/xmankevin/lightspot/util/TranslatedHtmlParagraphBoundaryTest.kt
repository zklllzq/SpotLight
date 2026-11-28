package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedHtmlParagraphBoundaryTest {

    @Test
    fun sentenceStop_isTrusted_englishDotIsNot() {
        assertTrue(TranslatedHtmlParagraphBoundary.endsWithSentenceStop("参议院通过了法案。"))
        assertTrue(TranslatedHtmlParagraphBoundary.endsWithSentenceStop("他说完了。」"))
        assertFalse(TranslatedHtmlParagraphBoundary.endsWithSentenceStop("Wash."))
        assertFalse(TranslatedHtmlParagraphBoundary.endsWithSentenceStop("Susan Co."))
        assertTrue(TranslatedHtmlParagraphBoundary.isTrustedBreakBetween("参议院通过了法案。", "共和党议员表示反对。"))
    }

    @Test
    fun midWord_and_partyParen_areNotTrusted() {
        val collins = "促成 Susan Collins（共和党）加入"
        val mid = collins.indexOf("Collins") + 2
        assertFalse(TranslatedHtmlParagraphBoundary.isTrustedParagraphBreak(collins, mid))
        assertFalse(TranslatedHtmlParagraphBoundary.isTrustedBreakBetween("Susan Co", "llins（共和党）"))

        val cjk = "促成苏珊·柯林斯加入"
        val cjkMid = cjk.indexOf("林") + 1
        assertFalse(TranslatedHtmlParagraphBoundary.isTrustedParagraphBreak(cjk, cjkMid))
        assertFalse(TranslatedHtmlParagraphBoundary.isTrustedBreakBetween("柯林", "斯 (R -缅因州)"))
        assertFalse(TranslatedHtmlParagraphBoundary.isTrustedBreakBetween("柯林斯", "(共和党缅因州)插入条款。"))
    }

    @Test
    fun whitespace_and_scriptBoundary_areTrusted() {
        val spaced = "Susan Collins 随后表态"
        assertTrue(TranslatedHtmlParagraphBoundary.isTrustedParagraphBreak(spaced, spaced.indexOf(' ')))
        val mixed = "促成Susan随后"
        assertTrue(TranslatedHtmlParagraphBoundary.isTrustedParagraphBreak(mixed, mixed.indexOf('S')))
        assertTrue(TranslatedHtmlParagraphBoundary.isTrustedParagraphBreak(mixed, mixed.indexOf("随后")))
    }

    @Test
    fun snap_doesNotCutCollins_and_skipsWhenNoBreak() {
        val s = "促成 Susan Collins（共和党）加入条款后续文字"
        val prefer = s.indexOf("Collins") + 2
        val snapped = TranslatedHtmlParagraphBoundary.snapBreakIndex(s, 0, prefer)
        if (snapped != null) {
            val nameStart = s.indexOf("Collins")
            val nameEnd = nameStart + "Collins".length
            assertTrue(snapped <= nameStart || snapped >= nameEnd)
        }
        assertNull(TranslatedHtmlParagraphBoundary.snapBreakIndex("中".repeat(80), 0, 40))
        val withStop = "第一句写完。" + "译".repeat(20)
        assertEquals(6, TranslatedHtmlParagraphBoundary.snapBreakIndex(withStop, 0, 20))
    }
}
