package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportArticleAutoCacheModeTest {

    @Test
    fun `toJson 导出包含 article_auto_cache_mode 字段`() {
        val config = ExportedConfig(
            version = 1,
            articleAutoCacheMode = ArticleAutoCacheMode.WLAN_ONLY.name
        )

        val json = ConfigExportImport.toJson(config)

        assertTrue(json.contains("\"article_auto_cache_mode\":\"WLAN_ONLY\""))
    }

    @Test
    fun `fromJson 可解析 article_auto_cache_mode 字段`() {
        val json = """
            {
              "version": 1,
              "article_auto_cache_mode": "ALWAYS"
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(ArticleAutoCacheMode.ALWAYS.name, parsed?.articleAutoCacheMode)
    }

    @Test
    fun `fromJson 兼容旧配置缺失 article_auto_cache_mode`() {
        val json = """
            {
              "version": 1,
              "favorite_links": []
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(null, parsed?.articleAutoCacheMode)
    }
}
