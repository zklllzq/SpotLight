package com.xmankevin.lightspot.data.llm.translate

import kotlin.math.max

/**
 * 翻译正文在 [TranslationPostProcessor.sanitizePlain] 之后、写入缓存前的「健康度」规则。
 * 与 [com.xmankevin.lightspot.data.llm.translate.TranslationCoordinator] 落库前校验保持一致，
 * 并在 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 成功路径上提前拒绝，减少无效 success。
 */
internal object TranslationBodyHealth {
    const val MIN_EFFECTIVE_CHARS: Int = 60
    private const val MAX_SYMBOL_DENSITY: Float = 0.35f
    private const val MAX_REPEAT_RATIO: Float = 0.55f

    /** 与 HtmlLinkParser 占位符、分段占位一致；此类正文易出现「结构相似行」，行重复率易虚高。 */
    private val ZWSP_LINK_PLACEHOLDER = Regex("""\u200B\s*\[LINK:\d+\]\s*\u200B""")
    /** 模型常去掉 ZWSP，仅保留 [LINK:i]；与 [HtmlLinkParser.replacePlaceholdersWithLinks] 一致。 */
    private val BARE_LINK_PLACEHOLDER = Regex("""(?i)\[LINK:\d+\]""")
    private val PH_TOKEN = Regex("""__PH_\d+__|\{\{PH_\d+\}\}""")

    fun containsStructuredTranslationPlaceholders(sanitizedPlainBody: String): Boolean {
        val s = sanitizedPlainBody
        return ZWSP_LINK_PLACEHOLDER.containsMatchIn(s) ||
            BARE_LINK_PLACEHOLDER.containsMatchIn(s) ||
            PH_TOKEN.containsMatchIn(s) ||
            s.contains("\u200B[LINK:")
    }

    enum class UnhealthyMetric {
        TOO_SHORT,
        SYMBOL_DENSITY,
        LINE_REPEAT,
        CHAR_REPEAT,
        PROMPT_LEAK,
    }

    /**
     * 若不满足健康度，返回首个命中的指标；否则返回 null。
     * 含链接/ZWSP/PH 占位符时跳过 [UnhealthyMetric.LINE_REPEAT]，避免合法占位译文被误判。
     *
     * @param relaxLineRepeatForLinkPlaceholderArticle 为 true 时表示原文走「HTML 链接触发的占位符翻译」管道：
     * 即使模型未在译文中保留 [LINK:]，多段结构相似也常见，不再用行重复率拦截（仍保留最短长度与符号密度）。
     */
    fun evaluateUnhealthyMetric(
        sanitizedPlainBody: String,
        relaxLineRepeatForLinkPlaceholderArticle: Boolean = false,
    ): UnhealthyMetric? {
        val normalized = sanitizedPlainBody.trim()
        if (normalized.length < MIN_EFFECTIVE_CHARS) return UnhealthyMetric.TOO_SHORT
        if (TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(normalized)) {
            return UnhealthyMetric.PROMPT_LEAK
        }
        if (TranslationChunkQuality.bodyContainsUnusableParagraph(normalized)) {
            return UnhealthyMetric.CHAR_REPEAT
        }
        val symbolCount = normalized.count { !it.isLetterOrDigit() && !it.isWhitespace() }
        val symbolDensity = symbolCount.toFloat() / max(1, normalized.length)
        if (symbolDensity > MAX_SYMBOL_DENSITY) return UnhealthyMetric.SYMBOL_DENSITY
        val lines = normalized.lines().map { it.trim() }.filter { it.isNotBlank() }
        // 仅 1 行时 repeatRatio 恒为 1.0（与内容质量无关）；云端翻译 HTML 常整段一行，误判为 LINE_REPEAT 会导致反复重试与任务失败。
        if (lines.size >= 2) {
            val topLineCount = lines.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
            val repeatRatio = topLineCount.toFloat() / lines.size.toFloat()
            val skipLineRepeat = containsStructuredTranslationPlaceholders(normalized) ||
                relaxLineRepeatForLinkPlaceholderArticle
            if (repeatRatio > MAX_REPEAT_RATIO && !skipLineRepeat) {
                return UnhealthyMetric.LINE_REPEAT
            }
        }
        return null
    }

    fun isHealthySanitizedPlainBody(sanitizedPlainBody: String): Boolean =
        evaluateUnhealthyMetric(sanitizedPlainBody) == null

    /**
     * 缓存译文相对原文过短（常见于端侧 maxNew 顶满早停）。英→中完整译文大约是原文 0.45–0.7 字长。
     */
    fun looksTruncatedAgainstSource(translatedBody: String, sourcePlain: String): Boolean {
        val sourceLen = sourcePlain.trim().length
        if (sourceLen < 120) return false
        val visible = translatedBody
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .length
        return visible < (sourceLen * 0.36).toInt()
    }
}
