package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.ForcedBackendStrictLoadPolicy
class ForcedBackendStrictLoadPolicyTest {
    @Test
    fun auto_uses_auto_fallback_path() {
        assertFalse(ForcedBackendStrictLoadPolicy.mustUseForcedTierLoad(ForcedBackendTier.AUTO))
        assertTrue(ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(ForcedBackendTier.AUTO))
    }

    @Test
    fun forcedCpu_blocks_auto_fallback_and_allows_cpu_retry() {
        assertTrue(ForcedBackendStrictLoadPolicy.mustUseForcedTierLoad(ForcedBackendTier.CPU))
        assertTrue(ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(ForcedBackendTier.CPU))
        assertFalse(ForcedBackendStrictLoadPolicy.allowsResidencySkipKotlinUnload(ForcedBackendTier.CPU))
    }

    @Test
    fun forcedOpenCl_blocks_cpu_parse_retry() {
        assertTrue(ForcedBackendStrictLoadPolicy.mustUseForcedTierLoad(ForcedBackendTier.GPU_OPENCL))
        assertFalse(ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(ForcedBackendTier.GPU_OPENCL))
    }

    @Test
    fun forcedCpu_opencl_backend_fails_verify() {
        assertFalse(
            ForcedBackendStrictLoadPolicy.loadedBackendSatisfiesForced(
                ForcedBackendTier.CPU,
                "mnn_opencl",
            ),
        )
        assertTrue(
            ForcedBackendStrictLoadPolicy.loadedBackendSatisfiesForced(
                ForcedBackendTier.CPU,
                "mnn_cpu",
            ),
        )
    }
}
