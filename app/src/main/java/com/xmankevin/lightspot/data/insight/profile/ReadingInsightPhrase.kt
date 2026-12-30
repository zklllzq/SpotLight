package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.triage.EventPhraseTopicMaxChars

/** 阅读洞察分类、漂移、盲点里的短语上限，与分流组名、异常组主题同一档。 */
internal const val ReadingInsightPhraseMaxChars = EventPhraseTopicMaxChars

/**
 * 合格就返回收拾好首尾的短语，不合格返回 null。
 * 写不下就不成立，这里从不截断。
 */
internal fun qualifyReadingInsightPhrase(
    raw: String,
    sourceTitles: List<String> = emptyList(),
): String? {
    val text = raw.trim().trim(*PhraseEdges)
    if (text.isEmpty()) return null
    if (ELLIPSIS.any(text::contains)) return null
    val dense = text.filterNot(Char::isWhitespace)
    val chars = dense.codePointCount(0, dense.length)
    if (chars !in 2..ReadingInsightPhraseMaxChars) return null
    if (FRAGMENT_HEAD.containsMatchIn(dense) || FRAGMENT_TAIL.containsMatchIn(dense)) return null
    if (DATE_LIKE.containsMatchIn(dense)) return null
    if (LATIN_STOPWORD.matches(dense)) return null
    if (sourceTitles.any { title -> isHardCutPrefix(text, title) }) return null
    return text
}

/** 从标题里取一条完整短句当分类名；整句超过上限就不用，不从中间切开。 */
internal fun readingInsightPhraseFromTitle(title: String): String? {
    val cleaned = title.trim()
    if (cleaned.isEmpty()) return null
    val clauses = cleaned.split(ClauseSplit)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    for (clause in clauses) {
        qualifyReadingInsightPhrase(clause, listOf(cleaned))?.let { return it }
    }
    return qualifyReadingInsightPhrase(cleaned, listOf(cleaned))
}

internal fun qualifyReadingInsightPhrases(
    raw: List<String>,
    sourceTitles: List<String> = emptyList(),
): List<String> = raw.mapNotNull { qualifyReadingInsightPhrase(it, sourceTitles) }.distinct()

/** 旧逻辑曾把标题硬切成 8 字；这种半截前缀不能再当标签。 */
private fun isHardCutPrefix(phrase: String, title: String): Boolean {
    if (phrase.codePointCount(0, phrase.length) != LegacyHardCutChars) return false
    val clauses = title.trim().split(ClauseSplit).map { it.trim() }.filter { it.isNotEmpty() }
    return clauses.any { clause ->
        clause.length > phrase.length && clause.startsWith(phrase)
    }
}

private const val LegacyHardCutChars = 8
/** 连字符夹在字母数字中间（GPT-5、Wi-Fi）时是名字的一部分，不断开。 */
private val ClauseSplit = Regex("(?:[：:，,。；;！!？?｜|—]|(?<![A-Za-z0-9])-|-(?![A-Za-z0-9]))+")
private val ELLIPSIS = listOf("⋯", "…", "...")
private val FRAGMENT_HEAD = Regex("^(?:[的了被并而但]|[对向就把因].{1,8}的)")
private val FRAGMENT_TAIL = Regex("[的或被把欠]$")
/** 日期碎片。数字紧跟在字母后面的是版本号（GPT-5.5、iOS 26.2），是名字的一部分，不算日期。 */
private val DATE_LIKE = Regex("""(?<![A-Za-z\d.])(?<![A-Za-z]-)\d{1,4}[./\-年]\d{1,2}""")
private val LATIN_STOPWORD = Regex("(?i)(?:why|the|and|for|with|from|this|that|what|when|how)")
private val PhraseEdges = charArrayOf(
    '「', '」', '"', '“', '”', '\'', ' ', '，', ',', '：', ':',
    '（', '）', '(', ')', '【', '】', '[', ']',
)
