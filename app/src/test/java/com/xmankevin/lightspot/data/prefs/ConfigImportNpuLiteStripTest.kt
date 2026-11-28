package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ConfigImportNpuLiteStripTest {

    @Test
    fun importedNpuForcedLevelBecomesCpu() {
        val normalized = ConfigImportLegacyCapabilityKeys.normalizeImportedCapabilityForcedLevels(
            mapOf("translation" to ForcedBackendTier.NPU),
            schema = 4,
        )
        assertEquals(ForcedBackendTier.CPU, normalized["translation"])
        assertFalse(normalized.values.contains(ForcedBackendTier.NPU))
    }

    @Test
    fun importedEmbeddingNpuBecomesCpu() {
        assertEquals(EmbeddingBackendMode.CPU, EmbeddingBackendMode.normalize("npu"))
        assertEquals(OnDeviceLlmVariant.MAIN, OnDeviceLlmVariant.forceMain("MAIN_LITE"))
    }
}
