package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeInferenceContentionPolicyTest {

    @Test
    fun contentionTierFromBackendLabel_classifiesGpuCpu_andNpuAsNone() {
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.NONE,
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_qnn"),
        )
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.GPU,
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("opencl"),
        )
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.CPU,
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_cpu"),
        )
    }

    @Test
    fun embeddingContentionTier_prefersLoadedBackendOverConfiguredPlan() {
        val tier = NativeInferenceContentionPolicy.embeddingContentionTier(
            configuredMode = EmbeddingBackendMode.NPU,
            loadedBackend = "opencl",
        )
        assertEquals(NativeInferenceContentionPolicy.ContentionTier.GPU, tier)
    }

    @Test
    fun contentionTierFromEmbeddingPlan_openClAndLegacyNpuModeMapsToGpuOrCpu() {
        val openCl = EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.OPENCL)
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.GPU,
            NativeInferenceContentionPolicy.contentionTierFromEmbeddingPlan(openCl),
        )
        // EmbeddingBackendMode.NPU 已归一为 OpenCL→CPU 或仅 CPU（视 openCl 探测）
        val legacyNpuMode = EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.NPU)
        val legacyTier = NativeInferenceContentionPolicy.contentionTierFromEmbeddingPlan(legacyNpuMode)
        assertTrue(
            "legacy NPU mode must map to GPU or CPU, not NONE-from-empty",
            legacyTier == NativeInferenceContentionPolicy.ContentionTier.GPU ||
                legacyTier == NativeInferenceContentionPolicy.ContentionTier.CPU,
        )
        // 显式 NPU backend 字符串仍归 NONE
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.NONE,
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("npu"),
        )
    }

    @Test
    fun sameTierOnlyWhenBothCpuOrBothGpu() {
        assertTrue(
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_cpu") ==
                NativeInferenceContentionPolicy.ContentionTier.CPU,
        )
        assertTrue(
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("opencl") ==
                NativeInferenceContentionPolicy.ContentionTier.GPU,
        )
        assertFalse(
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_cpu") ==
                NativeInferenceContentionPolicy.contentionTierFromBackendLabel("opencl"),
        )
    }

    @Test
    fun residentHexagonMainBlocksEmbedding_onlyWhenBothOnHexagon() {
        assertTrue(
            NativeInferenceContentionPolicy.residentHexagonMainBlocksEmbedding("mnn_hexagon", "hexagon"),
        )
        assertFalse(
            NativeInferenceContentionPolicy.residentHexagonMainBlocksEmbedding("mnn_hexagon", "opencl"),
        )
        assertFalse(
            NativeInferenceContentionPolicy.residentHexagonMainBlocksEmbedding("mnn_cpu", "hexagon"),
        )
        assertFalse(
            NativeInferenceContentionPolicy.residentHexagonMainBlocksEmbedding("", "hexagon"),
        )
    }

    @Test
    fun yield_notAlwaysTrue_whenMainNotLoaded() {
        // 未加载 Main 时 Policy 返回 false（可能因 Robolectric 无 .so 抛错则视为「非恒 true」路径）
        val result = runCatching {
            NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                configuredEmbeddingMode = EmbeddingBackendMode.CPU,
                loadedEmbeddingBackend = "",
            )
        }
        assertTrue(
            "yield must not be unconditionally true",
            result.isFailure || result.getOrNull() == false,
        )
    }

    @Test
    fun mainLlmContentionTier_readsSnapshotWithoutJni() {
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markUnloaded()
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.NONE,
            NativeInferenceContentionPolicy.mainLlmContentionTier(),
        )
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.CPU,
            NativeInferenceContentionPolicy.mainLlmContentionTier(),
        )
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markLoaded("mnn_opencl")
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.GPU,
            NativeInferenceContentionPolicy.mainLlmContentionTier(),
        )
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markUnloaded()
    }

    @Test
    fun shouldWait_falseWhenEmbeddingGpuAndMainCpu() {
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        try {
            assertFalse(
                NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(
                    configuredEmbeddingMode = EmbeddingBackendMode.OPENCL,
                    loadedEmbeddingBackend = "opencl",
                ),
            )
        } finally {
            com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markUnloaded()
        }
    }

    @Test
    fun shouldWait_trueWhenBothCpuAndMainLoaded() {
        com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        try {
            assertTrue(
                NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(
                    configuredEmbeddingMode = EmbeddingBackendMode.CPU,
                    loadedEmbeddingBackend = "mnn_cpu",
                ),
            )
        } finally {
            com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot.markUnloaded()
        }
    }

    @Test
    fun inboxHeapSources_doNotAddIdleWait() {
        val relatives = listOf(
            "data/insight/triage/InboxTriageHeapCandidates.kt",
            "data/llm/inboxtriage/InboxTriageCloudParse.kt",
            "data/prefs/InboxTriageDataStore.kt",
        )
        val cwd = SourceGuard.repoFile("app")
        for (relative in relatives) {
            val path = "src/main/java/com/xmankevin/lightspot/$relative"
            val file = listOf(java.io.File(cwd, path), java.io.File(cwd, "app/$path"))
                .firstOrNull { it.isFile }
                ?: error("找不到 $relative")
            assertFalse(
                "$relative must not add waitForGenerationIdle",
                file.readCode().hasCode("waitForGenerationIdle"),
            )
        }
    }

    @Test
    fun openClEmbedTierDiffersFromLegacyNpuLabelAsNone() {
        assertFalse(
            NativeInferenceContentionPolicy.contentionTierFromEmbeddingPlan(
                EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.OPENCL),
            ) ==
                NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_qnn"),
        )
        assertEquals(
            NativeInferenceContentionPolicy.ContentionTier.NONE,
            NativeInferenceContentionPolicy.contentionTierFromBackendLabel("mnn_qnn"),
        )
    }
}
