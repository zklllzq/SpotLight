package com.xmankevin.lightspot.data.llm.translate

/**
 * 英文月份源语接地：原文出现某月时，纠正译文邻月错位，并把「年初 N 月」收成「N 月初」。
 * 供 [TranslationPostProcessor] 与叙述锚点词核共用同一月表，禁止各处再写一份。
 */
object TranslationEnglishMonths {

    val ENGLISH: List<Pair<String, Int>> = listOf(
        "january" to 1, "february" to 2, "march" to 3, "april" to 4,
        "may" to 5, "june" to 6, "july" to 7, "august" to 8,
        "september" to 9, "october" to 10, "november" to 11, "december" to 12,
    )

    val ENGLISH_NAMES: Set<String> = ENGLISH.map { it.first }.toSet()

    private val CN_MONTH_NUM = arrayOf(
        "", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二",
    )

    fun sourceMentionsEnglishMonth(source: String, englishName: String): Boolean {
        if (englishName == "may") {
            return Regex("""\b(?:early|late|mid|in)\s+May\b|\bMay\s+\d{1,2}\b""").containsMatchIn(source)
        }
        return Regex("""\b${Regex.escape(englishName)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)
    }

    fun destCores(month: Int, early: Boolean): List<String> {
        if (month !in 1..12) return emptyList()
        val cn = CN_MONTH_NUM[month]
        val out = mutableListOf<String>()
        if (early) {
            out += listOf("$month 月初", "${month}月初", "${cn}月初")
        }
        out += listOf("$month 月", "${month}月", "${cn}月")
        return out
    }

    fun repair(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        val needed = ENGLISH
            .filter { (name, _) -> sourceMentionsEnglishMonth(source, name) }
            .map { it.second }
            .toSet()
        if (needed.isEmpty()) return dest
        var s = dest
        for ((name, month) in ENGLISH) {
            if (!Regex("""\bearly\s+${Regex.escape(name)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
                continue
            }
            val cn = CN_MONTH_NUM[month]
            s = Regex("""年初\s*$month\s*月""").replace(s, "${month}月初")
            s = s.replace("年初${cn}月", "${month}月初")
        }
        for (month in needed) {
            if (destHasChineseMonth(s, month)) continue
            for (wrong in listOf(month - 1, month + 1)) {
                if (wrong !in 1..12 || wrong in needed) continue
                if (!destHasChineseMonth(s, wrong)) continue
                s = replaceChineseMonthNumber(s, wrong, month)
            }
        }
        return s
    }

    private fun chineseMonthTokenRegex(month: Int): Regex = when (month) {
        1 -> Regex("""(?<!十)一月""")
        2 -> Regex("""(?<!十)二月""")
        10 -> Regex("""十月(?!一|二)""")
        11 -> Regex("""十一月""")
        12 -> Regex("""十二月""")
        else -> Regex("""${CN_MONTH_NUM[month]}月""")
    }

    private fun destHasChineseMonth(dest: String, month: Int): Boolean {
        if (month !in 1..12) return false
        if (Regex("""(?<!\d)$month\s*月""").containsMatchIn(dest)) return true
        return chineseMonthTokenRegex(month).containsMatchIn(dest)
    }

    private fun replaceChineseMonthNumber(dest: String, from: Int, to: Int): String {
        if (from !in 1..12 || to !in 1..12 || from == to) return dest
        var s = dest
        s = Regex("""(?<!\d)$from(\s*)月""").replace(s, "$to$1月")
        s = chineseMonthTokenRegex(from).replace(s, "${CN_MONTH_NUM[to]}月")
        return s
    }
}
