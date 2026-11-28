package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportVideoCoverFieldsTest {

    @Test
    fun legacyJsonWithoutVideoCoverKeysStillParses() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": ""
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertTrue(parsed?.favoriteVideoCoverCache == null)
        assertTrue(parsed?.videoCoverImageCacheData == null)
    }

    @Test
    fun jsonWithVideoCoverKeysParses() {
        val json = """
            {
              "version": 1,
              "favorite_links": ["https://a"],
              "rss_sources": [],
              "deepseek_api_key": "",
              "favorite_video_cover_cache": {
                "https://a": {
                  "link": "https://a",
                  "covers": [
                    {
                      "block_key": "block_VideoBlock_1_0",
                      "video_url": "https://www.bilibili.com/video/BV1xx",
                      "cover_url": "https://i0.hdslb.com/poster.jpg"
                    }
                  ],
                  "saved_at": 123
                }
              },
              "video_cover_image_cache_data": {
                "video_cover_v1_abc": "aW1n"
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)!!
        assertEquals(1, parsed.favoriteVideoCoverCache?.size)
        assertTrue(parsed.favoriteVideoCoverCache?.containsKey("https://a") == true)
        assertEquals("aW1n", parsed.videoCoverImageCacheData?.get("video_cover_v1_abc"))
    }

    @Test
    fun exportedVideoCoverEntry_roundTrips() {
        val entry = ArticleVideoCoverCacheEntry(
            link = "https://a",
            covers = listOf(
                VideoCoverCachedItem(
                    blockKey = "block_VideoBlock_1_0",
                    videoUrl = "https://v",
                    coverUrl = "https://cover",
                ),
            ),
            savedAt = 99L,
        )
        val exported = ExportedVideoCoverCacheEntry.from(entry)
        val restored = exported.toEntry()
        assertEquals(entry.link, restored.link)
        assertEquals(entry.covers.size, restored.covers.size)
        assertEquals(entry.covers.first().coverUrl, restored.covers.first().coverUrl)
        assertEquals(entry.savedAt, restored.savedAt)
    }
}
