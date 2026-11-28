package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import org.junit.Assert.assertEquals
import org.junit.Test

class EmbeddingBackendPolicyFiveTierTest {

    @Test
    fun auto_order_opencl_then_cpu() {
        val plan = EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.AUTO)
        assertEquals(listOf("opencl", "cpu"), plan.order)
    }

    @Test
    fun legacy_vulkan_mode_normalizes_to_opencl_plan() {
        val plan = EmbeddingBackendPolicy.resolve("vulkan")
        assertEquals(listOf("opencl"), plan.order)
    }

    @Test
    fun strict_opencl_single_backend_only() {
        val plan = EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.OPENCL)
        assertEquals(listOf("opencl"), plan.order)
    }
}
