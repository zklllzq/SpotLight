package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportReadingFactsHeapTest {

    @Test
    fun export_includesHeapAndOmitsTriageLabel() {
        val profile = AiUserProfile(
            readingFacts = listOf(
                AiProfileReadingFactRecord(
                    link = "https://example.com/a",
                    title = "测试标题",
                    lastReadAtMillis = 1L,
                    totalDwellMs = 4_000L,
                    wordCount = 80,
                    engagementRatio = 0.4f,
                    heapId = "heap-chip",
                    heapTitle = "芯片",
                ),
            ),
        )
        val json = ConfigExportImport.toJson(
            ExportedConfig(version = 1, aiUserProfile = ExportedAiUserProfile.from(profile)),
        )
        assertTrue(json.contains("\"heap_id\":\"heap-chip\"") || json.contains("\"heap_id\": \"heap-chip\""))
        assertTrue(json.contains("芯片"))
        assertFalse(json.contains("triage_label"))
    }

    @Test
    fun import_dropsLegacyTriageLabel() {
        val json = """
            {"version":1,"ai_user_profile":{"reading_facts":[{"link":"https://example.com/a","title":"测试标题","last_read_at_millis":1,"total_dwell_ms":4000,"word_count":80,"engagement_ratio":0.4,"triage_label":"NOW","heap_id":"heap-chip","heap_title":"芯片"}]}}
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        val fact = parsed!!.aiUserProfile!!.toProfile().readingFacts.single()
        assertEquals("heap-chip", fact.heapId)
        assertEquals("芯片", fact.heapTitle)
        assertFalse(ConfigExportImport.toJson(parsed).contains("triage_label"))
    }
}
