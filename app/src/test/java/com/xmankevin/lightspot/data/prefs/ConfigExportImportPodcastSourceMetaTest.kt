package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 收藏播客取材元数据（截止时刻 + 来源）随 favorite_podcasts 导入/导出；纯加法，不抬高 CONFIG_VERSION。
 */
class ConfigExportImportPodcastSourceMetaTest {

  private fun sampleFavoritePodcast(
      cutoffMs: Long?,
      sources: List<String>?,
  ) = PodcastEntry(
      id = "pod-topic-1",
      type = PodcastType.TOPIC,
      style = PodcastStyle.SINGLE_NARRATE,
      title = "关于「AI」的话题播客",
      topicQuery = "AI",
      topicSourceCutoffEpochMs = cutoffMs,
      topicSourceNames = sources,
      status = PodcastStatus.SUCCESS,
      createdAt = 1_700_000_000_000L,
      isFavorite = true,
  )

  @Test
  fun `favorite_podcasts 往返保留取材截止时刻与来源`() {
    val cutoff = 1_718_784_000_000L
    val sources = listOf("IT之家", "钛媒体")
    val config = ExportedConfig(
        version = 1,
        favoritePodcasts = listOf(sampleFavoritePodcast(cutoff, sources)),
    )
    val parsed = ConfigExportImport.fromJson(ConfigExportImport.toJson(config))
    assertNotNull(parsed)
    assertEquals(1, parsed!!.version)
    val entry = parsed.favoritePodcasts!!.single()
    assertEquals(cutoff, entry.topicSourceCutoffEpochMs)
    assertEquals(sources, entry.topicSourceNames)
  }

  @Test
  fun `旧包 favorite_podcasts 无取材字段仍可解析`() {
    val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": "",
              "favorite_podcasts": [
                {
                  "id": "legacy-daily",
                  "type": "DAILY",
                  "style": "SINGLE_NARRATE",
                  "title": "每日播客",
                  "dailyDate": "2025-05-31",
                  "status": "SUCCESS",
                  "createdAt": 1700000000000,
                  "isFavorite": true
                }
              ]
            }
        """.trimIndent()
    val parsed = ConfigExportImport.fromJson(json)
    assertNotNull(parsed)
    assertEquals(1, parsed!!.version)
    val entry = parsed.favoritePodcasts!!.single()
    assertNull(entry.topicSourceCutoffEpochMs)
    assertNull(entry.topicSourceNames)
  }

  @Test
  fun `toJson 导出 favorite_podcasts 含取材元数据键`() {
    val json = ConfigExportImport.toJson(
        ExportedConfig(
            favoritePodcasts = listOf(
                sampleFavoritePodcast(1_718_784_000_000L, listOf("爱范儿")),
            ),
        ),
    )
    assertNotNull(json)
    assertEquals(true, json.contains("topicSourceCutoffEpochMs"))
    assertEquals(true, json.contains("topicSourceNames"))
    assertEquals(true, json.contains("爱范儿"))
  }
}
