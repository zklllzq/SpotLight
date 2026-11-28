package com.xmankevin.lightspot.data.llm

import kotlinx.coroutines.flow.Flow

/**
 * 端侧大模型推理引擎抽象（对接 MNN-LLM）。
 * 所有 load/generate 在后台线程调用；结果经 Flow/callback 回主线程。
 * 按需 load/unload，不做常驻，以控制内存。
 */
interface OnDeviceLlmEngine {

    /**
     * 加载模型（OpenCL / CPU 后端）。
     * @param draftPath 可选 Draft 模型路径（Speculative Decoding，MNN 3.3.0+ 支持），为 null 时仅加载主模型
     * @param mmapDir 按槽位的 mmap 目录（tmp_path/prefix_cache 同基），为 null 时使用全局 cache 路径
     * @param cachedOpEncoderNumber 上次 OP_ENCODER_NUMBER tuning 缓存，>0 时跳过 tuning；<=0 时执行 tuning
     * @return true 表示加载成功
     */
    suspend fun loadModel(modelPath: String, draftPath: String? = null, mmapDir: String? = null, cachedOpEncoderNumber: Int = -1): Boolean

    suspend fun unloadModel()

    fun isLoaded(): Boolean

    /** 返回当前已加载模型的路径，未加载时返回 null。用于路径感知，避免不同槽位切换时重复卸载/加载同路径模型。 */
    fun currentModelPath(): String?

    /**
     * 流式生成。onToken 在后台线程回调，调用方需 withContext(Dispatchers.Main) 更新 UI。
     * @param maxNewTokens 最大生成 token 数，&lt;=0 使用引擎默认（如 8192）。Map 阶段宜传较小值（如 128）以缩短每 chunk 耗时。
     * @param prefixCacheKey 多 chunk 时复用 system 前缀 KV 的缓存键；null 表示不使用。
     * @return 完整生成文本或失败
     */
    suspend fun generate(
        systemPrompt: String,
        userPrompt: String,
        onToken: ((String) -> Unit)? = null,
        prefixCacheKey: String? = null,
        maxNewTokens: Int = -1
    ): Result<String>

    /**
     * 单次非流式生成（内部可复用 generate 并聚合）。
     * @param maxNewTokens 最大生成 token 数，&lt;=0 使用默认。分段 Map 阶段宜传 128 等小值以大幅缩短每 chunk 耗时。
     * @param prefixCacheKey 多 chunk 时复用 system 前缀 KV 的缓存键；null 表示不使用。
     */
    suspend fun generateComplete(
        systemPrompt: String,
        userPrompt: String,
        prefixCacheKey: String? = null,
        maxNewTokens: Int = -1
    ): Result<String> =
        generate(systemPrompt, userPrompt, null, prefixCacheKey, maxNewTokens)

    /**
     * 批处理生成：多序列并行 decode（MNN 不支持原生 batch API，返回 null 时路由层回退顺序执行）。
     * @param pairs (system, user) 对列表
     * @return 每序列的生成结果；null 表示失败/未加载/不支持 batch（调用方应回退 sequential）
     */
    suspend fun generateBatch(pairs: List<Pair<String, String>>): List<String>?
}
