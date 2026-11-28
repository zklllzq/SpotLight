package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 旧包 JSON 含已废弃字段时，Gson 解析不崩溃；推理历史导入前须剥离日志。
 */
class ConfigExportImportLegacyFieldsTest {

    @Test
    fun `legacy json with removed fields still parses`() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "article_summaries": {"https://x": {"text": "old", "generated_at": 1}},
              "selected_source_filter": ["src-a"]
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNull(parsed?.inferenceTaskHistory)
    }

    @Test
    fun `legacy inbox_triage reasons field parses and is omitted on export`() {
        val legacyJson = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "inbox_triage": {
                "done_links": ["https://example.com/a"],
                "buckets": {},
                "reasons": {"https://example.com/a": "主题「AI」"}
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(legacyJson)
        assertNotNull(parsed?.inboxTriage)
        assertEquals(listOf("https://example.com/a"), parsed!!.inboxTriage!!.doneLinks)

        val roundJson = ConfigExportImport.toJson(parsed)
        assertFalse(roundJson.contains("\"reasons\""))
    }

    @Test
    fun `legacy llm_settings debug_attention_mode_9 parses but is not exported`() {
        val legacyJson = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "llm_settings": {
                "model_choice_multi_summary": "auto",
                "debug_attention_mode_9": true
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(legacyJson)
        assertNotNull(parsed?.llmSettings)
        assertEquals("auto", parsed!!.llmSettings!!.modelChoiceMultiSummary)

        val roundJson = ConfigExportImport.toJson(parsed)
        assertFalse(roundJson.contains("\"debug_attention_mode_9\""))
    }

    @Test
    fun `legacy json with unknown future store still parses`() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "future_store_xyz": {"ignored": true}
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.schemaVersion)
    }

    @Test
    fun `sanitize strips logs from legacy history records`() {
        val record = InferenceTaskRecord(
            taskId = "legacy",
            taskType = "t",
            backend = "b",
            articleTitle = null,
            articleLink = null,
            completedAt = 9L,
            durationMs = 8L,
            executionLogLines = listOf("verbose"),
        )
        assertNull(listOf(record).sanitizeImportedInferenceHistory().single().executionLogLines)
    }
}
