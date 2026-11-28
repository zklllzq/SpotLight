package com.xmankevin.lightspot.data.llm.translate

/**
 * 链上可见文字：从**已生成的译文**摘录，而不是脱离正文另译一遍。
 * 小模型把多条链揉成一行、或吐出序号残留时，解析层丢弃无效行。
 */
object TranslatedLinkPhrases {

    fun parseLines(raw: String, expected: Int): List<String>? {
        if (expected <= 0) return emptyList()
        val lines = raw.lines().map { line ->
            line.trim().replace(Regex("^\\d+\\s*[.、.)]\\s*"), "").trim()
        }.filter { it.isNotBlank() }
        if (lines.size < expected) return null
        return lines.take(expected).map { line ->
            if (line.matches(Regex("""^\d{1,3}$"""))) "" else line
        }
    }

    fun extractiveUserPrompt(phrases: List<String>, destBody: String, targetLangName: String): String {
        val lines = phrases.mapIndexed { i, p -> "${i + 1}. ${p.take(80)}" }.joinToString("\n")
        val dest = destBody.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(1500)
        return if (dest.length >= 8) {
            "下面是已译正文。为每条原文超链接，从正文中摘出已经出现的最短对应片段（约2–16字）。" +
                "必须是正文里的连续文字，禁止编造正文没有的词。每行一条，与输入顺序一致：\n" +
                "正文：$dest\n原文链接：\n$lines"
        } else {
            "将下列新闻超链接上的可见文字译成${targetLangName}。每行一条短词（约2–12字），不要整句、不要解释：\n$lines"
        }
    }
}
