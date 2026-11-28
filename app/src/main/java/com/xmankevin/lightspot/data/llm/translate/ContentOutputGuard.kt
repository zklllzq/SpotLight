package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.json.asStringOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
import com.xmankevin.lightspot.data.podcast.PodcastScriptSanitizer

/**
 * 业务拒收（结果期权威）：整段 / 逐行 / 收藏 JSON / 播客脚本的可用性校验。
 * 与 C++ `GarbageGuardStreambuf`（`app/src/main/cpp/mnn_jni.cpp`，生成期流式中止权威）互指：
 * C++ 只负责在 token 流里及早掐断刷屏；这里对**已返回**的结果做业务层判定，
 * 构图损坏级判定与清 mmap 授权见 [OnDeviceOutputAnomalyPolicy]。
 */
object ContentOutputGuard {
    private val WHITESPACE = Regex("""\s+""")
    private val REPETITIVE_PUNCT = Regex("""([。！？!?；;：:\-—,_，、·…])\1{5,}""")
    private val REPETITIVE_SYMBOLS = Regex("""([^\p{L}\p{N}\s])\1{9,}""")

    fun normalizeText(raw: String): String =
        raw.replace(WHITESPACE, " ").trim()

    fun looksLikeGarbageText(text: String): Boolean {
        val s = normalizeText(text)
        if (s.isBlank()) return true
        if (s.contains('\uFFFD') || s.contains('�')) return true
        if (REPETITIVE_PUNCT.containsMatchIn(s)) return true
        if (REPETITIVE_SYMBOLS.containsMatchIn(s)) return true
        if (s.length >= 24 && s.toSet().size <= 3) return true
        return false
    }

    fun acceptLinewiseOutput(raw: String, minLines: Int, maxLines: Int): List<String>? {
        if (looksLikeGarbageText(raw)) return null
        val lines = raw
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(maxLines)
        if (lines.size < minLines) return null
        if (lines.any { looksLikeGarbageLine(it) }) return null
        return lines
    }

    fun validateFavoriteSummaryResult(
        summary: String,
        tags: List<String>,
        title: String,
    ): Result<Pair<String, List<String>>> {
        val cleanedSummary = normalizeText(summary)
        // 云端模型常吐出 "Android XR" 等空格/标点标签；先按字符集清洗再校验，
        // 避免 HTTP 200 后因单标签含空格整单 taskFailed（与入库 sanitizeStoredTags 对齐）。
        val cleanedTags = FavoriteTagCharset.sanitizeStoredTags(tags).take(10)
        if (cleanedSummary.isBlank() || looksLikeGarbageText(cleanedSummary)) {
            return Result.failure(RuntimeException("生成内容异常"))
        }
        if (isLikelyDuplicateTitle(cleanedSummary, title)) {
            return Result.failure(RuntimeException("summary 仅复述标题"))
        }
        if (cleanedTags.isEmpty()) {
            return Result.failure(RuntimeException("Empty tags"))
        }
        if (cleanedTags.any { !isValidFavoriteTag(it) }) {
            return Result.failure(RuntimeException("标签异常"))
        }
        return Result.success(cleanedSummary to cleanedTags)
    }

    /**
     * 「速览结论已固定、仅云端抽标签」路径：只校验标签，不复检固定 summary（避免与标题近似等误判）。
     */
    fun validateFavoriteTagsOnly(tags: List<String>): Result<List<String>> {
        val cleanedTags = FavoriteTagCharset.sanitizeStoredTags(tags).take(10)
        if (cleanedTags.isEmpty()) {
            return Result.failure(RuntimeException("Empty tags"))
        }
        if (cleanedTags.any { !isValidFavoriteTag(it) }) {
            return Result.failure(RuntimeException("标签异常"))
        }
        return Result.success(cleanedTags)
    }

    fun validatePodcastSingleScript(script: String, maxChars: Int): Result<String> {
        val cleaned = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(script).trim()
        if (cleaned.isBlank()) return Result.failure(RuntimeException("播客文案为空"))
        if (looksLikeGarbageText(cleaned)) return Result.failure(RuntimeException("播客文案异常"))
        // 字数上限仅作为脚本生成时对生成引擎的要求（见 prompt）；生成后不再因超长而硬失败/截断，按已生成脚本合成。
        if (cleaned.length < maxChars.coerceAtLeast(120) / 8) return Result.failure(RuntimeException("播客文案过短"))
        return Result.success(cleaned)
    }

    fun validatePodcastDualDialogueScript(cleaned: String, @Suppress("UNUSED_PARAMETER") maxChars: Int): Result<String> {
        val parsed = runCatching { LightSpotJsonEngine.lenient.parseToJsonElement(cleaned) }.getOrElse {
            return Result.failure(RuntimeException("双人脚本格式无效，请重试"))
        }
        val arr = parsed as? JsonArray ?: return Result.failure(RuntimeException("双人脚本格式无效，请重试"))
        if (arr.size < 4) return Result.failure(RuntimeException("双人脚本轮次过少，请重试"))
        var textChars = 0
        arr.forEach { el ->
            val obj = el as? JsonObject
                ?: return Result.failure(RuntimeException("双人脚本格式无效，请重试"))
            val speaker = obj["speaker"].asStringOrNull()?.trim().orEmpty()
            val text = obj["text"].asStringOrNull()?.trim().orEmpty()
            if (speaker !in setOf("主持人", "嘉宾")) {
                return Result.failure(RuntimeException("双人脚本 speaker 异常，请重试"))
            }
            if (text.isBlank() || looksLikeGarbageText(text)) {
                return Result.failure(RuntimeException("双人脚本文案异常，请重试"))
            }
            textChars += text.length
        }
        if (textChars <= 0) return Result.failure(RuntimeException("双人脚本为空"))
        // 字数上限仅作为脚本生成时对生成引擎的要求（见 prompt）；生成后不再因超长而硬失败/截断，按已生成脚本合成。
        return Result.success(cleaned)
    }

    private fun isLikelyDuplicateTitle(summary: String, title: String): Boolean {
        val left = normalizeText(summary)
        val right = normalizeText(title)
        if (left.isBlank() || right.isBlank()) return false
        if (left == right) return true
        if (right.length >= 8 && left.length <= right.length + 4 && left.contains(right.take(12))) return true
        return false
    }

    /**
     * 收藏标签：原为 2–8 汉字，模型常会输出简短英文专有名词或多词短语，硬性 8 字上限导致整条任务被拒绝。
     * 放行 2–24 字符；仍拒垃圾与过长词。
     */
    private fun isValidFavoriteTag(tag: String): Boolean {
        val t = tag.trim()
        if (t.length !in 2..24) return false
        if (looksLikeGarbageText(t)) return false
        if (com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset.containsIllegal(t)) return false
        return true
    }

    private fun looksLikeGarbageLine(line: String): Boolean =
        OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine(line)
}
