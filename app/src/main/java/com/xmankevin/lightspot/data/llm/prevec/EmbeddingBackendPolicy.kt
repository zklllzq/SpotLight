package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode

/**
 * Embedding 后端加载计划：由 [EmbeddingBackendPolicy.resolve] 按用户档位解析，
 * 作为 native 加载的**显式**后端顺序（消除 Kotlin 档位与 native g_embedding_backend_mode 的双真相）。
 *
 * @param order 有序后端列表（native config backend_type："opencl" / "cpu"）。
 */
data class EmbeddingBackendPlan(
    val order: List<String>,
) {
    companion object {
        const val BACKEND_CPU = "cpu"
        const val BACKEND_OPENCL = "opencl"
        const val BACKEND_HEXAGON = "hexagon"
    }
}

/**
 * Embedding 后端策略（纯函数）：
 * - cpu → ["cpu"]；
 * - opencl → ["opencl"]（单后端，失败不回 CPU）；机型不支持 OpenCL 时 ["cpu"]；
 * - hexagon → ["hexagon"]（失败不回落）；机型不支持时按自动档；
 * - auto → 支持 Hexagon 时 Hexagon → OpenCL → CPU，否则 OpenCL → CPU。
 * 旧存的 npu 档经 [EmbeddingBackendMode.normalize] 归为 cpu。
 */
object EmbeddingBackendPolicy {

    fun resolve(
        mode: String,
        openClSupported: Boolean = true,
        hexagonSupported: Boolean = false,
    ): EmbeddingBackendPlan {
        val cpuOnly = listOf(EmbeddingBackendPlan.BACKEND_CPU)
        val auto = buildList {
            if (hexagonSupported) add(EmbeddingBackendPlan.BACKEND_HEXAGON)
            if (openClSupported) add(EmbeddingBackendPlan.BACKEND_OPENCL)
            add(EmbeddingBackendPlan.BACKEND_CPU)
        }
        return when (EmbeddingBackendMode.normalize(mode)) {
            EmbeddingBackendMode.CPU -> EmbeddingBackendPlan(cpuOnly)
            EmbeddingBackendMode.OPENCL -> EmbeddingBackendPlan(
                if (openClSupported) listOf(EmbeddingBackendPlan.BACKEND_OPENCL) else cpuOnly,
            )
            EmbeddingBackendMode.HEXAGON -> EmbeddingBackendPlan(
                if (hexagonSupported) listOf(EmbeddingBackendPlan.BACKEND_HEXAGON) else auto,
            )
            else -> EmbeddingBackendPlan(auto)
        }
    }
}
