package com.xmankevin.lightspot.data.llm.translate

/**
 * 译文套链时的锚点 token 工具：CJK / 从句切分、锚点里的区分性数字与拉丁专名、
 * 在译文纯文本里按提示位置找最近命中、以及「据 / 根据」类归因从句判定。
 * 纯字符串，不碰 Jsoup；由 [HtmlLinkParser] 在段内定位链接落点时调用。
 */
internal object TranslatedLinkAnchorTokens {

    fun isCjk(c: Char): Boolean = c.code in 0x4E00..0x9FFF

    fun cjkCount(s: String): Int = s.count { isCjk(it) }

    fun isClauseDelim(c: Char): Boolean = when (c) {
        '，', '。', '；', ';', ',', '.', '!', '?', '！', '？', '、', '\n', '…' -> true
        else -> false
    }

    fun splitClauses(s: String): List<String> =
        s.split(Regex("[，。；;,!?！？、\\n]+")).map { it.trim() }.filter { it.length >= 2 }

    val LATIN_STOPWORDS = setOf(
        "a", "an", "the", "of", "for", "to", "in", "on", "at", "and", "or", "with",
        "from", "by", "as", "is", "was", "are", "be", "this", "that", "its", "it",
        "than", "more", "about", "each", "year", "will", "pay",
    )

    fun distinctiveNumbers(anchor: String): List<String> =
        Regex("""\d+(?:\.\d+)?""").findAll(anchor).map { it.value }
            .filter { it != "1" && it != "0" }
            .distinct()
            .sortedByDescending { it.length }
            .toList()

    fun distinctiveLatinWords(anchor: String): List<String> =
        Regex("""[A-Za-z]{2,}""").findAll(anchor).map { it.value }
            .filter { w ->
                val lower = w.lowercase()
                lower !in LATIN_STOPWORDS && (w.length >= 3 || w.all { it.isUpperCase() })
            }
            .distinctBy { it.lowercase() }
            .toList()

    /** GTE-Pro ↔ GTE Pro / GTEPro：译文常去连字符。 */
    fun allIndexOfLooseLatin(plain: String, word: String): List<Int> {
        val direct = allIndexOf(plain, word)
        if (direct.isNotEmpty() || !word.contains('-')) return direct
        val spaced = word.replace('-', ' ')
        val compact = word.replace("-", "")
        return (allIndexOf(plain, spaced) + allIndexOf(plain, compact)).distinct().sorted()
    }

    fun matchLatinLen(plain: String, start: Int, word: String): Int {
        val candidates = listOf(word, word.replace('-', ' '), word.replace("-", ""))
            .filter { it.isNotEmpty() }
            .distinct()
        for (c in candidates) {
            if (plain.regionMatches(start, c, 0, c.length, ignoreCase = true)) return c.length
        }
        return word.length
    }

    fun indexOfWholeNumber(plain: String, number: String): List<Int> {
        val re = Regex("""(?<![0-9.])${Regex.escape(number)}(?![0-9])""")
        return re.findAll(plain).map { it.range.first }.toList()
    }

    fun allIndexOf(plain: String, needle: String): List<Int> {
        if (needle.isBlank()) return emptyList()
        val out = mutableListOf<Int>()
        var from = 0
        while (from <= plain.length - needle.length) {
            val i = plain.indexOf(needle, from, ignoreCase = true)
            if (i < 0) break
            out.add(i)
            from = i + 1
        }
        return out
    }

    fun closestIndex(indices: List<Int>, hint: Int): Int? =
        indices.minByOrNull { kotlin.math.abs(it - hint) }

    fun phraseAround(plain: String, start: Int, end: Int, maxLen: Int = 36): String {
        val n = plain.length
        var i = start.coerceIn(0, n)
        var j = end.coerceIn(0, n)
        while (i > 0 && !isClauseDelim(plain[i - 1])) i--
        while (j < n && !isClauseDelim(plain[j])) j++
        var s = plain.substring(i, j).trim()
        if (s.length > maxLen) {
            i = start
            while (i > 0 && !isClauseDelim(plain[i - 1]) && start - i < maxLen / 2) {
                i--
            }
            while (i > 0 && isCjk(plain[i - 1]) && !isClauseDelim(plain[i - 1])) i--
            j = (i + maxLen).coerceAtMost(n)
            while (j < n && !isClauseDelim(plain[j]) && j - i < maxLen) j++
            s = plain.substring(i, j.coerceAtMost(n)).trim()
        }
        return s
    }

    fun isYearLike(n: String): Boolean =
        n.length == 4 && (n.startsWith("19") || n.startsWith("20"))

    fun statisticNumbers(text: String): Set<String> =
        distinctiveNumbers(text).filterNot { isYearLike(it) }.toSet()

    private val ATTRIBUTION_LATIN = setOf("transcript", "source", "filing", "interview")

    fun isAttributionAnchor(anchor: String): Boolean {
        val words = distinctiveLatinWords(anchor).map { it.lowercase() } +
            anchor.lowercase().split(Regex("\\s+"))
        return words.any { it in ATTRIBUTION_LATIN }
    }

    fun isAttributionDestClause(clause: String): Boolean =
        clause.startsWith("据") ||
            clause.startsWith("根据") ||
            clause.contains("纪要") ||
            clause.contains("记录") ||
            clause.contains("文稿") ||
            clause.contains("转录") ||
            clause.contains("文件")

    fun splitClausesWithStarts(s: String): List<Pair<String, Int>> {
        val clauses = splitClauses(s)
        var from = 0
        return clauses.map { c ->
            val at = s.indexOf(c, from)
            val start = if (at >= 0) at else from
            from = start + c.length
            c to start
        }
    }

    /**
     * 从 CJK 字串起点取整段 run，禁止从「广告」的「告」切开。
     */
    fun fullCjkRunAt(plain: String, hint: Int): String? {
        if (plain.isEmpty()) return null
        val n = plain.length
        val clamped = hint.coerceIn(0, n - 1)
        val seed = (clamped downTo 0).firstOrNull { isCjk(plain[it]) }
            ?: (clamped until n).firstOrNull { isCjk(plain[it]) }
            ?: return null
        var i = seed
        while (i > 0 && isCjk(plain[i - 1])) i--
        var j = seed + 1
        while (j < n && isCjk(plain[j])) j++
        return plain.substring(i, j).trim().takeIf { it.length >= 2 }
    }
}
