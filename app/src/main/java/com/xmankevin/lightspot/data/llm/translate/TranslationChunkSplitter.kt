package com.xmankevin.lightspot.data.llm.translate

/**
 * 端侧翻译输入切分：有段界时 **一段一次生成**，避免整篇共用一个 maxNew 把文末截掉，
 * 也避免事后按句号比例切段把一段拆成多段。
 */
object TranslationChunkSplitter {

    /**
     * 单段再切上限。翻译路径不再合并相邻段；仅当**一段**超过本上限时才拆。
     */
    const val HTML_PACK_MAX_TOKENS = 360

    /** 纯文本单段再切上限（与历史 TRANSLATE_INPUT_CHUNK 对齐）。 */
    const val PLAIN_PACK_MAX_TOKENS = 1000

    private val BlankParagraph = Regex("""(\r?\n){2,}""")
    private val HtmlParaClose = Regex("""(?i)</p>\s*""")

    fun units(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return listOf(text)
        val byBlank = BlankParagraph.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
        if (byBlank.size >= 2) return byBlank
        if (HtmlParaClose.containsMatchIn(trimmed) && Regex("""(?i)</p>\s*<p""").containsMatchIn(trimmed)) {
            val parts = HtmlParaClose.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                return parts.map { part ->
                    if (part.contains("<p", ignoreCase = true) && !part.contains("</p", ignoreCase = true)) {
                        "$part</p>"
                    } else {
                        part
                    }
                }
            }
        }
        return listOf(trimmed)
    }

    /**
     * 与 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 翻译切分同一粗估：
     * 1 CJK ≈ 0.67 token，其它字符 ≈ 0.25 token。
     */
    fun estimateTokenCount(text: String): Int {
        val cjk = text.count { it.code in 0x4E00..0x9FFF || it.code in 0x3000..0x303F }
        val other = text.length - cjk
        return ((cjk / 1.5) + (other / 4.0)).toInt().coerceAtLeast(1)
    }

    /**
     * 相邻短段合并到不超过 [maxTokens]，减少「一段一 generate」。
     * 超限段保持独立，由调用方再 [split]；不提高单段上限。
     */
    fun mergeAdjacentUnits(
        units: List<String>,
        maxTokens: Int,
        joinWith: String = "\n\n",
    ): List<String> {
        if (units.size <= 1) return units
        val merged = mutableListOf<String>()
        val current = StringBuilder()
        var currentTokens = 0
        for (unit in units) {
            val unitTokens = estimateTokenCount(unit)
            if (current.isEmpty()) {
                current.append(unit)
                currentTokens = unitTokens
                continue
            }
            if (currentTokens + unitTokens <= maxTokens) {
                current.append(joinWith).append(unit)
                currentTokens += unitTokens
            } else {
                merged.add(current.toString())
                current.clear()
                current.append(unit)
                currentTokens = unitTokens
            }
        }
        if (current.isNotEmpty()) merged.add(current.toString())
        return merged
    }
}
