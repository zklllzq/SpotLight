package com.xmankevin.lightspot.data.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsOnDeviceChunkSplitterTest {

    @Test
    fun shortText_returnsSingleChunk() {
        val text = "这是一段短播客文案。"
        assertEquals(listOf(text), TtsOnDeviceChunkSplitter.split(text, 360))
    }

    @Test
    fun longText_doesNotSplitOnDecimalDot() {
        val prefix = "中".repeat(340)
        val text = prefix + "盘古大模型 6.0 的内核支持，性能提升明显。"
        val chunks = TtsOnDeviceChunkSplitter.split(text, 360)
        assertTrue(chunks.size >= 2)
        assertFalse(chunks.any { it.trimEnd().endsWith("6.") })
        assertTrue(chunks.joinToString("") { it }.contains("6.0"))
    }

    @Test
    fun longText_doesNotSplitOnVersionNumberDots() {
        val prefix = "中".repeat(330)
        val text = prefix + "版本号是 HarmonyOS 6.1.0.125SP52，支持终端开发。"
        val chunks = TtsOnDeviceChunkSplitter.split(text, 360)
        assertFalse(chunks.any { it.trimEnd().endsWith("6.1.0.") })
        assertTrue(chunks.joinToString("") { it }.contains("6.1.0.125SP52"))
    }

    @Test
    fun isSafeSplitBoundary_rejectsDigitDotDigit() {
        val text = "模型 6.0 内核"
        val dotIdx = text.indexOf('.')
        assertFalse(TtsOnDeviceChunkSplitter.isSafeSplitBoundary(text, dotIdx))
    }

    @Test
    fun isSafeSplitBoundary_acceptsSentenceEndingDot() {
        val text = "这是完整句子. 下一句"
        val dotIdx = text.indexOf('.')
        assertTrue(TtsOnDeviceChunkSplitter.isSafeSplitBoundary(text, dotIdx))
    }

    @Test
    fun isSafeSplitBoundary_rejectsDigitCommaSpaceDigit() {
        val text = "价格是 1, 000 元，活动还在继续。"
        val commaIdx = text.indexOf(',')
        assertFalse(TtsOnDeviceChunkSplitter.isSafeSplitBoundary(text, commaIdx))
    }

    @Test
    fun longText_618Sample_prefersSentenceBoundaryOverComma() {
        val prefix = "前言".repeat(80)
        val text =
            prefix + "今年618，平台活动力度很大，我们先聊补贴逻辑。然后再看商家策略与用户决策。"
        val chunks = TtsOnDeviceChunkSplitter.split(text, 190)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.first().trimEnd().endsWith("。"))
        assertFalse(chunks.first().trimEnd().endsWith("，"))
    }
}
