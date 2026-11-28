package com.xmankevin.lightspot.data.llm.engine
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.OnDeviceLlmEngine
import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
/**
 * 端侧推理引擎：通过 JNI 调用 lightspot_mnn_jni（MNN-LLM 或 stub）。
 * 若为 stub，loadModel 恒失败、generate 返回 Result.failure，路由将回退云端。
 */
class MnnLlmEngine : OnDeviceLlmEngine {

    /** 记录当前已成功加载的模型路径，用于路径感知避免重复加载 */
    @Volatile
    private var loadedPath: String? = null

    override suspend fun loadModel(modelPath: String, draftPath: String?, mmapDir: String?, cachedOpEncoderNumber: Int): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("MnnLlmEngine.loadModel") {
        val ok = MnnNative.loadModel(modelPath, draftPath, mmapDir, cachedOpEncoderNumber)
        loadedPath = if (ok) modelPath else null
        if (ok) {
            MainLlmStatusSnapshot.markLoaded(
                runCatching { MnnNative.getLastLoadBackend() }.getOrDefault(""),
            )
        } else {
            MainLlmStatusSnapshot.markUnloaded()
        }
        ok
    }

    override suspend fun unloadModel() = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("MnnLlmEngine.unloadModel") {
        MnnNative.unloadModel()
        loadedPath = null
        MainLlmStatusSnapshot.markUnloaded()
    }

    override fun isLoaded(): Boolean = MainLlmStatusSnapshot.isLoaded()

    override fun currentModelPath(): String? = loadedPath

    override suspend fun generate(
        systemPrompt: String,
        userPrompt: String,
        onToken: ((String) -> Unit)?,
        prefixCacheKey: String?,
        maxNewTokens: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        val out = MnnNative.generate(systemPrompt, userPrompt, maxNewTokens, prefixCacheKey)
        if (out.isEmpty()) Result.failure(UnsupportedOperationException(OnDeviceFailureMessages.forEmptyOutput()))
        else Result.success(out)
    }

    override suspend fun generateBatch(pairs: List<Pair<String, String>>): List<String>? =
        // MNN 不支持原生 generateBatch API，返回 null，路由层回退顺序执行
        null
}
