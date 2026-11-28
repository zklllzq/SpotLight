package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedLinkPhrasesTest {

    @Test
    fun parseDropsBareIndexResidueAndKeepsOrder() {
        val parsed = TranslatedLinkPhrases.parseLines(
            "1. 据一份文件显示\n2. 4",
            expected = 2,
        )
        assertEquals(listOf("据一份文件显示", ""), parsed)
    }

    @Test
    fun parseRejectsTooFewLines() {
        assertEquals(null, TranslatedLinkPhrases.parseLines("据一份文件显示", expected = 2))
    }

    @Test
    fun extractivePromptRequiresDestSnippet() {
        val prompt = TranslatedLinkPhrases.extractiveUserPrompt(
            listOf("a transcript", "50 NBA games exclusively"),
            destBody = "据一份文件显示，订阅收入增幅超过 50%。专门转播约 50 场 NBA 比赛。",
            targetLangName = "简体中文",
        )
        assertTrue(prompt.contains("必须是正文里的连续文字"))
        assertTrue(prompt.contains("据一份文件显示"))
        assertTrue(prompt.contains("a transcript"))
    }
}
