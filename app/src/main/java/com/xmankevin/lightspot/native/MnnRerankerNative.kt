package com.xmankevin.lightspot.native

/**
 * JNI 桥接端侧 Reranker（MNN-LLM Qwen3Reranker）。
 * 未链接真实实现时 loadModel/isLoaded 恒为 false，rerank 返回 null。
 *
 * 与 LLM、Embedding 分离，独立加载/卸载；用于语义搜索精排（Embedding 初筛 + Reranker 精排）。
 */
object MnnRerankerNative {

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

    fun loadModel(modelPath: String): Boolean {
        if (!ensureLoaded()) return false
        return loadModelRerankerNative(modelPath)
    }

    fun unloadModel() {
        if (loaded) unloadModelRerankerNative()
    }

    fun isLoaded(): Boolean {
        if (!ensureLoaded()) return false
        return isLoadedRerankerNative()
    }

    /**
     * 对 query 与 documents 计算相关性分数，与 documents 一一对应。
     * @return 每个 document 的分数，未加载或异常时返回 null
     */
    fun rerank(query: String, documents: List<String>): FloatArray? {
        if (!ensureLoaded() || documents.isEmpty()) return null
        return rerankNative(query, documents.toTypedArray())
    }

    private external fun loadModelRerankerNative(modelPath: String): Boolean
    private external fun unloadModelRerankerNative()
    private external fun isLoadedRerankerNative(): Boolean
    private external fun rerankNative(query: String, documents: Array<out String>): FloatArray?
}
