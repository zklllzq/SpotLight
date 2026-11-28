package com.xmankevin.lightspot.data.llm.aiprofile

import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull

private const val NI_THEMES_MAX = 10

/** 画像 LLM 原文解析结果：读者总结 + 排斥主题（解析失败时回落到特征侧主题）。 */
internal data class AiProfileLlmOutput(
    val readerSummary: String,
    val notInterestedThemes: List<String>,
)

/** 剥 ```json 围栏 → 解析 readerSummary / notInterestedThemes；非 JSON 时整段原文当总结、主题回落 [fallbackThemes]。 */
internal fun parseAiProfileLlmOutput(raw: String, fallbackThemes: List<String>): AiProfileLlmOutput {
    val trimmed = raw.trim()
    val cleaned = trimmed
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    val parsed = parseJsonObjectOrNull(cleaned)
    if (parsed == null) {
        val fallbackSummary = trimmed.ifBlank { "读者偏好尚不明确，请结合关注与排斥信号继续观察。" }
        return AiProfileLlmOutput(
            readerSummary = fallbackSummary,
            notInterestedThemes = sanitizeAiProfileNotInterestedThemes(fallbackThemes),
        )
    }
    val summary = parsed["readerSummary"]
        .asStringOrNull()
        ?.trim()
        ?.ifBlank { null }
        ?: "读者偏好尚不明确，请结合关注与排斥信号继续观察。"
    val jsonThemes = parsed["notInterestedThemes"]
        .asArrayOrNull()
        ?.mapNotNull { element ->
            element.asStringOrNull()?.trim()?.takeIf { it.isNotBlank() }
        }
        ?: emptyList()
    return AiProfileLlmOutput(
        readerSummary = summary,
        notInterestedThemes = sanitizeAiProfileNotInterestedThemes(if (jsonThemes.isNotEmpty()) jsonThemes else fallbackThemes),
    )
}

internal fun sanitizeAiProfileNotInterestedThemes(themes: List<String>): List<String> =
    themes
        .map { it.replace('\n', ' ').trim().take(24) }
        .filter { it.isNotBlank() }
        .distinct()
        .take(NI_THEMES_MAX)
