package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.ForcedBackendReusePolicy
class ForcedBackendReusePolicyTest {
    @Test
    fun autoForced_alwaysReusable() {
        assertTrue(
            ForcedBackendReusePolicy.mayReuseLoadedEngine(
                ForcedBackendTier.AUTO,
                "mnn_opencl",
                ForcedBackendTier.GPU_OPENCL,
            ),
        )
    }

    @Test
    fun forcedCpu_withOpenclBackend_mustNotReuse() {
        assertFalse(
            ForcedBackendReusePolicy.mayReuseLoadedEngine(
                ForcedBackendTier.CPU,
                "mnn_opencl",
                ForcedBackendTier.CPU,
            ),
        )
    }

    @Test
    fun forcedCpu_withCpuBackend_mayReuse() {
        assertTrue(
            ForcedBackendReusePolicy.mayReuseLoadedEngine(
                ForcedBackendTier.CPU,
                "mnn_cpu",
                ForcedBackendTier.CPU,
            ),
        )
    }

    @Test
    fun forcedGpu_withCpuBackend_mustNotReuse() {
        assertFalse(
            ForcedBackendReusePolicy.mayReuseLoadedEngine(
                ForcedBackendTier.GPU_OPENCL,
                "mnn_cpu",
                ForcedBackendTier.GPU_OPENCL,
            ),
        )
    }
}
