package com.xmankevin.lightspot.data.llm.translate

import android.util.Log

/**
 * 文章翻译 [finalizeTranslation] 拒绝写入时的 logcat 归因（固定 tag，便于过滤）。
 */
internal enum class TranslationFinalizeRejectReason {
    BOTH_TITLE_AND_BODY_BLANK,
    BODY_BLANK,
    BODY_TOO_SHORT,
    BODY_SYMBOL_DENSITY,
    BODY_LINE_REPEAT,
    BODY_SINGLE_CHAR,
    BODY_CHAR_REPEAT,
    BODY_ENGLISH_CONTINUATION,
    BODY_PROMPT_LEAK,
    FINAL_HTML_BODY_BLANK,
    LLM_CHAIN_FAILURE,
}

/** 整篇健康度不达标 → finalize 拒绝原因（一一对应，禁止合并成泛化原因）。 */
internal fun TranslationBodyHealth.UnhealthyMetric.toFinalizeRejectReason(): TranslationFinalizeRejectReason = when (this) {
    TranslationBodyHealth.UnhealthyMetric.TOO_SHORT -> TranslationFinalizeRejectReason.BODY_TOO_SHORT
    TranslationBodyHealth.UnhealthyMetric.SYMBOL_DENSITY -> TranslationFinalizeRejectReason.BODY_SYMBOL_DENSITY
    TranslationBodyHealth.UnhealthyMetric.LINE_REPEAT -> TranslationFinalizeRejectReason.BODY_LINE_REPEAT
    TranslationBodyHealth.UnhealthyMetric.SINGLE_CHAR -> TranslationFinalizeRejectReason.BODY_SINGLE_CHAR
    TranslationBodyHealth.UnhealthyMetric.CHAR_REPEAT -> TranslationFinalizeRejectReason.BODY_CHAR_REPEAT
    TranslationBodyHealth.UnhealthyMetric.ENGLISH_CONTINUATION -> TranslationFinalizeRejectReason.BODY_ENGLISH_CONTINUATION
    TranslationBodyHealth.UnhealthyMetric.PROMPT_LEAK -> TranslationFinalizeRejectReason.BODY_PROMPT_LEAK
}

internal object TranslationFinalizeDiagnostics {
    private const val TAG = "LightSpot/Translation"

    fun logRejected(link: String, reason: TranslationFinalizeRejectReason, detail: String? = null) {
        val d = detail?.let { " detail=${it.take(300)}" } ?: ""
        Log.w(TAG, "finalizeTranslation_rejected link=$link reason=$reason$d")
    }

    fun logCloudRejection(rejection: CloudTranslationRejection) {
        Log.w(TAG, "cloud_translation_rejected $rejection")
    }
}
