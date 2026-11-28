package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner
import com.xmankevin.lightspot.data.llm.summary.SummaryGeneration
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SummaryCachePromptVersionTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun legacyCacheWithoutPromptVersion_decodesAsNull() {
        val legacy = """{"text":"旧摘要","dateLabel":"2026-10-19","generatedAt":1,"usedOnDevice":true}"""
        val decoded = json.decodeFromString(SummaryCache.serializer(), legacy)
        assertEquals("旧摘要", decoded.text)
        assertNull(decoded.promptVersion)
    }

    @Test
    fun generationPromptVersion_roundTripsThroughCache() {
        val generation = SummaryGeneration("新摘要")
        assertEquals(MultiSummaryRunner.PROMPT_VERSION, generation.promptVersion)
        val cache = SummaryCache(generation.text, "2026-10-20", 2L, promptVersion = generation.promptVersion)
        val decoded = json.decodeFromString(SummaryCache.serializer(), json.encodeToString(SummaryCache.serializer(), cache))
        assertEquals(MultiSummaryRunner.PROMPT_VERSION, decoded.promptVersion)
    }
}
