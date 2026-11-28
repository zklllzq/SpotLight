package com.xmankevin.lightspot.data.llm

/**
 * Supertonic 端侧 TTS 包内关键路径校验（供单元测试使用）。
 */
object TtsSupertonicLayoutValidator {

    private val required = setOf(
        "config.json",
        "mnn_models/tts.json",
        "mnn_models/unicode_indexer.json",
        "mnn_models/fp16/dp.mnn",
        "mnn_models/fp16/te.mnn",
        "mnn_models/fp16/ve.mnn",
        "mnn_models/fp16/vc.mnn",
        "mnn_models/voice_styles/M1.json"
    )

    fun isValid(names: Set<String>): Boolean = required.all { it in names }
}
