package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationChunkSplitterTest {

    @Test
    fun blankLineParagraphsBecomeSeparateUnits() {
        val text = "第一段。\n\n第二段。\n\n第三段。"
        assertEquals(listOf("第一段。", "第二段。", "第三段。"), TranslationChunkSplitter.units(text))
    }

    @Test
    fun adjacentHtmlParagraphsBecomeSeparateUnits() {
        val html = "<p>First.</p><p>Second.</p><p>Third.</p>"
        val units = TranslationChunkSplitter.units(html)
        assertEquals(3, units.size)
        assertEquals("<p>First.</p>", units[0])
        assertEquals("<p>Second.</p>", units[1])
        assertEquals("<p>Third.</p>", units[2])
    }

    @Test
    fun singleParagraphStaysOneUnit() {
        assertEquals(listOf("只有一段没有空行。"), TranslationChunkSplitter.units("只有一段没有空行。"))
    }

    @Test
    fun mergeAdjacentShortUnits_reducesGenerateCountWithoutRaisingCap() {
        val units = listOf("第一段。", "第二段。", "第三段。")
        val merged = TranslationChunkSplitter.mergeAdjacentUnits(units, maxTokens = 1000)
        assertEquals(1, merged.size)
        assertTrue(merged[0].contains("第一段。"))
        assertTrue(merged[0].contains("第三段。"))
        assertTrue(TranslationChunkSplitter.estimateTokenCount(merged[0]) <= 1000)
    }

    @Test
    fun mergeStopsBeforeExceedingCap() {
        val long = "字".repeat(900)
        val merged = TranslationChunkSplitter.mergeAdjacentUnits(
            listOf(long, long),
            maxTokens = 1000,
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun htmlPackCap_isTighterThanPlain() {
        assertEquals(360, TranslationChunkSplitter.HTML_PACK_MAX_TOKENS)
        assertEquals(1000, TranslationChunkSplitter.PLAIN_PACK_MAX_TOKENS)
        assertTrue(TranslationChunkSplitter.HTML_PACK_MAX_TOKENS < TranslationChunkSplitter.PLAIN_PACK_MAX_TOKENS)
        val paras = List(12) { "<p>${"word ".repeat(40).trim()}.</p>" }
        val htmlMerged = TranslationChunkSplitter.mergeAdjacentUnits(
            paras,
            TranslationChunkSplitter.HTML_PACK_MAX_TOKENS,
            joinWith = "",
        )
        val plainMerged = TranslationChunkSplitter.mergeAdjacentUnits(
            paras,
            TranslationChunkSplitter.PLAIN_PACK_MAX_TOKENS,
            joinWith = "",
        )
        assertTrue(htmlMerged.size > plainMerged.size)
        assertTrue(htmlMerged.all { TranslationChunkSplitter.estimateTokenCount(it) <= 360 + 80 })
    }
}
