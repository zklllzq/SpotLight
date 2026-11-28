package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult

/** 联网结果落到异常组之前先丢掉对不上的、写不完的句子。 */
object AnomalyEvidenceTextPolicy {
    fun matches(query: String, result: WebSearchResult): Boolean {
        val needles = needles(query)
        if (needles.isEmpty()) return false
        val hay = "${result.title} ${result.snippet}"
        return needles.any { needle -> hay.contains(needle, ignoreCase = true) }
    }

    fun displayTitle(raw: String): String? = oneClause(raw, maxLen = 42)

    fun displaySummary(raw: String, title: String): String? {
        val clause = oneClause(raw, maxLen = 48) ?: return null
        if (clause == title) return null
        return clause
    }

    private fun needles(query: String): List<String> {
        val fromTokens = SurgeTopicTokenPolicy.tokensInTitle(query)
        if (fromTokens.isNotEmpty()) return fromTokens
        return query.split(' ', '，', '、').map { it.trim() }.filter { it.length >= 2 }
    }

    private fun oneClause(raw: String, maxLen: Int): String? {
        var text = raw.replace(Regex("\\s+"), " ").trim()
        if (text.contains("datetime:", ignoreCase = true)) return null
        if (text.contains("PR#") || text.contains("认领者收口")) return null
        // 只把独立的 `#`（行首或前面是空白、标点）当分段号；「C# 14」「F#」里的 # 是名字的一部分。
        val hash = text.indices.lastOrNull { i ->
            text[i] == '#' && (i == 0 || !text[i - 1].isLetterOrDigit())
        } ?: -1
        if (hash >= 0 && hash < text.lastIndex) {
            val after = text.substring(hash + 1).trim()
            if (after.length >= 6) text = after
        }
        while (text.startsWith("#")) text = text.removePrefix("#").trim()
        text = text.replace(GLUED_HOST, "").trim().trimEnd('.', '·', '-', ':', '：', '/', '、')
        if (text.length < 6) return null
        val end = text.indexOfAny(charArrayOf('。', '！', '？', '!', '?'))
        if (end in 6 until maxLen) return text.substring(0, end + 1).trim()
        if (text.length <= maxLen) return text
        val pause = text.indexOfAny(charArrayOf('，', ',', '、', '；', ';'), startIndex = 8)
        if (pause in 8 until maxLen) return text.substring(0, pause).trim()
        return null
    }

    private val GLUED_HOST = Regex(
        """(?i)(?:\s*[.·]\s*|\s+)(?:[a-z0-9-]+\.)+(?:com|cn|net|org|qq\.com)(?:\.[a-z]{2})?$""",
    )
}
