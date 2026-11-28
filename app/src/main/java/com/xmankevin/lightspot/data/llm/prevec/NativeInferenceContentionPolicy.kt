/*
 * C++ / Kotlin 权威互指（app/src/main/cpp/mnn_jni.cpp 同步维护，改动任一侧须同步另一侧注释）：
 *
 * - **生成期权威 = C++ `GarbageGuardStreambuf`**：在 token 流里检测连续同字符刷屏并立即中止生成
 *   （置 cancel 标志与 `wasLastGenerationGarbage`）。Kotlin 不得再实现「流式中止」。
 * - **结果期权威 = Kotlin `ContentOutputGuard` / `OnDeviceOutputAnomalyPolicy`**：对已返回字符串做业务拒收
 *   （缺结构锚点、逐行垃圾、构图损坏启发式），并决定是否允许自动清 mmap。C++ 不做业务可用性判定。
 */
package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.native.MnnEmbeddingNative

/**
 * 预向量化 Embedding（[MnnEmbeddingNative]）与主 LLM（[MnnNative]）的 native 争用档位判定。
 *
 * **架构原则**：仅当二者「设置/实际运行」档位相同且主 LLM 已加载时，才需要
 * [MnnNative.waitForGenerationIdle]；档位不同则不应等待。
 *
 * 主 LLM 档位/是否加载须读 [MainLlmStatusSnapshot]，**禁止**在可能跑在 Main 的路径上
 * 同步调用 [MnnNative.isLoaded]/[MnnNative.getLastLoadBackend]（持 g_llm_mutex，load/generate
 * 期间会卡死 UI → ANR，见 2026-08-22 dropbox data_app_anr）。
 *
 * 认不出的后端标签归 [ContentionTier.NONE]。
 * 所有 Embedding 进入 JNI 前的 generation idle 等待须走本对象。
 */
object NativeInferenceContentionPolicy {

    enum class ContentionTier {
        /** 未加载 / 无法识别 / 云端 */
        NONE,
        CPU,
        GPU,
        /** Hexagon DSP。旧 qnn 标签不归入本档。 */
        NPU,
    }

    /** 由 JNI backend 标签解析争用档位（Embedding / LLM 共用）。 */
    fun contentionTierFromBackendLabel(backend: String): ContentionTier {
        if (backend.isBlank()) return ContentionTier.NONE
        val b = backend.lowercase()
        return when {
            b.contains("hexagon") -> ContentionTier.NPU
            b.contains("opencl") -> ContentionTier.GPU
            b.contains("cpu") -> ContentionTier.CPU
            else -> ContentionTier.NONE
        }
    }

    /** 由用户档位解析出的 Embedding 计划首项（尚未 load 时的预期档位）。 */
    fun contentionTierFromEmbeddingPlan(plan: EmbeddingBackendPlan): ContentionTier {
        val primary = plan.order.firstOrNull() ?: return ContentionTier.NONE
        return when (primary) {
            EmbeddingBackendPlan.BACKEND_CPU -> ContentionTier.CPU
            EmbeddingBackendPlan.BACKEND_OPENCL -> ContentionTier.GPU
            EmbeddingBackendPlan.BACKEND_HEXAGON -> ContentionTier.NPU
            else -> contentionTierFromBackendLabel(primary)
        }
    }

    /**
     * Embedding 侧争用档位：优先实际 loaded backend，否则按用户设置解析 plan。
     */
    fun embeddingContentionTier(
        configuredMode: String,
        loadedBackend: String = MnnEmbeddingNative.getEmbeddingBackend(),
    ): ContentionTier {
        if (loadedBackend.isNotBlank()) {
            return contentionTierFromBackendLabel(loadedBackend)
        }
        if (EmbeddingBackendMode.normalize(configuredMode) == EmbeddingBackendMode.HEXAGON) {
            return ContentionTier.NPU
        }
        return contentionTierFromEmbeddingPlan(EmbeddingBackendPolicy.resolve(configuredMode))
    }

    /**
     * 主 LLM 侧争用档位；未加载时为 [ContentionTier.NONE]。
     * 只读 [MainLlmStatusSnapshot]（由 [com.xmankevin.lightspot.data.llm.engine.MnnLlmEngine] 在 IO 上更新）。
     */
    fun mainLlmContentionTier(): ContentionTier {
        val (loaded, backend) = MainLlmStatusSnapshot.snapshot()
        if (!loaded) return ContentionTier.NONE
        return contentionTierFromBackendLabel(backend)
    }

    /**
     * 主模型已在 Hexagon 上，且向量化也要进 Hexagon。
     * 一块 DSP 放不下两个模型：只等生成空闲不够，向量化开始前必须先卸掉主模型。
     */
    fun residentHexagonMainBlocksEmbedding(mainBackend: String, embeddingLabel: String): Boolean {
        if (mainBackend.isBlank() || embeddingLabel.isBlank()) return false
        return contentionTierFromBackendLabel(mainBackend) == ContentionTier.NPU &&
            contentionTierFromBackendLabel(embeddingLabel) == ContentionTier.NPU
    }

    /**
     * 是否须在 Embedding JNI 前等待 [MnnNative.waitForGenerationIdle]。
     * 仅同档且主 LLM 已加载。Hexagon 同档时还要先卸主模型，见 [residentHexagonMainBlocksEmbedding]。
     */
    fun shouldWaitForGenerationIdleBeforeEmbedding(
        configuredEmbeddingMode: String,
        loadedEmbeddingBackend: String = MnnEmbeddingNative.getEmbeddingBackend(),
    ): Boolean {
        if (!MainLlmStatusSnapshot.isLoaded()) return false
        val embed = embeddingContentionTier(configuredEmbeddingMode, loadedEmbeddingBackend)
        val llm = mainLlmContentionTier()
        if (embed == ContentionTier.NONE || llm == ContentionTier.NONE) return false
        return embed == llm
    }

    /** 按 plan 加载前（尚无 loaded backend）是否可能与当前 LLM 争用 generation idle。 */
    fun shouldWaitForGenerationIdleBeforeEmbedding(plan: EmbeddingBackendPlan): Boolean {
        if (!MainLlmStatusSnapshot.isLoaded()) return false
        val embed = contentionTierFromEmbeddingPlan(plan)
        val llm = mainLlmContentionTier()
        if (embed == ContentionTier.NONE || llm == ContentionTier.NONE) return false
        return embed == llm
    }

    /**
     * 预向量化是否须因端侧 LLM 前台队列/任务而让路。
     * 与 [shouldWaitForGenerationIdleBeforeEmbedding] 同原则：仅同档争用才让路。
     */
    fun shouldPreVectorizationYieldToOnDeviceWork(
        configuredEmbeddingMode: String,
        loadedEmbeddingBackend: String = MnnEmbeddingNative.getEmbeddingBackend(),
    ): Boolean {
        if (!MainLlmStatusSnapshot.isLoaded()) return false
        val embed = embeddingContentionTier(configuredEmbeddingMode, loadedEmbeddingBackend)
        val llm = mainLlmContentionTier()
        if (embed == ContentionTier.NONE || llm == ContentionTier.NONE) return false
        return embed == llm
    }
}
