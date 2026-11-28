package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.llm.SummaryGuardKind
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
import com.xmankevin.lightspot.util.summary.MultiSummaryFormat

/**
 * 多篇摘要（每日 / 7 天 / 收藏 / 单篇）LLM 输出的质量门：格式归一、空输出、结构化异常、
 * 高熵乱码 / 低中文高拉丁串台、单行长段。不通过即抛 RuntimeException，由调用方走重试链。
 * 不补套话段：缺「总结 / 未来展望」由 SummaryCoordinator 基于实际内容补真内容。
 */

internal fun ensureSummaryClosing(raw: String, @Suppress("UNUSED_PARAMETER") weekly: Boolean): String {
    return MultiSummaryFormat.normalize(raw)
}

internal fun highEntropySummaryReason(raw: String): String? {
    val t = raw.trim()
    if (t.length < 48) return null
    val total = t.length.toDouble()
    var chinese = 0
    var asciiNoise = 0
    var latinLetters = 0
    var latinRuns = 0
    var currentLatinRun = 0
    val noiseSet = setOf('!', '#', '$', '%', '&', '\'', '*', '+', '/', '<', '>', '=', '\\', '|', '@', '^', '~', '`')
    val hist = HashMap<Char, Int>(64)
    for (ch in t) {
        hist.merge(ch, 1) { a, _ -> a + 1 }
        val code = ch.code
        when {
            code in 0x4E00..0x9FFF || code in 0x3000..0x303F || code in 0xFF00..0xFFEF -> chinese++
            ch in noiseSet -> asciiNoise++
        }
        if (ch in 'A'..'Z' || ch in 'a'..'z') {
            latinLetters++
            currentLatinRun++
        } else {
            if (currentLatinRun >= 4) latinRuns++
            currentLatinRun = 0
        }
    }
    if (currentLatinRun >= 4) latinRuns++
    var entropy = 0.0
    for ((_, c) in hist) {
        val p = c / total
        entropy -= p * (kotlin.math.ln(p) / kotlin.math.ln(2.0))
    }
    val chineseRatio = chinese / total
    val noiseRatio = asciiNoise / total
    val latinRatio = latinLetters / total
    if (noiseRatio > 0.14) return "high_ascii_noise(${String.format(java.util.Locale.US, "%.3f", noiseRatio)})"
    if (chineseRatio < 0.10 && latinRatio > 0.45 && latinRuns >= 8) {
        return "low_cjk_high_latin(cjk=${String.format(java.util.Locale.US, "%.3f", chineseRatio)} latin=${String.format(java.util.Locale.US, "%.3f", latinRatio)} runs=$latinRuns)"
    }
    if (entropy > 5.8 && chineseRatio < 0.18 && latinRuns >= 6) {
        return "high_entropy_mixed(${String.format(java.util.Locale.US, "%.3f", entropy)})"
    }
    return null
}

internal fun validateSummaryOutput(raw: String, weekly: Boolean): String {
    val normalized = ensureSummaryClosing(raw, weekly)
    if (normalized.isBlank()) {
        throw RuntimeException("摘要输出为空")
    }
    if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(normalized)) {
        throw RuntimeException("摘要输出异常")
    }
    highEntropySummaryReason(normalized)?.let { reason ->
        throw RuntimeException("摘要输出异常($reason)")
    }
    val lineCount = normalized.lines().count { it.isNotBlank() }
    if (lineCount == 1 && normalized.length >= 120) {
        throw RuntimeException("摘要结构异常")
    }
    // 不再因缺少「总结/未来展望」段抛错触发整次重试：缺失段由 SummaryCoordinator 基于实际内容补一段真内容，
    // 避免之前「塞套话使校验通过、真重生成成为死路」的问题。
    return normalized
}

internal fun validateAiSummaryOutput(raw: String, kind: SummaryGuardKind): String = when (kind) {
    SummaryGuardKind.DAILY -> validateSummaryOutput(raw, weekly = false)
    SummaryGuardKind.WEEKLY -> validateSummaryOutput(raw, weekly = true)
    SummaryGuardKind.FAVORITE -> {
        val normalized = MultiSummaryFormat.normalize(raw)
        if (normalized.isBlank()) throw RuntimeException("摘要输出为空")
        if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(normalized)) throw RuntimeException("摘要输出异常")
        highEntropySummaryReason(normalized)?.let { reason -> throw RuntimeException("摘要输出异常($reason)") }
        normalized
    }
    SummaryGuardKind.ARTICLE -> {
        val normalized = MultiSummaryFormat.normalize(raw)
        if (normalized.isBlank()) throw RuntimeException("摘要输出为空")
        if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(normalized)) throw RuntimeException("摘要输出异常")
        highEntropySummaryReason(normalized)?.let { reason -> throw RuntimeException("摘要输出异常($reason)") }
        val lineCount = normalized.lines().count { it.isNotBlank() }
        if (lineCount <= 1 && normalized.length >= 140) throw RuntimeException("摘要结构异常")
        normalized
    }
}
