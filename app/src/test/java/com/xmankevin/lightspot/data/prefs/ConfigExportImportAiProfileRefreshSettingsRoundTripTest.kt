package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigExportImportAiProfileRefreshSettingsRoundTripTest {

    @Test
    fun aiProfileRefreshSettings_exportedConfig_roundTripJson() {
        val settings = ExportedAiProfileRefreshSettings(
            debounceTier = AiProfileDebounceTier.POWER_SAVE.name,
            dailyCapTier = AiProfileDailyCapTier.LOOSE.name,
        )
        val config = ExportedConfig(version = 1, aiProfileRefreshSettings = settings)
        val json = ConfigExportImport.toJson(config)
        assertTrue(json.contains("\"ai_profile_refresh_settings\""))
        assertTrue(json.contains("\"debounce_tier\":\"POWER_SAVE\""))
        assertTrue(json.contains("\"daily_cap_tier\":\"LOOSE\""))

        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed?.aiProfileRefreshSettings)
        assertEquals("POWER_SAVE", parsed!!.aiProfileRefreshSettings!!.debounceTier)
        assertEquals("LOOSE", parsed.aiProfileRefreshSettings.dailyCapTier)
    }

    @Test
    fun exportedAiProfileRefreshSettings_fromSnapshot_usesEnumNames() {
        val snapshot = AiProfileSettingsSnapshot(
            debounceTier = AiProfileDebounceTier.MANUAL_ONLY,
            dailyCapTier = AiProfileDailyCapTier.MINIMAL,
        )
        val exported = ExportedAiProfileRefreshSettings.from(snapshot)
        assertEquals("MANUAL_ONLY", exported.debounceTier)
        assertEquals("MINIMAL", exported.dailyCapTier)
    }
}
