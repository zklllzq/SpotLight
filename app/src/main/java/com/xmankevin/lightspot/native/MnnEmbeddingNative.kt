package com.xmankevin.lightspot.native

/**
 * JNI 桥接端侧 Embedding（MNN-LLM embedding 或 stub）。
 * 未链接真实实现时 loadModel/isLoaded 恒为 false，encode 返回 null。
 *
 * 使用独立的 model/context（与 LLM 分离），支持 Embedding 与 LLM 推理真正并行。
 * JNI 层通过独立互斥锁保护线程安全。
 */
object MnnEmbeddingNative {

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
                return true
            } catch (_: UnsatisfiedLinkError) {
                loadFailed = true
                return false
            }
        }
    }

    /**
     * 按**显式后端顺序**加载 Embedding（由 EmbeddingBackendPolicy 按用户档位解析）。
     * @param backendOrder native config backend_type 有序列表（"opencl" / "cpu"）。
     */
    fun loadModel(modelPath: String, backendOrder: List<String>): Boolean {
        if (!ensureLoaded() || backendOrder.isEmpty()) return false
        return loadModelEmbeddingNative(modelPath, backendOrder.toTypedArray())
    }

    /**
     * 写入预向量化执行档位（PreVecExecutionProfile）：
     * threadNum/power 为加载期 run-config（下次 loadModel 生效）；nice/affinity 由 encodeBatch 每批入口施加。
     * @param cpuAffinityMask bit i = 允许 cpu i；0 = 不约束。
     */
    fun setEmbeddingComputeProfile(threadNum: Int, power: String, nice: Int, cpuAffinityMask: Long) {
        if (!ensureLoaded()) return
        setEmbeddingComputeProfileNative(threadNum, power, nice, cpuAffinityMask)
    }

    /** 当前 Embedding 加载所用后端（如 mnn_opencl、mnn_cpu），未加载时为空字符串。 */
    fun getEmbeddingBackend(): String {
        if (!ensureLoaded()) return ""
        return getEmbeddingBackendNative() ?: ""
    }

    fun unloadModel() {
        if (loaded) unloadModelEmbeddingNative()
    }

    fun isLoaded(): Boolean {
        if (!ensureLoaded()) return false
        return isLoadedEmbeddingNative()
    }

    /**
     * 非阻塞查询 Embedding 加载状态（避免在 g_emb_mutex 被占用时卡死后台预向量化）。
     * @return [EMBED_STATE_NOT_LOADED] / [EMBED_STATE_LOADED] / [EMBED_STATE_BUSY]
     */
    fun queryEmbeddingState(): Int {
        if (!ensureLoaded()) return EMBED_STATE_NOT_LOADED
        return queryEmbeddingStateNative()
    }

    const val EMBED_STATE_NOT_LOADED = 0
    const val EMBED_STATE_LOADED = 1
    const val EMBED_STATE_BUSY = 3

    fun encode(text: String): FloatArray? {
        if (!ensureLoaded()) return null
        return encodeNative(text)
    }

    /**
     * 批量编码，一次 JNI 调用完成，减少锁获取/释放与跨界开销。
     * @return 与 texts 一一对应的向量列表，失败或未加载时返回 null
     */
    fun encodeBatch(texts: List<String>): List<FloatArray>? {
        if (!ensureLoaded() || texts.isEmpty()) return null
        val arr = encodeBatchNative(texts.toTypedArray()) ?: return null
        return arr.toList()
    }

    private external fun loadModelEmbeddingNative(modelPath: String, backendOrder: Array<String>): Boolean
    private external fun setEmbeddingComputeProfileNative(threadNum: Int, power: String, nice: Int, cpuMask: Long)
    private external fun getEmbeddingBackendNative(): String?
    private external fun unloadModelEmbeddingNative()
    private external fun isLoadedEmbeddingNative(): Boolean
    private external fun queryEmbeddingStateNative(): Int
    private external fun encodeNative(text: String): FloatArray?
    private external fun encodeBatchNative(texts: Array<out String>): Array<FloatArray>?
}
