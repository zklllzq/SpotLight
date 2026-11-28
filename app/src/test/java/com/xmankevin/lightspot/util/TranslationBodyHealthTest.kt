package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationBodyHealthTest {

    @Test
    fun tooShort_isUnhealthy() {
        val s = "a".repeat(TranslationBodyHealth.MIN_EFFECTIVE_CHARS - 1)
        assertEquals(TranslationBodyHealth.UnhealthyMetric.TOO_SHORT, TranslationBodyHealth.evaluateUnhealthyMetric(s))
    }

    @Test
    fun longPlainText_isHealthy() {
        val parts = (0 until 20).joinToString("\n") { "段落${it}包含一些汉字与数字${it}用于满足最小长度与重复率。" }
        assertNull(TranslationBodyHealth.evaluateUnhealthyMetric(parts))
        assertTrue(TranslationBodyHealth.isHealthySanitizedPlainBody(parts))
    }

    @Test
    fun repeatedLines_withoutPlaceholder_triggersLineRepeat() {
        val line = "完全相同的无效重复行内容用于测试重复率检测占位足够长度。"
        val s = (1..8).joinToString("\n") { line }
        assertEquals(TranslationBodyHealth.UnhealthyMetric.LINE_REPEAT, TranslationBodyHealth.evaluateUnhealthyMetric(s))
    }

    @Test
    fun repeatedLines_withZwspLinkPlaceholder_skipsLineRepeat() {
        val zwsp = "\u200B"
        val line = "资讯段落译文示例内容较长以满足最小字符数${zwsp}[LINK:0]${zwsp}后续文字"
        val s = (1..8).joinToString("\n") { line }
        assertNull(TranslationBodyHealth.evaluateUnhealthyMetric(s))
    }

    @Test
    fun repeatedLines_withBareLinkBracket_skipsLineRepeat() {
        val line = "资讯段落译文示例内容较长以满足最小字符数[LINK:0]后续文字"
        val s = (1..8).joinToString("\n") { line }
        assertNull(TranslationBodyHealth.evaluateUnhealthyMetric(s))
    }

    @Test
    fun singleLine_longBody_skipsLineRepeat() {
        // 模拟 HTML/译文整段一行：以前 repeatRatio==1.0 误判为 LINE_REPEAT
        val oneLine = "<p>" + "一句足够长的中文正文用于超过最短有效长度。".repeat(8) + "</p>"
        assertNull(TranslationBodyHealth.evaluateUnhealthyMetric(oneLine))
    }

    @Test
    fun linkPlaceholderArticleFlag_skipsLineRepeatWithoutMarkerInOutput() {
        val line = "完全相同的无效重复行内容用于测试重复率检测占位足够长度。"
        val s = (1..8).joinToString("\n") { line }
        assertEquals(
            TranslationBodyHealth.UnhealthyMetric.LINE_REPEAT,
            TranslationBodyHealth.evaluateUnhealthyMetric(s, relaxLineRepeatForLinkPlaceholderArticle = false),
        )
        assertNull(
            TranslationBodyHealth.evaluateUnhealthyMetric(s, relaxLineRepeatForLinkPlaceholderArticle = true),
        )
    }

    @Test
    fun looksTruncatedAgainstSource_whenVisibleMuchShorterThanEnglish() {
        val source = "word ".repeat(80).trim()
        val truncated = "四年来第四次，Peacock 提高了价格。"
        assertTrue(TranslationBodyHealth.looksTruncatedAgainstSource(truncated, source))
        val complete = "译".repeat((source.length * 0.5).toInt())
        assertTrue(!TranslationBodyHealth.looksTruncatedAgainstSource(complete, source))
    }
}
