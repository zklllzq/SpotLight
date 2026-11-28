package com.xmankevin.lightspot.data.llm.inference
object TtsSupertonicLayoutValidator {
    private const val CONFIG = "config.json"
    private const val TTS_JSON = "mnn_models/tts.json"
    private const val UNICODE_INDEXER = "mnn_models/unicode_indexer.json"
    private val PRECISIONS = listOf("fp16", "fp32")
    private val REQUIRED_MODEL_BASENAMES = listOf(
        setOf("duration_predictor.mnn", "dp.mnn"),
        setOf("text_encoder.mnn", "te.mnn"),
        setOf("vector_estimator.mnn", "ve.mnn"),
        setOf("vocoder.mnn", "vc.mnn")
    )

    fun isValid(relativePaths: Set<String>): Boolean {
        val normalized = relativePaths.map(::normalize).toSet()
        if (!normalized.contains(CONFIG)) return false
        if (!normalized.contains(TTS_JSON)) return false
        if (!normalized.contains(UNICODE_INDEXER)) return false
        if (!hasAllCoreModels(normalized)) return false
        if (!hasVoiceStyle(normalized)) return false
        return true
    }

    fun missingItems(relativePaths: Set<String>): List<String> {
        val normalized = relativePaths.map(::normalize).toSet()
        val missing = mutableListOf<String>()
        if (!normalized.contains(CONFIG)) missing += CONFIG
        if (!normalized.contains(TTS_JSON)) missing += TTS_JSON
        if (!normalized.contains(UNICODE_INDEXER)) missing += UNICODE_INDEXER
        if (!hasAllCoreModels(normalized)) {
            missing += "mnn_models/<fp16|fp32>/{duration_predictor,text_encoder,vector_estimator,vocoder}.mnn"
        }
        if (!hasVoiceStyle(normalized)) {
            missing += "voice_styles/{M1|M2|F1|F2}.json"
        }
        return missing
    }

    private fun hasAllCoreModels(normalized: Set<String>): Boolean {
        return PRECISIONS.any { precision ->
            REQUIRED_MODEL_BASENAMES.all { candidates ->
                candidates.any { basename ->
                    normalized.contains("mnn_models/$precision/$basename")
                }
            }
        }
    }

    private fun hasVoiceStyle(normalized: Set<String>): Boolean {
        return normalized.any {
            (it.startsWith("mnn_models/voice_styles/") || it.startsWith("voice_styles/")) && it.endsWith(".json")
        }
    }

    private fun normalize(path: String): String {
        return path.replace('\\', '/').trim().trim('/')
    }
}
