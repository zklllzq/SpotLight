package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportPodcastBgmTest {

    @Test
    fun exportIncludesBgmPercent() {
        val json = ConfigExportImport.toJson(
            ExportedConfig(version = CONFIG_VERSION, podcastSettings = ExportedPodcastSettings(bgmVolumePercent = 15)),
        )
        assertTrue(json.contains("\"bgm_volume_percent\":15"))
        assertTrue(json.contains("\"version\":1"))
    }

    @Test
    fun oldPackageMissingField_staysNull() {
        val parsed = ConfigExportImport.fromJson(
            """{"version":1,"podcast_settings":{"auto_continue_playback":true}}""",
        )
        assertNotNull(parsed)
        assertEquals(CONFIG_VERSION, parsed?.version)
        assertNull(parsed?.podcastSettings?.bgmVolumePercent)
    }

    @Test
    fun illegalValue_isClampedOnImportHelper() {
        assertEquals(0, PodcastSettingsDataStore.clampBgmVolumePercent(-10))
        assertEquals(30, PodcastSettingsDataStore.clampBgmVolumePercent(50))
    }
}
