package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import org.junit.Assert.assertEquals
import org.junit.Test

class LlmTaskRouterAutoFallbackOrderTest {

    @Test
    fun main_auto_gpu_order_opencl_only() {
        assertEquals(listOf("opencl"), ForcedBackendTier.autoGpuBackendTypes)
    }
}
