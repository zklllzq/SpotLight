package com.xmankevin.lightspot.data.llm.podcast
import com.xmankevin.lightspot.data.podcast.PodcastScriptCompletenessGuard
import com.xmankevin.lightspot.data.podcast.PodcastScriptSanitizer

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
internal fun buildPodcastRewriteSourceFallback(content: String, maxChars: Int): String? {
    val collapsed = content.trim().replace(Regex("\\s+"), " ")
    if (collapsed.isEmpty()) return null
    val prefix = "端侧改写未成功，以下为原文节选。"
    if (maxChars <= prefix.length) return collapsed.take(maxChars)
    val bodyBudget = (maxChars - prefix.length).coerceAtLeast(32)
    val excerpt = PodcastScriptCompletenessGuard.softTrimToMaxChars(collapsed, bodyBudget)
    val needsClosing = !PodcastScriptCompletenessGuard.hasProbableNaturalEnding(excerpt)
    val closing = if (needsClosing) "（以上为原文节选，你可稍后重试生成完整播客稿。）" else ""
    val merged = prefix + excerpt + closing
    return PodcastScriptCompletenessGuard.softTrimToMaxChars(merged, maxChars).trim().takeIf { it.isNotBlank() }
}

/**
 * 端侧单人播客收尾补全（可注入 [generateRepair] 供单测 mock）。
 * 已有自然收尾则原样返回；否则尝试一次补全改写；仍不完整则追加固定告别句。
 */
internal suspend fun repairOnDevicePodcastScriptIfNeededImpl(
    script: String,
    maxChars: Int,
    rewritePrompt: String,
    generateRepair: suspend (systemPrompt: String, userPrompt: String) -> String?,
): String {
    if (PodcastScriptCompletenessGuard.hasProbableNaturalEnding(script)) return script
    val repairSystem = rewritePrompt +
        "\n\n（补全任务：以下草稿可能缺少完整收尾。请输出完整口播稿，保留核心内容，最后一句必须自然收束并以。！？或…结尾。）"
    val repairUser = """以下播客草稿可能结尾不完整，请补全为完整口播稿（约 $maxChars 字以内）：
要求：不要添加任何说话人前缀（如男：/女：/主持人：/嘉宾：）；不要在逗号处换行（禁止“，\n”或“,\n”）。
${PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(script).trim()}"""
    val repairedRaw = generateRepair(repairSystem, repairUser)
    if (repairedRaw != null) {
        val repaired = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(repairedRaw).trim()
        if (repaired.length >= script.length * 0.85 &&
            podcastScriptUnhealthyReasonImpl(repaired, requireJson = false, minEffectiveLen = 40) == null &&
            PodcastScriptCompletenessGuard.hasProbableNaturalEnding(repaired)
        ) {
            return repaired
        }
    }
    val trimmed = script.trimEnd()
    if (PodcastScriptCompletenessGuard.hasProbableNaturalEnding(trimmed)) return trimmed
    return trimmed + "感谢收听，我们下期再见。"
}

internal fun podcastScriptUnhealthyReasonImpl(
    raw: String,
    requireJson: Boolean,
    minEffectiveLen: Int = 40,
    minChineseRatio: Double = 0.30,
    maxAsciiNoiseRatio: Double = 0.35,
    maxEntropy: Double = 11.0
): String? {
    val t = raw.trim()
    if (t.length < minEffectiveLen) return "too_short(len=${t.length})"
    val total = t.length.toDouble()
    var chinese = 0
    var asciiNoise = 0
    val asciiNoiseSet = setOf(
        '!', '#', '$', '%', '&', '\'', '*', '+', '/', '<', '>', '=', '\\', '|', '@', '^', '~', '`'
    )
    val histogram = HashMap<Char, Int>(64)
    for (ch in t) {
        histogram.merge(ch, 1) { a, _ -> a + 1 }
        val code = ch.code
        when {
            code in 0x4E00..0x9FFF -> chinese++
            code in 0x3000..0x303F -> chinese++
            code in 0xFF00..0xFFEF -> chinese++
            ch in asciiNoiseSet -> asciiNoise++
        }
    }
    val chineseRatio = chinese / total
    val noiseRatio = asciiNoise / total
    var entropy = 0.0
    for ((_, c) in histogram) {
        val p = c / total
        entropy -= p * (kotlin.math.ln(p) / kotlin.math.ln(2.0))
    }
    if (chineseRatio < minChineseRatio) return "low_chinese_ratio(${"%.3f".format(chineseRatio)})"
    if (noiseRatio > maxAsciiNoiseRatio) return "high_ascii_noise(${"%.3f".format(noiseRatio)})"
    if (entropy > maxEntropy) return "high_entropy(${"%.3f".format(entropy)})"
    if (requireJson) {
        val hasStruct = t.contains('{') || t.contains('[')
        val hasSpeakerKey = t.contains("\"speaker\"") || (t.contains("speaker") && t.contains("text"))
        if (!hasStruct && !hasSpeakerKey) return "missing_json_structure"
    }
    return null
}

/**
 * 1.4.3.05 起 Lookahead 已移除；恒为 false，保留方法供旧测试/代码引用不崩。
 */
internal fun lookaheadEligibleForTask(@Suppress("UNUSED_PARAMETER") taskType: LlmTaskRouter.TaskType?): Boolean = false
