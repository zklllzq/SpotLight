package com.xmankevin.lightspot.data.llm.summary
/**
 * 7 天档案 / 收藏摘要结尾策略：统一「未来展望」；联网可用时注入检索，否则本地生成。
 * 每日简报恒为「总结」，不参与本策略。
 */
object MultiSummaryClosingPolicy {

    enum class ClosingMode {
        OUTLOOK,
        SUMMARY,
    }

    fun closingModeFromSearchPrefix(searchPrefix: String): ClosingMode =
        if (searchPrefix.isNotBlank()) ClosingMode.OUTLOOK else ClosingMode.SUMMARY

    private val domainTag = Regex("【([^】]{2,30})】")

    /**
     * 联网检索词：语料里命中最多的搜索词，加上正文里最热的【领域】。
     * 两边都没有时用 [fallback]。
     */
    fun buildClosingSearchQuery(
        keywords: List<String>,
        existingSummary: String,
        corpusTexts: List<String> = emptyList(),
        fallback: String = "未来行业趋势",
    ): String {
        val corpus = buildList {
            addAll(corpusTexts)
            if (existingSummary.isNotBlank()) add(existingSummary)
        }
        return composeWebSearchQuery(
            keyword = mostHitTerm(keywords, corpus),
            domain = hottestDomain(corpus),
            fallback = fallback,
        )
    }

    /** 候选词在语料里出现次数最多的一个。都没出现则不选。同次数保留更靠前的候选。 */
    fun mostHitTerm(candidates: List<String>, corpus: List<String>): String? {
        val eligible = candidates.map { it.trim() }.filter { it.length in 2..30 }.distinct()
        if (eligible.isEmpty() || corpus.isEmpty()) return null
        var best: String? = null
        var bestCount = 0
        for (term in eligible) {
            var count = 0
            for (text in corpus) {
                var from = 0
                while (from <= text.length) {
                    val found = text.indexOf(term, from, ignoreCase = true)
                    if (found < 0) break
                    count++
                    from = found + term.length.coerceAtLeast(1)
                }
            }
            if (count > bestCount) {
                bestCount = count
                best = term
            }
        }
        return if (bestCount > 0) best else null
    }

    /** 【领域】后面的正文越长，这个领域越热。同热度保留先出现的。 */
    fun hottestDomain(texts: List<String>): String? {
        val scores = LinkedHashMap<String, Int>()
        for (text in texts) {
            if (text.isBlank()) continue
            val matches = domainTag.findAll(text).toList()
            for ((index, match) in matches.withIndex()) {
                val name = match.groupValues[1].trim()
                if (name.length !in 2..30) continue
                val bodyStart = match.range.last + 1
                val bodyEnd = matches.getOrNull(index + 1)?.range?.first ?: text.length
                val weight = text.substring(bodyStart, bodyEnd).count { !it.isWhitespace() }.coerceAtLeast(1)
                scores[name] = (scores[name] ?: 0) + weight
            }
        }
        return scores.maxByOrNull { it.value }?.key
    }

    fun composeWebSearchQuery(keyword: String?, domain: String?, fallback: String): String {
        val pickedKeyword = keyword?.trim().orEmpty()
        val pickedDomain = domain?.trim().orEmpty()
        return when {
            pickedKeyword.isNotEmpty() &&
                pickedDomain.isNotEmpty() &&
                !pickedKeyword.equals(pickedDomain, ignoreCase = true) ->
                "$pickedKeyword $pickedDomain"
            pickedKeyword.isNotEmpty() -> pickedKeyword
            pickedDomain.isNotEmpty() -> pickedDomain
            else -> fallback
        }
    }

    fun hasClosingMarker(text: String, mode: ClosingMode): Boolean = when (mode) {
        ClosingMode.OUTLOOK -> text.contains("未来展望")
        ClosingMode.SUMMARY -> text.contains("总结：")
    }

    fun appendClosingIfMissing(body: String, closingParagraph: String, mode: ClosingMode): String {
        if (closingParagraph.isBlank()) return body
        if (hasClosingMarker(body, mode)) return body
        return "$body\n\n$closingParagraph"
    }
}
