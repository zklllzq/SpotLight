package com.xmankevin.lightspot.data.llm.translate

/**
 * 叙述性锚点实词 → 中文词核。套链时只在已对齐的从句里包最短命中核，禁止写整句金句。
 *
 * 只收跨篇稳定的内容词（月份、stopgap、灾难程度）。
 * 不收「通过了一项…」这类单篇句子，也不把 passed+measure 默认当成临时拨款。
 */
object TranslationLinkLexicon {

    private data class Lemma(
        val pattern: Regex,
        val cores: List<String>,
        val weight: Int,
    )

    private val LEMMAS: List<Lemma> = listOf(
        Lemma(
            Regex("""\bstopgap\b""", RegexOption.IGNORE_CASE),
            listOf("临时拨款", "临时法案", "临时措施", "临时预算", "临时"),
            weight = 3,
        ),
        Lemma(
            Regex("""\bcatastroph(?:e|ic|ically)?\b""", RegexOption.IGNORE_CASE),
            listOf("灾难性", "灾难"),
            weight = 3,
        ),
        Lemma(
            Regex("""\bdecried\b|\bdecry\b""", RegexOption.IGNORE_CASE),
            listOf("谴责", "批评"),
            weight = 1,
        ),
    )

    fun destCoresForAnchor(anchor: String): List<String> {
        if (anchor.isBlank()) return emptyList()
        val scored = mutableListOf<Pair<String, Int>>()
        val early = Regex("""\bearly\b""", RegexOption.IGNORE_CASE).containsMatchIn(anchor)
        for ((name, month) in TranslationEnglishMonths.ENGLISH) {
            if (!TranslationEnglishMonths.sourceMentionsEnglishMonth(anchor, name)) continue
            val weight = if (early) 3 else 2
            for (core in TranslationEnglishMonths.destCores(month, early)) {
                scored += core to weight * 100 + core.length
            }
        }
        for (lemma in LEMMAS) {
            if (!lemma.pattern.containsMatchIn(anchor)) continue
            for (core in lemma.cores) {
                scored += core to lemma.weight * 100 + core.length
            }
        }
        return scored.sortedByDescending { it.second }.map { it.first }.distinct()
    }
}
