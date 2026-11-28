package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.favoritesummary.extractTopLevelJsonObjects
/** 多 chunk 路径 prefix cache 键：摘要槽位。 */
internal const val PREFIX_CACHE_KEY_SUMMARY = "summary"

/** 多 chunk 路径 prefix cache 键：翻译 / 文章槽位。 */
internal const val PREFIX_CACHE_KEY_ARTICLE = "article"

/** Map 阶段动态预算兜底（仅在未命中摘要策略时使用）。 */
internal const val MAP_CHUNK_MAX_NEW_TOKENS_FALLBACK = 128

/** 端侧收藏 summary+tags JSON；与 [FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS] 对齐。 */
internal val FAVORITE_ONE_LINE_MAX_NEW_TOKENS = FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS

/** 翻译标题单次硬上限。 */
internal const val TRANSLATE_TITLE_MAX_NEW_TOKENS = 96

/** 译文相对原文估算 token 的倍率，再经 [TranslationRunner.maxNewTokensForTranslationPiece] 夹紧。 */
internal const val TRANSLATE_OUTPUT_TOKEN_NUMERATOR = 3
internal const val TRANSLATE_OUTPUT_TOKEN_DENOMINATOR = 1
internal const val TRANSLATE_OUTPUT_MIN_NEW_TOKENS = 24
internal const val TRANSLATE_OUTPUT_MAX_NEW_TOKENS = 1536

internal const val REDUCE_MAX_NEW_TOKENS_DAILY = 1280
internal const val REDUCE_MAX_NEW_TOKENS_WEEKLY = 1536
internal const val REDUCE_MAX_NEW_TOKENS_FAVORITE = 1024
internal const val REDUCE_MAX_NEW_TOKENS_ARTICLE = 420

internal enum class SummaryGuardKind { DAILY, WEEKLY, FAVORITE, ARTICLE }

/** 粗估中英混合文本 token（1 CJK ≈ 0.67 token，1 英文字符 ≈ 0.25 token）。 */
internal fun estimateLlmTokenCount(text: String): Int {
    val cjk = text.count { it.code in 0x4E00..0x9FFF || it.code in 0x3000..0x303F }
    val other = text.length - cjk
    return ((cjk / 1.5) + (other / 4.0)).toInt().coerceAtLeast(1)
}

/**
 * 逐行清单输出归一：去首尾空白、去 `-` / `•` / `1.` / `2.` 前缀、丢空行，最多取 [max] 行。
 * 主题时间线 / 关注分析 / 速览回退等能力共用。
 */
internal fun normalizeLines(text: String, max: Int = 6): List<String> =
    text.lines()
        .map { it.trim() }
        .map { it.removePrefix("-").removePrefix("•").removePrefix("1.").removePrefix("2.").trim() }
        .filter { it.isNotBlank() }
        .take(max)

/** 从原始输出里取第一个顶层 JSON 对象文本；无则 null。收藏 / 速览解析共用。 */
internal fun extractJsonObjectFromRaw(raw: String): String? =
    extractTopLevelJsonObjects(raw).firstOrNull()

/**
 * 将文本按段落优先、字数兜底拆分为多个 chunk，每个 chunk 估算不超过 [maxTokens] tokens。
 * 摘要 Map-Reduce 与翻译 oversized 共用，禁止再按能力复制一份。
 */
internal fun splitPromptTextIntoChunks(
    text: String,
    maxTokens: Int = LlmTaskRouter.MAX_PROMPT_TOKENS,
): List<String> {
    if (text.isBlank()) return listOf(text)
    if (estimateLlmTokenCount(text) <= maxTokens) return listOf(text)
    val paragraphs = text.split(Regex("""\n\n|</p>\s*|<br\s*/?>\s*"""))
        .filter { it.isNotBlank() }
    val chunks = mutableListOf<String>()
    val current = StringBuilder()
    var currentTokens = 0
    for (para in paragraphs) {
        val paraTokens = estimateLlmTokenCount(para)
        if (currentTokens + paraTokens > maxTokens && current.isNotEmpty()) {
            chunks.add(current.toString().trim())
            current.clear()
            currentTokens = 0
        }
        if (paraTokens > maxTokens) {
            if (current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
                currentTokens = 0
            }
            val maxChars = (maxTokens * 1.5).toInt()
            var i = 0
            while (i < para.length) {
                var end = (i + maxChars).coerceAtMost(para.length)
                if (end < para.length) {
                    val slice = para.substring(i, end)
                    val lastGt = slice.lastIndexOf('>')
                    if (lastGt >= 0 && lastGt > slice.length / 3) {
                        end = i + lastGt + 1
                    }
                }
                chunks.add(para.substring(i, end).trim())
                i = end
            }
        } else {
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(para)
            currentTokens += paraTokens
        }
    }
    if (current.isNotEmpty()) chunks.add(current.toString().trim())
    return chunks.ifEmpty { listOf(text) }
}

/**
 * 译文截断判定：输出 token 相对输入过短时视为早停，走 cap 翻倍或 reload。
 * 不把内容质量门算进截断。
 */
internal fun isPromptSuspectTruncation(
    inputText: String,
    outputText: String,
    isHtmlChunk: Boolean,
): Boolean {
    val inTok = estimateLlmTokenCount(inputText).coerceAtLeast(1)
    val outTok = estimateLlmTokenCount(outputText)
    if (inTok < 40) return false
    val ratio = outTok.toDouble() / inTok.toDouble()
    val threshold = if (isHtmlChunk) 0.60 else 0.35
    return ratio < threshold
}
