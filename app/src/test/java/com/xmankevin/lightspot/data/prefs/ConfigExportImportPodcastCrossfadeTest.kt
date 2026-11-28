package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportPodcastCrossfadeTest {

    @Test
    fun `toJson 导出 podcast_settings 含 track_crossfade_duration_seconds`() {
        val config = ExportedConfig(
            version = 1,
            podcastSettings = ExportedPodcastSettings(trackCrossfadeDurationSeconds = 5),
        )

        val json = ConfigExportImport.toJson(config)

        assertTrue(json.contains("\"track_crossfade_duration_seconds\":5"))
    }

    @Test
    fun `fromJson 可解析 track_crossfade_duration_seconds`() {
        val json = """
            {
              "version": 1,
              "podcast_settings": {
                "track_crossfade_duration_seconds": 8
              }
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(8, parsed?.podcastSettings?.trackCrossfadeDurationSeconds)
    }

    @Test
    fun `fromJson 兼容旧配置缺失 track_crossfade_duration_seconds`() {
        val json = """
            {
              "version": 1,
              "podcast_settings": {
                "auto_continue_playback": true
              }
            }
        """.trimIndent()

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed?.podcastSettings?.trackCrossfadeDurationSeconds)
    }
}
