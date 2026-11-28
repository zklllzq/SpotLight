package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class ForcedTierMigrationTest {

    @Test
    fun maps_old_auto_and_npu_unchanged() {
        assertEquals(ForcedBackendTier.AUTO, ForcedBackendTier.mapFourTierToFive(0))
        assertEquals(ForcedBackendTier.NPU, ForcedBackendTier.mapFourTierToFive(1))
    }

    @Test
    fun maps_old_gpu_opencl_to_five_tier_opencl() {
        assertEquals(3, ForcedBackendTier.mapFourTierToFive(2))
    }

    @Test
    fun maps_old_cpu_to_five_tier_cpu() {
        assertEquals(4, ForcedBackendTier.mapFourTierToFive(3))
    }

    @Test
    fun auto_gpu_order_opencl_only() {
        assertEquals(listOf("opencl"), ForcedBackendTier.autoGpuBackendTypes)
    }

    @Test
    fun coerce_clamps_to_four_tiers() {
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.coerce(99))
        assertEquals(ForcedBackendTier.AUTO, ForcedBackendTier.coerce(-1))
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.coerce(ForcedBackendTier.NPU))
    }

    @Test
    fun migrate_five_tier_vulkan_and_opencl_to_opencl() {
        assertEquals(ForcedBackendTier.GPU_OPENCL, ForcedBackendTier.migrateStoredTierToFourTier(2, fiveTierSchema = true))
        assertEquals(ForcedBackendTier.GPU_OPENCL, ForcedBackendTier.migrateStoredTierToFourTier(3, fiveTierSchema = true))
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.migrateStoredTierToFourTier(4, fiveTierSchema = true))
    }

    @Test
    fun migrate_four_tier_cpu_before_v14617() {
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.migrateStoredTierToFourTier(3, fiveTierSchema = false))
    }

    @Test
    fun embedding_normalize_maps_vulkan_to_opencl() {
        assertEquals(EmbeddingBackendMode.OPENCL, EmbeddingBackendMode.normalize("vulkan"))
    }
}
