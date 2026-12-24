package com.xmankevin.lightspot.data.insight.triage

/**
 * 分流组名、异常组主题、阅读洞察短语共用的字数上限。
 * 写不下就不成立，禁止从中间截断。
 */
internal const val EventPhraseTopicMaxChars = 16

/**
 * 分流组名和骤增话题都要能读成一件事：主体加上发生了什么。
 * 整段只有一个人名，或只有一个词，不算话题。
 * 用户手写的分组名不走这里。
 */
internal fun isEventPhraseTopic(raw: String): Boolean {
    val text = raw.trim()
    if (text.isEmpty()) return false
    return !isBarePersonOrSingleWord(text)
}

private fun isBarePersonOrSingleWord(text: String): Boolean {
    val cjk = text.count(::isCjk)
    if (cjk == 0) return true
    val hasLatin = text.any { it in 'A'..'Z' || it in 'a'..'z' }
    if (!hasLatin && cjk <= 3) return true
    if (!hasLatin && isTransliteratedPersonName(text)) return true
    return false
}

/** 整段就是音译人名（泽连斯基、内塔尼亚胡）。后面还写了事件（访美）则不是。 */
private fun isTransliteratedPersonName(text: String): Boolean {
    if (text.length > 8) return false
    return PERSON_NAME_ENDINGS.any { ending -> text.endsWith(ending) }
}

private val PERSON_NAME_ENDINGS = listOf("斯基", "耶夫", "诺夫", "维奇", "亚胡", "科夫")

private fun isCjk(ch: Char): Boolean {
    val code = ch.code
    return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
}
