package com.xmankevin.lightspot.data.llm.policy
/** 端侧推理失败文案（全能力统一，禁止空输出一律「请检查模型部署」）。 */
object OnDeviceFailureMessages {
    const val EMPTY_OUTPUT = "端侧生成无内容，将重试"
    const val TIMEOUT = "端侧推理超时，请重试"
    const val GENERATION_BUSY = "上一任务仍在运行，请稍后重试"
    const val LOAD_FAILED = "端侧模型加载失败，请确认已部署或切换运行档位"
    const val EMBED_ENCODE_FAILED = "Embedding 编码失败，请重试或检查端侧 Embedding 档位"
    const val LEGACY_EMPTY = "端侧生成失败，请重试或检查模型是否已正确部署"

    fun forEmptyOutput(): String = EMPTY_OUTPUT

    fun forTimeout(): String = TIMEOUT

    fun forGenerationBusy(): String = GENERATION_BUSY

    fun forLoadFailed(): String = LOAD_FAILED

    fun forEmbedEncodeFailed(): String = EMBED_ENCODE_FAILED
}
