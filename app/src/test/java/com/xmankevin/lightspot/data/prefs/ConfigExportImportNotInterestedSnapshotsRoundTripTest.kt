package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 不感兴趣 [FeedItem] 快照字段 JSON 往返（不依赖 DataStore）。
 */
class ConfigExportImportNotInterestedSnapshotsRoundTripTest {

    @Test
    fun `not_interested_feed_snapshots 往返保留标题时间与封面`() {
        val link = "https://news.example/article/1"
        val item = FeedItem(
            title = "测试标题",
            link = link,
            description = "摘要",
            pubDate = "Wed, 24 Jun 2026 10:00:00 +0800",
            source = "Example News",
            imageUrl = "https://cdn.example/cover.jpg",
            imageUrls = listOf("https://cdn.example/cover.jpg"),
        )
        val config = ExportedConfig(
            notInterested = mapOf(link to 1_700_000_000_000L),
            notInterestedFeedSnapshots = mapOf(link to item),
        )
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        val restored = parsed!!.notInterestedFeedSnapshots!![link]
        assertNotNull(restored)
        assertEquals("测试标题", restored!!.title)
        assertEquals("Wed, 24 Jun 2026 10:00:00 +0800", restored.pubDate)
        assertEquals("https://cdn.example/cover.jpg", restored.imageUrl)
    }

    @Test
    fun `旧包缺失 not_interested_feed_snapshots 仍可解析`() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "not_interested": { "https://a.example/x": 100 }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed!!.notInterestedFeedSnapshots)
        assertEquals(100L, parsed.notInterested!!["https://a.example/x"])
    }

    @Test
    fun `buildImageCacheImportAllowedUrls 合并 NI 快照封面`() {
        val cover = "https://cdn.example/ni-cover.jpg"
        val item = FeedItem(
            title = "标题",
            link = "https://news.example/n/1",
            description = "",
            pubDate = "Wed, 24 Jun 2026 10:00:00 +0800",
            source = "Example",
            imageUrl = cover,
            imageUrls = listOf(cover),
        )
        val allowed = buildImageCacheImportAllowedUrls(
            favoriteArticleImageUrls = emptySet(),
            notInterestedFeedImageUrls = emptySet(),
            notInterestedFeedSnapshots = mapOf(item.link to item),
        )
        assertEquals(setOf(cover), allowed)
    }
}
