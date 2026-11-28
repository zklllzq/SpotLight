package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForcedTierBackendReuseTest {

    @Test
    fun npu_tier_is_coerced_to_cpu_match() {
        assertFalse(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.NPU, "mnn_neuropilot"))
        assertFalse(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.NPU, "mnn_qnn"))
        assertTrue(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.NPU, "mnn_cpu"))
    }

    @Test
    fun cpu_tier_matches_cpu_only() {
        assertTrue(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.CPU, "mnn_cpu"))
        assertFalse(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.CPU, "mnn_neuropilot"))
    }

    @Test
    fun gpu_opencl_tier_matches_opencl_backend() {
        assertTrue(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.GPU_OPENCL, "mnn_opencl"))
        assertFalse(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.GPU_OPENCL, "mnn_vulkan"))
    }

    @Test
    fun auto_tier_accepts_any_backend() {
        assertTrue(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.AUTO, "mnn_cpu"))
        assertTrue(ForcedBackendTier.loadedBackendMatchesTier(ForcedBackendTier.AUTO, "mnn_neuropilot"))
    }
}
