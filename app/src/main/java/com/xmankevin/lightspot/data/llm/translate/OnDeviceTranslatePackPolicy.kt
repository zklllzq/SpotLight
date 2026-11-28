package com.xmankevin.lightspot.data.llm.translate

/**
 * 翻译生成单元：原文一块一段，禁止把相邻短段收成大包。
 * 仅当**单段**超过上限时才再切。
 */
object OnDeviceTranslatePackPolicy {
    fun generateUnits(
        body: String,
        treatAsHtml: Boolean,
        splitOversized: (String, Int) -> List<String>,
    ): List<String> {
        val cap = if (treatAsHtml) {
            TranslationChunkSplitter.HTML_PACK_MAX_TOKENS
        } else {
            TranslationChunkSplitter.PLAIN_PACK_MAX_TOKENS
        }
        return TranslationChunkSplitter.units(body).flatMap { unit ->
            if (TranslationChunkSplitter.estimateTokenCount(unit) <= cap) {
                listOf(unit)
            } else {
                splitOversized(unit, cap).ifEmpty { listOf(unit) }
            }
        }
    }
}
