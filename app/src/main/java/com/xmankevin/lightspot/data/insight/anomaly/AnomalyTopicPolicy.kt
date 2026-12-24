package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.insight.triage.EventPhraseTopicMaxChars
import com.xmankevin.lightspot.data.insight.triage.isEventPhraseTopic

/**
 * 一段文字能不能当异常组的主题。骤增、辟谣、反转、已落盘的旧组只走这一处判定。
 *
 * 主题写不下就不成立，这里从不截断。界面上的超长打点归 [AnomalyAlertText.displayTitle]。
 */
internal object AnomalyTopicPolicy {
    /** 主题最多这么多个字，空白不计。 */
    const val MAX_CHARS = EventPhraseTopicMaxChars

    /** 合格就返回收拾好首尾的主题，不合格返回 null。 */
    fun qualify(raw: String): String? {
        val text = AnomalyTitlePunctuationPolicy.trimEdges(raw) { it in EDGE }
        val dense = text.filterNot(Char::isWhitespace)
        return text.takeIf {
            dense.codePointCount(0, dense.length) <= MAX_CHARS &&
                ELLIPSIS.none(dense::contains) &&
                AnomalyTitlePunctuationPolicy.firstBreakOutside(dense, AnomalyReversalTitlePolicy.CLAUSE_BREAKS) < 0 &&
                isEventPhraseTopic(dense) &&
                !CUT_DATE.containsMatchIn(dense) &&
                !FRAGMENT_HEAD.containsMatchIn(dense) &&
                !FRAGMENT_TAIL.containsMatchIn(dense)
        }
    }

    /**
     * 模型起的主题还要对得上组内标题：日期照抄整段，数字在标题里出现过，用字大半来自标题。
     * 组标题后面已经写了辟谣或反转，主题里再写一次就不收。
     */
    fun qualifyNamed(raw: String, kind: AnomalyAlert.Kind, titles: List<String>): String? {
        val topic = qualify(raw) ?: return null
        val name = topic.filterNot(Char::isWhitespace)
        val source = titles.joinToString("\n") { title -> title.filterNot(Char::isWhitespace) }
        if (VERDICTS.getValue(kind).any(name::contains)) return null
        if (kind == AnomalyAlert.Kind.SURGE && AnomalyAlertConstraints.textContainsUncertainty(name)) return null
        val sourceDates = DATE.findAll(source).flatMap { sequenceOf(it.value, it.value.substringAfter('年')) }.toSet()
        if (DATE.findAll(name).any { it.value !in sourceDates }) return null
        val sourceNumbers = NUMBER.findAll(source).map { it.value }.toSet()
        if (NUMBER.findAll(name).any { it.value !in sourceNumbers }) return null
        val letters = name.filter(Char::isLetter)
        val shared = letters.count { source.contains(it, ignoreCase = true) }
        return topic.takeIf { shared * 10 >= letters.length * MIN_SHARED_TENTHS }
    }

    private const val MIN_SHARED_TENTHS = 6
    private const val EDGE = "，,。、；;：:|｜！!？?"
    private val ELLIPSIS = listOf("⋯", "…", "...")

    /** 有月没有日的半截日期：「12月3」。 */
    private val CUT_DATE = Regex("""\d月\d{1,2}(?![\d日号])""")

    /** 「对腾龙的收购提案」少了做这件事的人，「的」「被」起头是从句子中间切出来的。 */
    private val FRAGMENT_HEAD = Regex("^(?:[的了被并而但]|[对向就把因].{1,8}的)")
    private val FRAGMENT_TAIL = Regex("[的或被把]$")
    private val DATE = Regex("""(?:\d{2,4}年)?\d{1,2}月(?:\d{1,2}[日号])?|\d{1,2}日""")
    private val NUMBER = Regex("""\d+(?:\.\d+)?""")
    private val VERDICTS = mapOf(
        AnomalyAlert.Kind.DEBUNK to listOf("辟谣", "不实", "谣言", "假消息"),
        AnomalyAlert.Kind.REVERSAL to listOf("反转"),
        AnomalyAlert.Kind.SURGE to listOf("骤增"),
        AnomalyAlert.Kind.BREAKING to emptyList(),
    )
}
