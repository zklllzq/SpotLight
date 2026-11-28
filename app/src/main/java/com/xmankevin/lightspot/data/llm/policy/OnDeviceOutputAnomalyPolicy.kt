package com.xmankevin.lightspot.data.llm.policy
/**
 * 端侧输出异常分类：把「短输出 / 非 JSON / 缺结构锚点」与「构图损坏级垃圾」解耦。
 *
 * - 解析失败、markdown 围栏、单字截断 → 走同后端重试 / 强制档 reload / CPU 回退，**禁止**因此 wipe mmap。
 * - 单字符刷屏、感叹号/标点异常密集、JNI GarbageGuard 中止 → 才允许 [LlmTaskRouter] 自动清 mmap。
 */
object OnDeviceOutputAnomalyPolicy {

    private val structureMarkers = setOf(
        '{', '}', '[', ']', '"', ':',
        '：', '【', '】', '「', '」', '『', '』',
        '•', '·',
    )

    /** 构图损坏启发式：单字符占比过高或标点刷屏（不含「缺 JSON 结构」）。 */
    fun isGraphCorruptionOutput(raw: String): Boolean {
        if (raw.isBlank()) return false
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        // 短输出（fence、单字截断）同字符占比也会 ≥90%，不得当成构图损坏。
        if (trimmed.length >= 8) {
            val mostFrequentChar = trimmed.groupBy { it }.maxByOrNull { it.value.size }
            if (mostFrequentChar != null && mostFrequentChar.value.size >= trimmed.length * 0.9) return true
            val bang = trimmed.count { it == '!' }
            if (bang >= trimmed.length * 0.22) return true
            val punct = trimmed.count { it in "!?.。…" }
            if (punct >= trimmed.length * 0.45) return true
        }
        return false
    }

    /** 看不出 JSON/清单常见结构锚点（短 fence、截断单字等会命中；不代表构图损坏）。 */
    fun lacksStructureMarkers(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.none { it in structureMarkers }
    }

    /**
     * 结构化任务输出不可用（拒收 / 记解析失败）：构图损坏 **或** 缺结构锚点。
     * 与历史 [LlmTaskRouter] `isGarbageOutput` 语义对齐。
     */
    fun isUnusableStructuredOutput(raw: String): Boolean {
        if (raw.isBlank()) return false
        if (isGraphCorruptionOutput(raw)) return true
        return lacksStructureMarkers(raw)
    }

    /**
     * 是否允许因本次异常自动清 mmap。
     * 仅 JNI 垃圾中止或构图损坏启发式；短输出/非 JSON 一律 false。
     */
    fun shouldAutoClearMmap(raw: String, jniGarbageAborted: Boolean): Boolean {
        if (jniGarbageAborted) return true
        return isGraphCorruptionOutput(raw)
    }

    /**
     * 单字符刷屏（≥72% 同一字符，长度 ≥12）：主题分类等短结构输出的典型乱码形态，
     * 比 [isGraphCorruptionOutput] 的 90% 阈值更敏感，仅用于「换后端再试一次」而不触发清 mmap。
     */
    fun isCharRepeatOutput(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 12) return false
        val g = t.groupBy { it }.maxByOrNull { it.value.size } ?: return false
        return g.value.size >= t.length * 0.72
    }

    /** 逐行清单输出中的单行垃圾：空行、极低字符多样性、感叹/问号刷屏、无任何字母数字的长行。 */
    fun looksLikeGarbageLine(line: String): Boolean {
        val t = line.trim()
        if (t.isBlank()) return true
        if (t.length >= 16 && t.toSet().size <= 3) return true
        if (t.contains(Regex("[！!？?]{3,}"))) return true
        if (t.count { it.isLetterOrDigit() } == 0 && t.length >= 12) return true
        return false
    }
}
