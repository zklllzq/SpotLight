package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportSvgSidecarFieldsTest {

    @Test
    fun `legacy json without svg sidecar keys still parses`() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": ""
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertTrue(parsed?.favoriteArticleBlockCache == null)
        assertTrue(parsed?.favoriteSvgSidecarData == null)
        assertTrue(parsed?.svgRasterCacheData == null)
        assertTrue(parsed?.favoriteVideoCoverCache == null)
        assertTrue(parsed?.videoCoverImageCacheData == null)
    }

    @Test
    fun `json with svg sidecar keys parses`() {
        val json = """
            {
              "version": 1,
              "favorite_links": ["https://a"],
              "rss_sources": [],
              "deepseek_api_key": "",
              "favorite_article_block_cache": {
                "https://a": {"block_json": "{}", "block_version": 2}
              },
              "favorite_svg_sidecar_data": {
                "abc#0": "PHN2Zy8+"
              },
              "svg_raster_cache_data": {
                "raster1": "iVBOR"
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)!!
        assertTrue(parsed.favoriteArticleBlockCache?.containsKey("https://a") == true)
        assertTrue(parsed.favoriteSvgSidecarData?.containsKey("abc#0") == true)
        assertTrue(parsed.svgRasterCacheData?.containsKey("raster1") == true)
    }
}
