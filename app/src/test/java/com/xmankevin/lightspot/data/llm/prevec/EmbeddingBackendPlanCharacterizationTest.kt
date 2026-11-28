package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 锁住 OpenCL / CPU 各档的加载顺序与争用档位；拆 NPU 死路径前后必须一致（mem-135）。 */
class EmbeddingBackendPlanCharacterizationTest {

    private fun order(mode: String, openCl: Boolean) =
        EmbeddingBackendPolicy.resolve(mode, openClSupported = openCl).order

    @Test
    fun autoMode_openClThenCpu_orCpuOnlyWithoutOpenCl() {
        assertEquals(listOf("opencl", "cpu"), order(EmbeddingBackendMode.AUTO, openCl = true))
        assertEquals(listOf("cpu"), order(EmbeddingBackendMode.AUTO, openCl = false))
    }

    @Test
    fun openClMode_strictOpenCl_orCpuWhenUnsupported() {
        assertEquals(listOf("opencl"), order(EmbeddingBackendMode.OPENCL, openCl = true))
        assertEquals(listOf("cpu"), order(EmbeddingBackendMode.OPENCL, openCl = false))
    }

    @Test
    fun cpuMode_cpuOnly() {
        assertEquals(listOf("cpu"), order(EmbeddingBackendMode.CPU, openCl = true))
        assertEquals(listOf("cpu"), order(EmbeddingBackendMode.CPU, openCl = false))
    }

    @Test
    fun legacyStoredModes_npuIsCpu_vulkanIsOpenCl() {
        assertEquals(listOf("cpu"), order("npu", openCl = true))
        assertEquals(listOf("opencl"), order("vulkan", openCl = true))
        assertEquals(listOf("opencl", "cpu"), order("garbage", openCl = true))
    }

    @Test
    fun contentionTier_followsPlanPrimaryAndLoadedBackend() {
        val tier = NativeInferenceContentionPolicy
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.GPU,
            tier.contentionTierFromEmbeddingPlan(EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.AUTO)),
        )
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.CPU,
            tier.contentionTierFromEmbeddingPlan(EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.CPU)),
        )
        assertEquals(NativeInferenceContentionPolicy.ContentionTier.GPU, tier.contentionTierFromBackendLabel("mnn_opencl"))
        assertEquals(NativeInferenceContentionPolicy.ContentionTier.CPU, tier.contentionTierFromBackendLabel("mnn_cpu"))
        assertEquals(NativeInferenceContentionPolicy.ContentionTier.NONE, tier.contentionTierFromBackendLabel(""))
    }
}
