package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.translate.TranslationChunkSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslatePackPolicy
class OnDeviceTranslatePackPolicyTest {

    @Test
    fun generateUnits_doesNotMergeAdjacentShortParagraphs() {
        val html = "<p>First short.</p><p>Second short.</p><p>Third short.</p>"
        val units = OnDeviceTranslatePackPolicy.generateUnits(
            body = html,
            treatAsHtml = true,
            splitOversized = { text, _ -> listOf(text) },
        )
        assertEquals(3, units.size)
        assertTrue(units[0].contains("First"))
        assertTrue(units[2].contains("Third"))
    }

    @Test
    fun generateUnits_splitsOnlyOversizedSingleUnit() {
        val long = "<p>${"word ".repeat(400).trim()}.</p>"
        assertTrue(TranslationChunkSplitter.estimateTokenCount(long) > TranslationChunkSplitter.HTML_PACK_MAX_TOKENS)
        val units = OnDeviceTranslatePackPolicy.generateUnits(
            body = long,
            treatAsHtml = true,
            splitOversized = { text, cap ->
                val mid = text.length / 2
                listOf(text.substring(0, mid), text.substring(mid))
            },
        )
        assertTrue(units.size >= 2)
    }
}
