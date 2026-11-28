package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.prevec.NativeInferenceContentionPolicy
import org.junit.Assert.assertFalse
import org.junit.Test

class OnDeviceRunningMutexTest {

    @Test
    fun yieldToOnDeviceWorkOnlyWhenMainLlmLoadedAndSameTier() {
        // JVM 单测无主 LLM 加载态 → 异档/未加载均不让路（见 on-device-llm-optimization 争用档位铁律）
        assertFalse(
            NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                configuredEmbeddingMode = "opencl",
                loadedEmbeddingBackend = "opencl",
            ),
        )
        assertFalse(
            NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                configuredEmbeddingMode = "cpu",
                loadedEmbeddingBackend = "mnn_cpu",
            ),
        )
    }
}
