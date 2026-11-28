package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigExportImportLlmSettingsRoundTripTest {

    @Test
    fun `llm_settings 含 capability 字段 toJson fromJson 往返`() {
        val llm = ExportedLlmSettings(
            modelChoiceMultiSummary = ModelChoice.DISABLED,
            modelChoiceFavoriteSummary = ModelChoice.CLOUD_ONLY,
            capabilityModelChoices = mapOf(
                "article_quick_read" to ModelChoice.ALWAYS_ON_DEVICE,
                "home_inbox_triage" to ModelChoice.ON_DEVICE_WHEN_OFFLINE
            ),
            capabilityForcedLevels = mapOf(
                "multi_summary" to 3,
                "semantic_search" to 0,
                "podcast" to 5
            )
        )
        val config = ExportedConfig(version = 1, llmSettings = llm)
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        val round = parsed!!.llmSettings
        assertNotNull(round)
        assertEquals(ModelChoice.DISABLED, round!!.modelChoiceMultiSummary)
        assertEquals(ModelChoice.CLOUD_ONLY, round.modelChoiceFavoriteSummary)
        assertEquals(ModelChoice.ALWAYS_ON_DEVICE, round.capabilityModelChoices!!["article_quick_read"])
        assertEquals(ModelChoice.ON_DEVICE_WHEN_OFFLINE, round.capabilityModelChoices["home_inbox_triage"])
        assertEquals(3, round.capabilityForcedLevels!!["multi_summary"])
        assertEquals(0, round.capabilityForcedLevels["semantic_search"])
        assertEquals(5, round.capabilityForcedLevels["podcast"])
    }

    @Test
    fun `llm_settings model_residency_enabled 往返`() {
        val llm = ExportedLlmSettings(
            modelChoiceMultiSummary = ModelChoice.CLOUD_ONLY,
            modelResidencyEnabled = false,
        )
        val json = com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.encodeToString(ExportedLlmSettings.serializer(), llm)
        val parsed = com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.decodeFromString(ExportedLlmSettings.serializer(), json)
        assertEquals(false, parsed.modelResidencyEnabled)
    }

    @Test
    fun `llm_settings prevec_foreground_allowed 往返`() {
        val llm = ExportedLlmSettings(
            modelChoiceMultiSummary = ModelChoice.CLOUD_ONLY,
            preVecForegroundAllowed = true,
        )
        val json = ConfigExportImport.toJson(ExportedConfig(version = 1, llmSettings = llm))
        val parsed = ConfigExportImport.fromJson(json)!!.llmSettings!!
        assertEquals(true, parsed.preVecForegroundAllowed)
    }

    @Test
    fun `旧备份含废弃 debug_forced_level 仍可解析`() {
        val json = """
            {
              "version": 1,
              "llm_settings": {
                "model_choice_multi_summary": "cloud_only",
                "debug_forced_level": 4,
                "custom_level_order": [1,2,3]
              }
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.llmSettings?.debugForcedLevel)
        assertEquals(listOf(1, 2, 3), parsed.llmSettings?.customLevelOrder)
    }

    @Test
    fun `legacy home_read_later_organize capability keys alias to inbox_triage on import normalize`() {
        val normalizedChoices = ConfigImportLegacyCapabilityKeys.normalizeLegacyReadLaterOrganizeCapabilityModelChoices(
            mapOf(
                "home_read_later_organize" to ModelChoice.CLOUD_ONLY,
                "semantic_search" to ModelChoice.ON_DEVICE_WHEN_OFFLINE,
            ),
        )
        assertEquals(ModelChoice.CLOUD_ONLY, normalizedChoices["home_inbox_triage"])
        assertEquals(ModelChoice.ON_DEVICE_WHEN_OFFLINE, normalizedChoices["semantic_search"])
        assertNull(normalizedChoices["home_read_later_organize"])

        val normalizedLevels = ConfigImportLegacyCapabilityKeys.normalizeLegacyReadLaterOrganizeCapabilityForcedLevels(
            mapOf("home_read_later_organize" to 3, "multi_summary" to 1),
        )
        assertEquals(3, normalizedLevels["home_inbox_triage"])
        assertEquals(1, normalizedLevels["multi_summary"])
        assertNull(normalizedLevels["home_read_later_organize"])
    }

    @Test
    fun `legacy article_relevance_now and change_delta alias to article_quick_read on import normalize`() {
        val normalizedChoices = ConfigImportLegacyCapabilityKeys.normalizeLegacyCapabilityModelChoices(
            mapOf(
                "article_relevance_now" to ModelChoice.CLOUD_ONLY,
                "article_change_delta" to ModelChoice.ALWAYS_ON_DEVICE,
            ),
        )
        assertEquals(ModelChoice.CLOUD_ONLY, normalizedChoices["article_quick_read"])
        assertNull(normalizedChoices["article_relevance_now"])
        assertNull(normalizedChoices["article_change_delta"])

        val normalizedLevels = ConfigImportLegacyCapabilityKeys.normalizeLegacyCapabilityForcedLevels(
            mapOf("article_change_delta" to 2, "multi_summary" to 1),
        )
        assertEquals(2, normalizedLevels["article_quick_read"])
        assertEquals(1, normalizedLevels["multi_summary"])
        assertNull(normalizedLevels["article_change_delta"])
    }

    @Test
    fun `legacy article insight alias preserves existing article_quick_read value`() {
        val normalized = ConfigImportLegacyCapabilityKeys.normalizeLegacyCapabilityModelChoices(
            mapOf(
                "article_quick_read" to ModelChoice.ALWAYS_ON_DEVICE,
                "article_relevance_now" to ModelChoice.CLOUD_ONLY,
            ),
        )
        assertEquals(ModelChoice.ALWAYS_ON_DEVICE, normalized["article_quick_read"])
    }

    @Test
    fun `legacy alias preserves existing inbox_triage value`() {
        val normalized = ConfigImportLegacyCapabilityKeys.normalizeLegacyReadLaterOrganizeCapabilityModelChoices(
            mapOf(
                "home_inbox_triage" to ModelChoice.ALWAYS_ON_DEVICE,
                "home_read_later_organize" to ModelChoice.CLOUD_ONLY,
            ),
        )
        assertEquals(ModelChoice.ALWAYS_ON_DEVICE, normalized["home_inbox_triage"])
    }

    @Test
    fun `llm_settings 四档 forced_levels 与 embedding 往返`() {
        val llm = ExportedLlmSettings(
            modelChoiceMultiSummary = ModelChoice.CLOUD_ONLY,
            capabilityForcedLevels = mapOf(
                "multi_summary" to ForcedBackendTier.GPU_OPENCL,
                "favorite_summary" to ForcedBackendTier.GPU_OPENCL,
                "translation" to ForcedBackendTier.CPU,
                "semantic_search" to ForcedBackendTier.AUTO,
            ),
            capabilityForcedLevelSchema = ConfigExportImport.CAPABILITY_FORCED_LEVEL_SCHEMA_V14617,
            embeddingBackendMode = EmbeddingBackendMode.OPENCL,
        )
        val json = ConfigExportImport.toJson(ExportedConfig(version = 1, llmSettings = llm))
        val parsed = ConfigExportImport.fromJson(json)!!.llmSettings!!
        assertEquals(ForcedBackendTier.GPU_OPENCL, parsed.capabilityForcedLevels!!["multi_summary"])
        assertEquals(ForcedBackendTier.GPU_OPENCL, parsed.capabilityForcedLevels["favorite_summary"])
        assertEquals(ForcedBackendTier.CPU, parsed.capabilityForcedLevels["translation"])
        assertEquals(ForcedBackendTier.AUTO, parsed.capabilityForcedLevels["semantic_search"])
        assertEquals(EmbeddingBackendMode.OPENCL, parsed.embeddingBackendMode)
        assertEquals(ConfigExportImport.CAPABILITY_FORCED_LEVEL_SCHEMA_V14617, parsed.capabilityForcedLevelSchema)
    }

    @Test
    fun `legacy vulkan forced 与 embedding 导入归一为 opencl`() {
        val normalized = ConfigImportLegacyCapabilityKeys.normalizeImportedCapabilityForcedLevels(
            mapOf("multi_summary" to 2),
            schema = ConfigExportImport.CAPABILITY_FORCED_LEVEL_SCHEMA_V14617,
        )
        assertEquals(ForcedBackendTier.GPU_OPENCL, normalized["multi_summary"])
        assertEquals(EmbeddingBackendMode.OPENCL, EmbeddingBackendMode.normalize("vulkan"))
    }

    @Test
    fun `legacy 四档 forced_levels 导入映射为五档`() {
        val normalized = ConfigImportLegacyCapabilityKeys.normalizeImportedCapabilityForcedLevels(
            mapOf("multi_summary" to 2, "translation" to 3),
            schema = null,
        )
        assertEquals(ForcedBackendTier.GPU_OPENCL, normalized["multi_summary"])
        assertEquals(ForcedBackendTier.CPU, normalized["translation"])
    }
}
