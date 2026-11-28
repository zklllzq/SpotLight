package com.xmankevin.lightspot.data.llm.engine
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessGraph
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.llm.residency.EmbeddingResidencyHelper
/**
 * 端侧 Embedding：通过 JNI 调用 lightspot_mnn_jni（stub 或 MNN-LLM embedding）。
 * 若为 stub，loadModel 恒失败、encode 返回 null。
 * 独立路径经 [EmbeddingNpuGate] 与 SUMMARY/播客等端侧生成错峰，避免同档并行导致极长 encodeBatch。
 */
class MnnEmbedding : OnDeviceEmbedding {

    override suspend fun loadModel(modelPath: String): Boolean = withContext(Dispatchers.IO) {
        val mode = EmbeddingAccessGraph.require().onDeviceLlmDataStore.getEmbeddingBackendMode()
        val openClOk = EmbeddingAccessGraph.require().onDeviceLlmDataStore.getOpenClSupported()
        val hexagonOk = EmbeddingAccessGraph.require().onDeviceLlmDataStore.getHexagonSupported()
        val plan = com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy.resolve(
            mode,
            openClSupported = openClOk,
            hexagonSupported = hexagonOk,
        )
        if (plan.order.isEmpty()) return@withContext false
        EmbeddingNpuGate.withStandaloneNpuEmbedding {
            MnnEmbeddingNative.loadModel(modelPath, plan.order)
        }
    }

    override suspend fun unloadModel() {
        withContext(Dispatchers.IO) {
            EmbeddingResidencyHelper.unloadModelIfNeeded(forceUnload = false, backendMismatch = false)
        }
    }

    override fun isLoaded(): Boolean = MnnEmbeddingNative.isLoaded()

    override fun loadedBackendLabel(): String = MnnEmbeddingNative.getEmbeddingBackend()

    override suspend fun encode(text: String): FloatArray? = withContext(Dispatchers.IO) {
        EmbeddingNpuGate.withStandaloneNpuEmbedding { MnnEmbeddingNative.encode(text) }
    }

    override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = withContext(Dispatchers.IO) {
        EmbeddingNpuGate.withStandaloneNpuEmbedding { MnnEmbeddingNative.encodeBatch(texts) }
    }

    /** 预向量化专用：mutex-only 快路径，避免与 SUMMARY load 争用 full gate 导致长期无 chunk。 */
    internal suspend fun encodeBatchForBackgroundPreVectorization(texts: List<String>): PreVecEncodeBatchResult =
        withContext(Dispatchers.IO) {
            var lockAcquired = false
            val vectors = EmbeddingNpuGate.withPreVecEmbeddingLock {
                lockAcquired = true
                MnnEmbeddingNative.encodeBatch(texts)
            }
            PreVecEncodeBatchResult(deferred = !lockAcquired, vectors = vectors)
        }
}

/** 预向量化 batch encode 结果（区分 gate 让路与真实 encode 失败）。 */
internal data class PreVecEncodeBatchResult(
    val deferred: Boolean,
    val vectors: List<FloatArray>?,
)
