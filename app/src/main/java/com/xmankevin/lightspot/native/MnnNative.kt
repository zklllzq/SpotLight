package com.xmankevin.lightspot.native

import android.util.Log

/**
 * JNI 桥接端侧 MNN-LLM：加载模型、生成文本。
 * 槽位、backend、pipeline（含 speculative / lookahead）与 mmap 路径须与部署包及 MNN 3.5 推荐配置一致；
 * 对照桌面官方 `Qwen3.5-4B-MNN-Official` 时以本类 [loadModel] 实际传入参数为准。
 * 若未链接真实实现（仅编译 stub），loadModel/isLoaded 恒为 false，generate 返回空字符串表示失败。
 */
object MnnNative {

    private const val TAG = "MnnNative"

    /** 与 JNI kLoadErr_* 一致，供 [loadModel] 失败后判断是否可安全再试一次 native load */
    const val LOAD_ERR_NONE = 0
    const val LOAD_ERR_REFUSED_GENERATION_IN_PROGRESS = 1
    const val LOAD_ERR_EMPTY_CONFIG = 2
    const val LOAD_ERR_CREATE_LLM = 3
    const val LOAD_ERR_BACKEND_LOAD = 4
    const val LOAD_ERR_WARMUP_FATAL = 5

    @Volatile private var loaded = false
    @Volatile private var loadFailed = false

    fun ensureLoaded(): Boolean {
        if (loaded) return true
        if (loadFailed) return false
        synchronized(this) {
            if (loaded) return true
            if (loadFailed) return false
            try {
                System.loadLibrary("lightspot_mnn_jni")
                loaded = true
                Log.d(TAG, "System.loadLibrary(lightspot_mnn_jni) succeeded")
                return true
            } catch (e: UnsatisfiedLinkError) {
                loadFailed = true
                Log.e(TAG, "System.loadLibrary(lightspot_mnn_jni) failed: ${e.message}")
                return false
            }
        }
    }

    /**
     * 初始化 MNN（设置 cache 路径、注册 backend 等）。
     * 应在 ensureLoaded() 之后、loadModel() 之前调用，通常由 AppContainer 在启动时调用一次。
     */
    fun initMnn(cacheDir: String) {
        if (!ensureLoaded()) return
        initMnnNative(cacheDir)
    }

    /** Hexagon NPU：为 true 时 loadModel 使用 hexagon，并关掉 OpenCL。 */
    fun setUseHexagon(enabled: Boolean) {
        if (!ensureLoaded()) return
        setUseHexagonNative(enabled)
    }

    /** OpenCL GPU 后端：为 true 时 loadModel 使用 OpenCL GPU，由路由层 L4 级别设置。 */
    fun setUseOpenCl(enabled: Boolean) {
        if (!ensureLoaded()) return
        setUseOpenClNative(enabled)
    }

    /** Fix 37 A5: N-gram Lookahead 开关，默认 false；由 LlmSettings DataStore 控制，ensureEngineLoaded 前调用。 */
    fun setLookaheadEnabled(enabled: Boolean) {
        if (!ensureLoaded()) return
        setLookaheadEnabledNative(enabled)
    }

    /** Draft 投机解码预测长度（2–8），由路由层按任务类型动态设置。 */
    fun setDraftPredictLength(length: Int) {
        if (!ensureLoaded()) return
        setDraftPredictLengthNative(length.coerceIn(2, 8))
    }

    /** Fix 38 A5: Qwen3 thinking mode，按任务类型由路由层在生成前设置（当前 6 个任务均禁用）。 */
    fun setEnableThinking(enabled: Boolean) {
        if (!ensureLoaded()) return
        setEnableThinkingNative(enabled)
    }

    /** MNN power 模式 — "high"(短任务), "normal"(长任务), "low"(后台批量)；加载期配置，由路由层在 load 前调用。 */
    fun setPowerMode(mode: String) {
        if (!ensureLoaded()) return
        setPowerModeNative(mode)
    }

    /**
     * 在**无进行中的 generate** 时重置 LLM 会话（与 generate 前 reset 路径对齐）。
     * 用于解析失败等同后端重试前清理脏状态，减少不必要的 unload→CPU 兜底。
     */
    fun resetLlmSession() {
        if (!ensureLoaded()) return
        resetLlmSessionNative()
    }

    /** 上次 [loadModel] / native load 失败原因，与 [LOAD_ERR_*] 一致；成功或未加载时为 [LOAD_ERR_NONE]。 */
    fun getLastLoadModelErrorCode(): Int {
        if (!ensureLoaded()) return LOAD_ERR_NONE
        return getLastLoadModelErrorCodeNative()
    }

    /** @return true 表示加载成功；draftPath 为 Draft 模型路径（Speculative Decoding），可为 null；mmapDir 为按槽位 mmap 目录，可为 null；cachedOpEncoderNumber 为上次 tuning 缓存值，>0 时跳过 tuning */
    fun loadModel(modelPath: String, draftPath: String? = null, mmapDir: String? = null, cachedOpEncoderNumber: Int = -1): Boolean {
        if (!ensureLoaded()) {
            Log.e(TAG, "loadModel: ensureLoaded()=false (library not loaded or loadFailed), path=$modelPath")
            return false
        }
        Log.d(TAG, "calling loadModelNative path=$modelPath draftPath=$draftPath mmapDir=$mmapDir cachedOpEncoder=$cachedOpEncoderNumber")
        var result = loadModelNative(modelPath, draftPath, mmapDir, cachedOpEncoderNumber)
        if (!result) {
            val code = getLastLoadModelErrorCodeNative()
            if (code != LOAD_ERR_REFUSED_GENERATION_IN_PROGRESS) {
                Log.w(TAG, "loadModel: first load failed (code=$code), retrying loadModelNative once")
                result = loadModelNative(modelPath, draftPath, mmapDir, cachedOpEncoderNumber)
                Log.d(TAG, "loadModelNative retry returned $result (post code=${getLastLoadModelErrorCodeNative()})")
            } else {
                Log.w(TAG, "loadModel: first load failed and Kotlin retry skipped (code=$code)")
            }
        }
        Log.d(TAG, "loadModel final result=$result")
        return result
    }

    /** 上次 loadModel 后 OP_ENCODER_NUMBER tuning 结果（或使用的缓存值），供分设备缓存；未加载或未 tuning 时返回 0 */
    fun getLastTuningOpEncoderNumber(): Int {
        if (!ensureLoaded()) return 0
        return getLastTuningOpEncoderNumberNative()
    }

    /**
     * 对已加载模型按给定 prefill 长度串行 warmup，并同步刷 OpenCL runtime cache。
     * 导入冷编译与 Debug 压测共用。
     * @return 汇总字符串；失败以 `error:` 开头。
     */
    fun warmupOpenClChunkSizes(sizes: IntArray): String {
        if (!ensureLoaded()) return "error:library_not_loaded"
        if (sizes.isEmpty()) return "error:empty_sizes"
        return debugWarmupChunkSizesNative(sizes)
    }

    /** Debug 别名，见 [warmupOpenClChunkSizes]。 */
    fun debugWarmupChunkSizes(sizes: IntArray): String = warmupOpenClChunkSizes(sizes)

    fun unloadModel() {
        if (loaded) unloadModelNative()
    }

    fun isLoaded(): Boolean {
        if (!ensureLoaded()) return false
        return isLoadedNative()
    }

    /**
     * 同步生成完整回复（内部为 generate_init + prefill + 循环 generate(1)，支持取消与 yield）。
     * @param maxNewTokens 最大生成 token 数，&lt;=0 使用默认上限 8192。
     * @param prefixCacheKey 多 chunk 路径下复用 system 前缀 KV 的缓存键；为 null 或空则不用 prefix cache。
     * @return 生成内容；空字符串表示失败或未加载。
     */
    fun generate(systemPrompt: String, userPrompt: String, maxNewTokens: Int = -1, prefixCacheKey: String? = null): String {
        if (!ensureLoaded()) return ""
        return generateNative(systemPrompt, userPrompt, maxNewTokens, prefixCacheKey ?: "")
    }

    /**
     * 流式生成：MNN 每 decode 片段 flush 一次时回调 [onChunk]，与整段生成共用同一推理路径。
     * 返回值仍为完整文本（与 [generate] 一致），便于校验与落库。
     */
    fun interface StreamChunkListener {
        fun onChunk(text: String)
    }

    fun generateStreaming(
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int = -1,
        prefixCacheKey: String? = null,
        onChunk: (String) -> Unit,
    ): String {
        if (!ensureLoaded()) return ""
        val listener = StreamChunkListener { text -> onChunk(text) }
        return generateStreamingNative(systemPrompt, userPrompt, maxNewTokens, prefixCacheKey ?: "", listener)
    }

    /** 请求取消当前生成（由其他线程调用，下次 generate 循环内会退出）。 */
    fun requestCancelGeneration() {
        if (!ensureLoaded()) return
        requestCancelGenerationNative()
    }

    /**
     * 阻塞等待直到当前 JNI 生成调用完成（g_active_llm 变为 null）。
     * 用于取消/超时后确保旧 JNI 线程退出再启动下一个任务或重新加载模型。
     * @param timeoutMs 最大等待毫秒数，默认 120 秒
     * @return true=已空闲，false=等待超时
     */
    fun waitForGenerationIdle(timeoutMs: Long = 120_000L): Boolean {
        if (!ensureLoaded()) return true
        return waitForGenerationIdleNative(timeoutMs)
    }

    fun resetCancelFlag() {
        if (!ensureLoaded()) return
        resetCancelFlagNative()
    }

    /**
     * 结构化输出（收藏 JSON、主题逐行分类）：为 true 时下一次 [generate] 在主链上临时使用 greedy 采样，
     * 生成结束后恢复 mixed。用于缓解 mixed 采样链对长尾 logits 的放大（多语言乱码）。
     */
    fun setStructuredJsonDecode(enabled: Boolean) {
        if (!ensureLoaded()) return
        setStructuredJsonDecodeNative(enabled)
    }

    /**
     * 端侧翻译：为 true 时下一次 [generate] 在主链上临时使用 greedy 采样（与 [setStructuredJsonDecode] 同机制），
     * 缓解 mixed 采样对长尾 logits 的放大（标题/正文多语言乱码）。
     */
    fun setTranslationGreedyDecode(enabled: Boolean) {
        if (!ensureLoaded()) return
        setTranslationGreedyDecodeNative(enabled)
    }

    /**
     * 端侧自由文本摘要（每日/周报/收藏聚合）：为 true 时下一次 [generate] 在主链上临时使用 greedy 采样，
     * 生成结束后恢复 mixed。用于降低长输出 mixed 采样的多语种乱码概率。
     */
    fun setFreeformSummaryGreedyDecode(enabled: Boolean) {
        if (!ensureLoaded()) return
        setFreeformSummaryGreedyDecodeNative(enabled)
    }

    /**
     * 收件箱端侧分流：>0 时下一次 [generate] 在 MNN [Llm::sample] 内按 JSON 数组语法掩码 logits（长度须为 [count]）。
     * 任务结束须置 0，避免影响其它端侧推理。
     */
    fun setInboxTriageExpectedBuckets(count: Int) {
        if (!ensureLoaded()) return
        setInboxTriageExpectedBucketsNative(count)
    }

    /** 上次 generate 完成后的 LlmContext JSON（prompt_len/gen_seq_len/prefill_us/decode_us/sample_us），供性能记录。 */
    fun getLastContextJson(): String {
        if (!ensureLoaded()) return ""
        return getLastContextJsonNative() ?: ""
    }

    /**
     * 批处理生成：MNN 不支持原生 batch API，返回 null，路由层回退顺序执行。
     * @param pairs (system, user) 对列表
     * @return null（表示不支持 batch，路由层应回退顺序执行）
     */
    fun generateBatch(pairs: List<Pair<String, String>>): List<String>? {
        // MNN 不支持原生 generateBatch API，返回 null
        return null
    }

    /** 上次 generate 是否被垃圾检测中止（连续相同 token ≥16 次），供解析失败后的清 mmap 判定。 */
    fun wasLastGenerationGarbage(): Boolean {
        if (!ensureLoaded()) return false
        return wasLastGenerationGarbageNative()
    }

    /**
     * 本次加载使用的后端（供 debug Toast 展示）。
     * @return "mnn_cpu"（纯 CPU）、"mnn_opencl"（OpenCL GPU）；未加载或 stub 时返回 "cpu"。
     */
    fun getLastLoadBackend(): String {
        if (!ensureLoaded()) return "cpu"
        return getLastLoadBackendNative()
    }

    /** Fix 38 A7: 实际使用的生成策略（draftmodel / lookahead / 空），供 pipeline 上报；未加载时返回空字符串。 */
    fun getActualPipeline(): String {
        if (!ensureLoaded()) return ""
        return getActualPipelineNative()
    }

    /**
     * 检测模型是否支持动态形状（通过读取 .mnn 输入张量维度，存在 -1 即为动态）。
     * @param modelPath 已部署模型路径（目录或 config.json 路径）
     * @return true=支持动态形状，false=静态形状，null=检测失败或未加载库
     */
    fun checkModelDynamicShape(modelPath: String): Boolean? {
        if (!ensureLoaded()) return null
        return when (checkModelDynamicShapeNative(modelPath)) {
            -1 -> null
            0 -> false
            else -> true
        }
    }

    /**
     * 设备级 OpenCL 可用性探测（不加载模型）。
     * @return `ok:…` 表示可用；`unsupported:reason` 表示不可用；native 未加载时返回 `unsupported:native_lib`。
     */
    fun probeOpenClSupport(): String {
        if (!ensureLoaded()) return "unsupported:native_lib"
        return probeOpenClSupportNative()
    }

    fun probeHexagonSupport(nativeLibDir: String): String {
        if (!ensureLoaded()) return "unsupported:native_lib"
        return probeHexagonSupportNative(nativeLibDir)
    }

    fun isOpenClSupportProbeOk(probeResult: String): Boolean =
        probeResult.startsWith("ok")

    private external fun initMnnNative(cacheDir: String)
    private external fun setUseHexagonNative(use: Boolean)
    private external fun setUseOpenClNative(use: Boolean)
    private external fun setLookaheadEnabledNative(use: Boolean)
    private external fun setDraftPredictLengthNative(length: Int)
    private external fun setEnableThinkingNative(enabled: Boolean)
    private external fun setPowerModeNative(mode: String)
    private external fun resetLlmSessionNative()
    private external fun loadModelNative(modelPath: String, draftPath: String?, mmapDir: String?, cachedOpEncoderNumber: Int): Boolean
    private external fun getLastLoadModelErrorCodeNative(): Int
    private external fun unloadModelNative()
    private external fun isLoadedNative(): Boolean
    private external fun getLastLoadBackendNative(): String
    private external fun getActualPipelineNative(): String
    private external fun getLastTuningOpEncoderNumberNative(): Int
    private external fun requestCancelGenerationNative()
    private external fun waitForGenerationIdleNative(timeoutMs: Long): Boolean
    private external fun resetCancelFlagNative()
    private external fun setStructuredJsonDecodeNative(enabled: Boolean)
    private external fun setTranslationGreedyDecodeNative(enabled: Boolean)
    private external fun setFreeformSummaryGreedyDecodeNative(enabled: Boolean)
    private external fun setInboxTriageExpectedBucketsNative(count: Int)
    private external fun wasLastGenerationGarbageNative(): Boolean
    private external fun getLastContextJsonNative(): String?
    private external fun generateNative(systemPrompt: String, userPrompt: String, maxNewTokens: Int, prefixCacheKey: String): String
    private external fun generateStreamingNative(
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int,
        prefixCacheKey: String,
        listener: StreamChunkListener,
    ): String

    private external fun checkModelDynamicShapeNative(modelPath: String): Int
    private external fun debugWarmupChunkSizesNative(sizes: IntArray): String
    private external fun probeOpenClSupportNative(): String
    private external fun probeHexagonSupportNative(nativeLibDir: String): String
}
