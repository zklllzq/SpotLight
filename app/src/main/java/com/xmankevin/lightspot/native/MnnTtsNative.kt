package com.xmankevin.lightspot.native

/**
 * JNI 桥接端侧 TTS（Supertonic-MNN）。
 * 未链接真实实现时 loadModel/isLoaded 恒为 false，synthesize 返回 null。
 *
 * 与 LLM、Embedding、Reranker 分离，独立加载/卸载；模型目录需含 config.json 与 mnn_models 结构。
 */
object MnnTtsNative {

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
     * 从部署目录加载 Supertonic TTS。
     * @param modelDir 模型根目录绝对路径（TTS 槽位已废弃；预留 JNI 与后续 MNN-TTS 实验）
     * @param backendType 后端类型（"cpu"/"opencl"），空串或 null 走自动选择
     */
    fun loadModel(modelDir: String, backendType: String? = null): Boolean {
        if (!ensureLoaded()) return false
        return loadModelTtsNative(modelDir, backendType ?: "")
    }

    fun unloadModel() {
        if (loaded) unloadModelTtsNative()
    }

    fun isLoaded(): Boolean {
        if (!ensureLoaded()) return false
        return isLoadedTtsNative()
    }

    /**
     * 文本 + 说话人 → 合成 24kHz 单声道 PCM（int16，小端）。
     * 需先 loadModel(modelDir)；未加载或 pipeline 任一步失败时返回 null。
     * 应在 IO 或后台线程调用。
     */
    fun synthesizeToPcm(text: String, speakerId: String): ByteArray? {
        if (!ensureLoaded() || !isLoaded()) return null
        return synthesizeToPcmNative(text, speakerId)
    }

    fun getLastError(): String? {
        if (!ensureLoaded()) return null
        return getLastErrorTtsNative()
    }

    private external fun loadModelTtsNative(modelDir: String, backendType: String): Boolean
    private external fun unloadModelTtsNative()
    private external fun isLoadedTtsNative(): Boolean
    private external fun synthesizeToPcmNative(text: String, speakerId: String): ByteArray?
    private external fun getLastErrorTtsNative(): String?
}
