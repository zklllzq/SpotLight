package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportLiquidGlassRoundTripTest {

    @Test
    fun `toJson 导出省略或为 null liquid_glass_enabled`() {
        val config = ExportedConfig(
            version = 1,
            liquidGlassEnabled = null,
        )

        val json = ConfigExportImport.toJson(config)

        assertTrue(
            !json.contains("\"liquid_glass_enabled\":true") &&
                !json.contains("\"liquid_glass_enabled\":false"),
        )
    }

    @Test
    fun `fromJson 可解析旧包 liquid_glass_enabled 字段但不作为开关`() {
        val json = """
            {
              "version": 1,
              "liquid_glass_enabled": true
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(true, parsed?.liquidGlassEnabled)
    }

    @Test
    fun `fromJson 旧包缺 liquid_glass_enabled 不覆盖为 false`() {
        val json = """
            {
              "version": 1,
              "article_auto_cache_mode": "OFF"
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed?.liquidGlassEnabled)
    }
}
