package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 三.6 新增导入/导出字段的 JSON 往返（不依赖 DataStore）。
 * 采用纯加法设计：不抬高 CONFIG_VERSION，新增字段均为可选，旧包缺失时为 null。
 */
class ConfigExportImportV2RoundTripTest {

    @Test
    fun `not_interested 与 read_links 往返`() {
        val config = ExportedConfig(
            notInterested = mapOf("https://a.example/x" to 100L),
            readLinks = mapOf("https://b.example/y" to 200L),
        )
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        // 纯加法设计：导出版本保持为 1（不 bump CONFIG_VERSION）。
        assertEquals(1, parsed!!.version)
        assertEquals(100L, parsed.notInterested!!["https://a.example/x"])
        assertEquals(200L, parsed.readLinks!!["https://b.example/y"])
    }

    @Test
    fun `旧包缺失新增字段仍可解析且新字段为 null`() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": ""
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertNull(parsed.notInterested)
        assertNull(parsed.readLinks)
        assertNull(parsed.notInterestedFeedSnapshots)
        assertNull(parsed.notInterestedVectorStoreEntries)
        assertNull(parsed.readLater)
        assertNull(parsed.inboxTriage)
        assertNull(parsed.inferenceTaskHistory)
    }
}
