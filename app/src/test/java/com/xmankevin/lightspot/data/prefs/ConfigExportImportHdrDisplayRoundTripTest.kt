package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportHdrDisplayRoundTripTest {

    @Test
    fun `toJson 导出包含 hdr_display_enabled 字段`() {
        val config = ExportedConfig(
            version = 1,
            hdrDisplayEnabled = true,
        )

        val json = ConfigExportImport.toJson(config)

        assertTrue(json.contains("\"hdr_display_enabled\":true"))
    }

    @Test
    fun `fromJson 可解析 hdr_display_enabled 字段`() {
        val json = """
            {
              "version": 1,
              "hdr_display_enabled": false
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(false, parsed?.hdrDisplayEnabled)
    }

    @Test
    fun `fromJson 旧包缺 hdr_display_enabled 不覆盖为 null`() {
        val json = """
            {
              "version": 1,
              "article_auto_cache_mode": "OFF"
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed?.hdrDisplayEnabled)
    }
}
