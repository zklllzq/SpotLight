package com.xmankevin.lightspot.test.guard

import com.xmankevin.lightspot.cli.CliForcedTier
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 折叠 NPU 死路径：v14716 / v14717 / v14804NpuDeadPath。 */
class NpuRemovedGuardTest {

    @Test
    fun npuRuntimeShimsAreDeleted() {
        assertFalse(SourceGuard.exists("native/QnnEnv.kt"))
        assertFalse(SourceGuard.exists("util/platform/SocNpuLabel.kt"))
        assertFalse(SourceGuard.exists("data/llm/engine/ModelNpuSupportCoordinator.kt"))
        assertFalse(SourceGuard.exists("data/llm/engine/ModelArchitectureProbe.kt"))
        assertFalse(SourceGuard.exists("data/llm/engine/ModelNpuSupportPolicy.kt"))
        assertFalse(SourceGuard.exists("data/llm/engine/OnDeviceNpuTelemetry.kt"))
        assertFalse(SourceGuard.exists("data/llm/policy/NpuGarbageCounterHelper.kt"))
        assertFalse(SourceGuard.exists("data/llm/policy/NpuOpEncoderTuningGate.kt"))
        assertFalse(SourceGuard.repoFile("app/src/main/cpp/qnn_htp_bridge.cpp").exists())
    }

    /** 主模型 / 设置页 / 展示层的 NPU 读写与识别已拆，不得回潮。 */
    @Test
    fun mainModelAndDisplayHaveNoNpuDeadPath() {
        val forbidden = listOf(
            "setUseQnnNpu",
            "setUseMtkNpu",
            "setForceDraftOnNpu",
            "getForceDraftOnNpu",
            "setNpuTuningEnabled",
            "getQnnFallbackOccurred",
            "getMtkFallbackOccurred",
            "LOAD_ERR_NPU_HEALTH",
            "QnnEnv",
            "SocNpuLabel",
            "ModelNpuSupport",
            "ModelArchitectureProbe",
            "modelNpuSupportCoordinator",
            "npuGarbageCounter",
            "NpuGarbageCounter",
            "OnDeviceNpuTelemetry",
            "NpuOpEncoderTuningGate",
            "resolveNpuOpEncoderTuningEnabled",
            "isNpuBackendForOpEncoderCache",
            "shouldSkipQueryExpansionForBadNpu",
            "debugNpuTuningEnabled",
            "npuFirstLoadTuningAllowed",
            "setDebugNpuTuningEnabled",
            "setNpuFirstLoadTuningAllowed",
            "refreshNpuSupport",
            "npuGarbageSkip",
            "inboxTriageMainOnly",
            "getMnnCacheVersion",
        )
        val hits = SourceGuard.relativePaths { _, text -> forbidden.any { text.contains(it) } }
        assertTrue("NPU 死路径回潮：$hits", hits.isEmpty())
    }

    @Test
    fun cmakeMustNotCompileQnnProbe() {
        val cmake = SourceGuard.repoFile("app/src/main/cpp/CMakeLists.txt").readCode()
        assertFalse(cmake.contains("qnn_probe.cpp"))
        assertFalse(cmake.contains("copy_qnn_libs"))
        assertFalse(cmake.contains("copy_neuropilot_libs"))
        assertFalse(cmake.contains("LIGHTSPOT_HAS_QNN_HEADERS"))
        assertFalse(cmake.contains("LIGHTSPOT_PACK_NPU_RUNTIME"))
    }

    @Test
    fun storedNpuDemotesToCpu() {
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.coerce(ForcedBackendTier.NPU))
        assertEquals(ForcedBackendTier.CPU, ForcedBackendTier.migrateStoredTierToFourTier(1, fiveTierSchema = true))
        assertEquals(EmbeddingBackendMode.CPU, EmbeddingBackendMode.normalize("npu"))
    }

    @Test
    fun settingsLevelsNeverIncludeNpu() {
        assertFalse(ForcedBackendTier.NPU in ForcedBackendTier.exposedSettingsLevels(openClSupported = true))
        assertFalse(ForcedBackendTier.NPU in ForcedBackendTier.exposedSettingsLevels(openClSupported = false))
        assertTrue(ForcedBackendTier.AUTO in ForcedBackendTier.exposedSettingsLevels(true))
        assertTrue(ForcedBackendTier.GPU_OPENCL in ForcedBackendTier.exposedSettingsLevels(true))
        assertTrue(ForcedBackendTier.CPU in ForcedBackendTier.exposedSettingsLevels(true))
        assertFalse(ForcedBackendTier.HEXAGON in ForcedBackendTier.exposedSettingsLevels(openClSupported = true))
        assertTrue(
            ForcedBackendTier.HEXAGON in ForcedBackendTier.exposedSettingsLevels(
                openClSupported = true,
                hexagonSupported = true,
            ),
        )
    }

    @Test
    fun embeddingAutoIsOpenClThenCpuWithoutNpu() {
        val auto = EmbeddingBackendPolicy.resolve(EmbeddingBackendMode.AUTO)
        assertEquals(listOf("opencl", "cpu"), auto.order)
    }

    /** 预向量化 / Embedding 加载链上的严格 NPU、后台受限重试、NPU 暂停文案已拆，不得回潮。 */
    @Test
    fun embeddingLoadChainHasNoNpuDeadPath() {
        val forbidden = listOf(
            "strictNpu",
            "containsNpu",
            "plan.npuUnsupportedReason",
            "npuUnsupportedReason: String?",
            "planTouchesNpu",
            "strictNpuPlanOrNull",
            "NpuStrictRetryBudget",
            "NpuStrictFailureAction",
            "npuRetryBudget",
            "autoNpuFallbackToCpuSession",
            "maybeRetryNpuAfterUnlockByPolling",
            "markPreVecNpuUnavailableAllLanes",
            "markPreVecLaneNpuPaused",
            "PREVEC_NPU_BACKGROUND_PAUSED_REASON",
            "isPreVectorizationNpuBackgroundPausedReason",
            "RestrictedByBackgroundNpu",
            "NPU_LOAD_TIMEOUT_MS",
            "BACKEND_NPU_QNN",
            "BACKEND_NPU_NEUROPILOT",
            "setAllowQnnForEmbedding",
            "shouldDeferBackgroundNpuWork",
        )
        val hits = SourceGuard.relativePathsAcrossSourceSets { _, text -> forbidden.any { text.contains(it) } }
        assertTrue("NPU 死路径回潮：$hits", hits.isEmpty())
        assertFalse(SourceGuard.exists("data/llm/prevec/NpuStrictRetryBudget.kt"))
    }

    @Test
    fun variantAlwaysMain() {
        assertEquals(OnDeviceLlmVariant.MAIN, OnDeviceLlmVariant.forceMain(OnDeviceLlmVariant.MAIN_LITE))
        assertEquals(OnDeviceLlmVariant.MAIN, OnDeviceLlmVariant.forceMain("main_lite"))
    }

    @Test
    fun cmakeAndGradleDoNotPackNpuRuntime() {
        val cmake = SourceGuard.repoFile("app/src/main/cpp/CMakeLists.txt").readCode()
        assertFalse(cmake.contains("QNN_SDK_PATH"))
        assertFalse(cmake.contains("NEUROPILOT_SDK_PATH"))
        val gradle = SourceGuard.repoFile("app/build.gradle.kts").readCode()
        assertFalse(gradle.contains("-DQNN_SDK"))
        assertFalse(gradle.contains("-DNEUROPILOT_SDK"))
    }

    @Test
    fun settingsScreensDropNpuAndLiteUi() {
        val llm = SourceGuard.read("ui/screens/LlmSettingsScreen.kt")
        val cap = SourceGuard.read("ui/screens/AiCapabilitySettingsScreen.kt")
        assertFalse(llm.hasCode("MainLiteModelCard"))
        assertFalse(llm.hasCode("EmbeddingBackendMode.NPU"))
        assertFalse(llm.hasCode("NPU OP_ENCODER"))
        assertFalse(cap.hasCode("Main Lite"))
        assertTrue(cap.hasCode("OnDeviceBackendRowVisibility.shouldShowBackendRows"))
        assertTrue(llm.hasCode("OnDeviceBackendRowVisibility.shouldShowBackendRows"))
    }

    @Test
    fun jniLibsHasNoQnnRuntime() {
        val dir = SourceGuard.repoFile("app/src/main/jniLibs/arm64-v8a")
        if (!dir.isDirectory) return
        val names = dir.list()?.toList().orEmpty()
        assertFalse(names.any { it.contains("Qnn", ignoreCase = true) })
        assertFalse(names.any { it.contains("neuro", ignoreCase = true) })
    }

    @Test
    fun noEnsureEmbeddingLoadedNpuOnlyCallSites() {
        val hits = SourceGuard.relativePaths { _, text -> text.hasCode("ensureEmbeddingLoadedNpuOnly") }
        assertTrue("unexpected ensureEmbeddingLoadedNpuOnly: $hits", hits.isEmpty())
    }

    @Test
    fun loadModelAutoFallbackMustNotProbeNpuMmap() {
        val text = SourceGuard.read("data/llm/engine/LlmAutoFallbackLoad.kt")
        val idx = text.indexOf("suspend fun loadModelAutoFallback")
        assertFalse("loadModelAutoFallback missing", idx < 0)
        val nextPrivate = text.indexOf("\n    private suspend fun", idx + 10)
        val body = text.substring(idx, if (nextPrivate < 0) text.length else nextPrivate)
        assertFalse(
            "autoFallback must not load mmap npu",
            body.hasCode("mmapDirForBackend(\"npu\")") || body.hasCode("mmapPathFor(\"npu\")"),
        )
    }

    @Test
    fun jniMustNotExposeNpuSetters() {
        val jni = SourceGuard.repoFile("app/src/main/cpp/mnn_jni.cpp").readCode()
        val stub = SourceGuard.repoFile("app/src/main/cpp/mnn_jni_stub.cpp").readCode()
        listOf(
            "setUseQnnNpuNative",
            "setUseMtkNpuNative",
            "setForceDraftOnNpuNative",
            "setNpuTuningEnabledNative",
            "setAllowQnnForEmbeddingNative",
            "setEmbeddingBackendModeNative",
            "getMnnCacheVersionNative",
        ).forEach { name ->
            assertFalse("mnn_jni 不得再暴露 $name", jni.contains(name))
            assertFalse("stub 不得再暴露 $name", stub.contains(name))
        }
    }

    /**
     * JNI 只加载 OpenCL / CPU：NPU 开关、健康检查、探针、构图缓存与 npu 后端配置不得回潮。
     * `g_force_draft_npu` 由 libMNN 自己定义（third_party draftmodel.cpp），JNI 不得重复定义，免得 MNN 升级时符号冲突。
     */
    @Test
    fun jniHasNoNpuBackendPaths() {
        val jni = SourceGuard.repoFile("app/src/main/cpp/mnn_jni.cpp").readCode()
        listOf(
            "g_force_draft_npu",
            "g_use_qnn_npu",
            "g_use_mtk_npu",
            "g_allow_qnn_for_embedding",
            "g_npu_tuning_enabled",
            "g_qnn_fallback_occurred",
            "npuHealthCheck",
            "kLoadErrNpuHealth",
            "probeEmbeddingRunsOnNpuFast",
            "invalidateStaleNpuCache",
            "deleteCompiledNpuCacheBinFiles",
            "logDspSearchPathDiagnostics",
            "npu_model_dir",
            "\"neuropilot\"",
            "== \"npu\"",
        ).forEach { token ->
            assertFalse("mnn_jni 不得再含 $token", jni.contains(token))
        }
    }

    @Test
    fun cliForcedTierMustNotPersistNpuTier() {
        assertEquals(ForcedBackendTier.AUTO, CliForcedTier.parse(0))
        assertEquals(ForcedBackendTier.GPU_OPENCL, CliForcedTier.parse(1))
        assertEquals(ForcedBackendTier.CPU, CliForcedTier.parse(2))
        assertEquals(ForcedBackendTier.HEXAGON, CliForcedTier.parse(3))
        assertEquals(null, CliForcedTier.parse(4))
        val source = SourceGuard.read("cli/CliForcedTier.kt")
        assertFalse(source.hasCode("ForcedBackendTier.NPU"))
    }

    @Test
    fun buildDoesNotEnableVulkanOrQnn() {
        val setup = SourceGuard.repoFile("scripts/setup-mnn-llm.sh").readCode()
        assertFalse(setup.contains("MNN_VULKAN=true"))
        assertFalse(setup.contains("MNN_VULKAN=ON"))
        assertFalse(setup.contains("-DMNN_QNN"))
        assertFalse(setup.contains("MNN_NEUROPILOT"))
        assertTrue(setup.contains("-DMNN_VULKAN=OFF"))
        assertTrue(setup.contains("-DMNN_OPENCL=true"))
        assertTrue(setup.contains("-DMNN_HEXAGON=ON"))
        assertFalse(SourceGuard.repoFile("scripts/ensure-qairt-from-qik.sh").exists())
        assertFalse(SourceGuard.repoFile("scripts/qairt-extract-docker.sh").exists())
        val jni = SourceGuard.repoFile("app/src/main/cpp/mnn_jni.cpp").readCode()
        assertFalse(jni.contains("g_use_vulkan"))
        assertFalse(jni.contains("setUseVulkanNative"))
        val native = SourceGuard.read("native/MnnNative.kt")
        assertFalse(native.hasCode("setUseVulkan"))
        val mmapPolicy = SourceGuard.read("data/llm/residency/ResidencyRetryUnloadPolicy.kt")
        assertFalse("mmap 分桶不得再认旧 QNN / NeuroPilot 标签", mmapPolicy.hasText("qnn") || mmapPolicy.hasText("neuropilot"))
        listOf(
            "data/llm/policy/GpuPrefixCachePolicy.kt",
            "data/llm/prevec/NativeInferenceContentionPolicy.kt",
            "data/llm/residency/ResidencyRetryUnloadPolicy.kt",
            "data/llm/residency/ModelResidencyEligibility.kt",
            "data/llm/engine/LlmEngineLoad.kt",
            "data/llm/engine/LlmAutoFallbackLoad.kt",
        ).forEach { path ->
            assertFalse("$path 不得再把 vulkan 当运行时后端", SourceGuard.read(path).hasCode("vulkan"))
        }
    }

    @Test
    fun embeddingPolicyAndColdStartMustNotProbeSocNpu() {
        val policy = SourceGuard.read("data/llm/prevec/EmbeddingBackendPolicy.kt")
        assertFalse(policy.hasCode("SocNpuLabel.isMtkSoc()"))
        assertFalse(policy.hasCode("SocNpuLabel.isQcommSoc()"))
        val blockers = SourceGuard.read("data/llm/prevec/PreVecWorkBlockers.kt")
        assertFalse("恒 false 的 embeddingTouchesNpu 配置位已删，不得再加回", blockers.hasCode("embeddingTouchesNpu"))
        assertFalse(blockers.hasCode("refreshEmbeddingTouchesNpu"))
        assertFalse(blockers.hasCode("planTouchesNpu"))
        assertFalse(blockers.hasCode("EmbeddingBackendPolicy.resolve"))
        assertTrue(blockers.hasCode("fun cacheEmbeddingBackendMode(mode: String)"))
        val init = SourceGuard.read("AppContainer.kt")
            .let { KotlinAst.functionTail(it, "init") }
        assertFalse(init.hasCode("modelNpuSupportCoordinator.refreshAll()"))
        assertFalse(init.hasCode("getNpuDisplayName()"))
        assertFalse(init.hasCode("SocNpuLabel"))
    }
}
