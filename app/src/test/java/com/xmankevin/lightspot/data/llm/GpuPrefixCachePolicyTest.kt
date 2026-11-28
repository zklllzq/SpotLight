package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.GpuPrefixCachePolicy
class GpuPrefixCachePolicyTest {

    @Test
    fun `OpenCL keeps prefix cache key`() {
        assertEquals("summary_prefix", GpuPrefixCachePolicy.effectivePrefixCacheKey("opencl", "summary_prefix"))
        assertEquals("summary_prefix", GpuPrefixCachePolicy.effectivePrefixCacheKey("mnn_opencl", "summary_prefix"))
    }

    @Test
    fun `Hexagon strips prefix cache key`() {
        assertNull(GpuPrefixCachePolicy.effectivePrefixCacheKey("mnn_hexagon", "summary_prefix"))
        assertNull(GpuPrefixCachePolicy.effectivePrefixCacheKey("hexagon", "summary_prefix"))
    }

    @Test
    fun `legacy qnn and CPU keep prefix cache key`() {
        assertEquals(
            "summary_prefix",
            GpuPrefixCachePolicy.effectivePrefixCacheKey("mnn_qnn", "summary_prefix"),
        )
        assertEquals(
            "summary_prefix",
            GpuPrefixCachePolicy.effectivePrefixCacheKey("cpu", "summary_prefix"),
        )
    }
}
