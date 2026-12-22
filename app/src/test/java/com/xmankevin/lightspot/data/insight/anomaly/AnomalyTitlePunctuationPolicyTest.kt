package com.xmankevin.lightspot.data.insight.anomaly

import org.junit.Assert.assertEquals
import org.junit.Test

class AnomalyTitlePunctuationPolicyTest {
    @Test
    fun dropsOnlyHalfPairs() {
        assertEquals("200亿欠款消息", AnomalyTitlePunctuationPolicy.dropUnpaired("200亿欠款”消息"))
        assertEquals("“200亿欠款”消息", AnomalyTitlePunctuationPolicy.dropUnpaired("“200亿欠款”消息"))
        assertEquals("《报告》第一季", AnomalyTitlePunctuationPolicy.dropUnpaired("《报告》（第一季"))
        assertEquals("Apple's \"M5\"", AnomalyTitlePunctuationPolicy.dropUnpaired("Apple's \"M5\""))
        assertEquals("A「B」C", AnomalyTitlePunctuationPolicy.dropUnpaired("A「B」C」"))
    }

    @Test
    fun unwrapsOnlyWhenOnePairWrapsTheWholeText() {
        val edge: (Char) -> Boolean = { it == '，' || it == '：' }
        assertEquals("200亿欠款", AnomalyTitlePunctuationPolicy.trimEdges("：“200亿欠款”，", edge))
        assertEquals("“200亿欠款”消息", AnomalyTitlePunctuationPolicy.trimEdges("“200亿欠款”消息", edge))
        assertEquals("“甲”与“乙”", AnomalyTitlePunctuationPolicy.trimEdges("“甲”与“乙”", edge))
        assertEquals("200亿欠款", AnomalyTitlePunctuationPolicy.trimEdges("200亿欠款”", edge))
    }

    @Test
    fun clauseBreaksInsideQuotesDoNotSplit() {
        val breaks = charArrayOf('，')
        assertEquals(listOf("“涨价，停产”说法", "后续"), AnomalyTitlePunctuationPolicy.splitOutside("“涨价，停产”说法，后续", breaks))
        assertEquals(7, AnomalyTitlePunctuationPolicy.firstBreakOutside("“涨价，停产”，后续", breaks))
        assertEquals(3, AnomalyTitlePunctuationPolicy.firstBreakOutside("涨价”，后续", breaks))
    }

    @Test
    fun truncationNeverLeavesAnOpenHalf() {
        assertEquals("某某科技公司年度报", AnomalyTitlePunctuationPolicy.takeBalanced("《某某科技公司年度报告》数据", 10))
        assertEquals("《年报》数据", AnomalyTitlePunctuationPolicy.takeBalanced("《年报》数据", 10))
    }
}
