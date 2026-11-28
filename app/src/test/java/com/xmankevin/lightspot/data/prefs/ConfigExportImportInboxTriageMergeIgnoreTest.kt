package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportInboxTriageMergeIgnoreTest {

    @Test
    fun mergeAndIgnoreRules_roundTrip() {
        val config = ExportedConfig(
            inboxTriage = ExportedInboxTriage(
                doneLinks = listOf("https://a"),
                heapMergeRules = listOf(InboxTriageHeapMergeRule("src", "dst", "源议题", "目标议题")),
                ignoredSurgeTopics = listOf("芯片"),
            ),
        )
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        assertTrue(json.contains("heap_merge_rules"))
        assertTrue(json.contains("source_catalog_id"))
        assertTrue(json.contains("source_title"))
        assertTrue(json.contains("ignored_surge_topics"))
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        val triage = parsed!!.inboxTriage!!
        assertEquals(InboxTriageHeapMergeRule("src", "dst", "源议题", "目标议题"), triage.heapMergeRules!!.single())
        assertEquals(listOf("芯片"), triage.ignoredSurgeTopics)
    }

    @Test
    fun oldPackMergeRulesWithoutTitles_defaultToEmptyTitles() {
        val json = """
            {
              "version": 1,
              "inbox_triage": {
                "heap_merge_rules": [{"source_catalog_id": "a", "target_catalog_id": "b"}]
              }
            }
        """.trimIndent()
        val rule = ConfigExportImport.fromJson(json)!!.inboxTriage!!.heapMergeRules!!.single()
        assertEquals(InboxTriageHeapMergeRule("a", "b", "", ""), rule)
    }

    @Test
    fun oldPackMissingKeys_leavesRulesNull() {
        val json = """
            {
              "version": 1,
              "inbox_triage": {
                "done_links": ["https://a"]
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed!!.inboxTriage!!.heapMergeRules)
        assertNull(parsed.inboxTriage.ignoredSurgeTopics)
    }
}
