package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.residency.ResidencyPreloadPolicy
class ResidencyPreloadPolicyTest {

    @Test
    fun openClLoaded_blocksAllPreload() {
        assertEquals(
            ResidencyPreloadPolicy.Decision.SKIP_OPENCL_BLOCK,
            ResidencyPreloadPolicy.decide(loaded = true, backend = "mnn_opencl"),
        )
    }

    @Test
    fun unloadedOrCpu_forceCpu() {
        assertEquals(
            ResidencyPreloadPolicy.Decision.PRELOAD_FORCE_CPU,
            ResidencyPreloadPolicy.decide(loaded = false, backend = ""),
        )
        assertEquals(
            ResidencyPreloadPolicy.Decision.PRELOAD_FORCE_CPU,
            ResidencyPreloadPolicy.decide(loaded = true, backend = "mnn_cpu"),
        )
    }
}
