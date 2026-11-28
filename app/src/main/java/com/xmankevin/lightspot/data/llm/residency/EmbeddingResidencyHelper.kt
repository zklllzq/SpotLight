package com.xmankevin.lightspot.data.llm.residency
import android.util.Log
import com.xmankevin.lightspot.native.MnnEmbeddingNative

import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessGraph
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
/** Embedding load/unload 驻留门控（与 Main LLM [ResidencyRetryUnloadPolicy] 对齐）。 */
object EmbeddingResidencyHelper {
    private const val TAG = "EmbeddingResidency"

    suspend fun unloadModelIfNeeded(
        forceUnload: Boolean = false,
        backendMismatch: Boolean = false,
        usePreVecLoadLock: Boolean = false,
    ): Boolean {
        if (!MnnEmbeddingNative.isLoaded()) return true
        val residency = EmbeddingAccessGraph.require().onDeviceModelResidencyController.shouldSkipSummaryIdleUnload()
        val pressure = EmbeddingAccessGraph.require().resourcePressureState.value
        val shouldUnload = ResidencyRetryUnloadPolicy.shouldForceUnloadEmbedding(
            residencySkipIdleUnload = residency,
            resourcePressure = pressure,
            forceUnload = forceUnload,
            backendMismatch = backendMismatch,
        )
        if (!shouldUnload) {
            Log.d(TAG, "unloadModelIfNeeded: skip unload (model residency)")
            V14717ResidencyDebugLog.emit(
                "embedding_unload",
                mapOf(
                    "action" to "skip",
                    "reason" to "cpu_residency_effective",
                    "residency" to residency,
                    "forceUnload" to forceUnload,
                    "backendMismatch" to backendMismatch,
                ),
            )
            return true
        }
        V14717ResidencyDebugLog.emit(
            "embedding_unload",
            mapOf(
                "action" to "unload",
                "reason" to when {
                    forceUnload -> "force"
                    backendMismatch -> "backend_mismatch"
                    pressure.anyPressure -> "pressure"
                    else -> "policy"
                },
                "residency" to residency,
            ),
        )
        return if (usePreVecLoadLock) {
            EmbeddingNpuGate.withPreVecEmbeddingLoadLock {
                MnnEmbeddingNative.unloadModel()
                true
            } ?: false
        } else {
            EmbeddingNpuGate.withStandaloneNpuEmbedding {
                MnnEmbeddingNative.unloadModel()
                true
            }
        }
    }
}
