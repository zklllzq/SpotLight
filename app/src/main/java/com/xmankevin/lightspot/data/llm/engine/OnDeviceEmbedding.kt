package com.xmankevin.lightspot.data.llm.engine
/**
 * 端侧 Embedding 抽象（对接 MNN-LLM 的 Embedding 模型）。
 * 所有 encode 在后台线程调用；供向量存储与语义搜索使用。
 */
interface OnDeviceEmbedding {

    /** 是否已加载 Embedding 模型 */
    fun isLoaded(): Boolean

    /** 当前已加载 Embedding 的后端标签（如 `mnn_cpu` / `opencl`）；未加载或非 MNN 实现为空串。 */
    fun loadedBackendLabel(): String = ""

    /**
     * 加载 Embedding 模型。
     * @param modelPath 模型文件路径（可与 LLM 同目录不同文件）
     * @return true 表示加载成功
     */
    suspend fun loadModel(modelPath: String): Boolean

    suspend fun unloadModel()

    /**
     * 将文本编码为固定维度向量。
     * @return 向量，失败或未加载时返回 null
     */
    suspend fun encode(text: String): FloatArray?

    /**
     * 批量编码，减少 JNI/跨界调用次数；默认实现为逐条 encode。
     * @return 与 texts 一一对应的向量列表，失败时返回 null
     */
    suspend fun encodeBatch(texts: List<String>): List<FloatArray>?
}
