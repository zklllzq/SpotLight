package com.xmankevin.lightspot.data.insight.anomaly
/**
 * 异常块组标题：对外只出中文短句。云侧常写成 `one 话题骤增，话题名` 这类中英混排，展示前统一改写。
 */
object AnomalyAlertText {
    private val LeadingEnglishFiller = Regex(
        """^(?:one|two|three|four|five|six|seven|eight|nine|ten|a|an|the|topic|topics|surge|surges|\d+)\b[\s:：,，、\-]*""",
        RegexOption.IGNORE_CASE,
    )
    private val SurgeTopicAfterLabel = Regex(
        """^(?:(?:one|two|three|four|five|six|seven|eight|nine|ten|a|an|the|topic|topics|surge|surges|\d+)\s*)?话题骤增\s*[，,：:]\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val SurgeQuoted = Regex("""^[「"](.+?)[」"]话题骤增$""")
    private val SurgeTopicBeforeLabel = Regex("""^[「"]?(.+?)[」"]?话题骤增$""")
    private val EnglishFillerTokens = setOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "a", "an", "the", "topic", "topics", "surge", "surges",
    )
    private const val SurgeSuffix = "话题骤增"
    private const val SurgeWrapperLen = 2 + SurgeSuffix.length

    fun displayTitle(raw: String, kind: AnomalyAlert.Kind): String {
        val normalized = normalize(raw, kind).trim()
        if (normalized.length <= AnomalyAlertConstraints.TEXT_MAX_LEN) return normalized
        return normalized.take(AnomalyAlertConstraints.TEXT_MAX_LEN)
    }

    fun surgeTitle(topic: String): String {
        val cleaned = cleanTopic(topic)
        if (cleaned.isEmpty() || isEnglishFiller(cleaned)) return SurgeSuffix
        val maxTopic = (AnomalyAlertConstraints.TEXT_MAX_LEN - SurgeWrapperLen).coerceAtLeast(1)
        return "「${cleaned.take(maxTopic)}」$SurgeSuffix"
    }

    fun normalize(raw: String, kind: AnomalyAlert.Kind): String {
        var text = raw.trim().trim('"', '“', '”', '\'')
        if (text.isEmpty()) return kindFallback(kind)
        if (kind == AnomalyAlert.Kind.SURGE) {
            extractSurgeTopic(text)?.let { return surgeTitle(it) }
        }
        text = stripLeadingEnglishFiller(text)
        if (kind == AnomalyAlert.Kind.SURGE) {
            extractSurgeTopic(text)?.let { return surgeTitle(it) }
        }
        if (text.isEmpty() || isMostlyEnglish(text)) return kindFallback(kind)
        return text
    }

    fun extractedSurgeTopic(raw: String): String? {
        val text = raw.trim().trim('"', '“', '”', '\'')
        if (text.isEmpty()) return null
        extractSurgeTopic(text)?.let { return it }
        return extractSurgeTopic(stripLeadingEnglishFiller(text))
    }

    private fun extractSurgeTopic(text: String): String? {
        SurgeQuoted.matchEntire(text)?.groupValues?.getOrNull(1)?.let { quoted ->
            val topic = cleanTopic(quoted)
            if (topic.isNotEmpty() && !isEnglishFiller(topic)) return topic
        }
        SurgeTopicAfterLabel.matchEntire(text)?.groupValues?.getOrNull(1)?.let { after ->
            val topic = cleanTopic(after)
            if (topic.isNotEmpty() && !isEnglishFiller(topic)) return topic
        }
        SurgeTopicBeforeLabel.matchEntire(text)?.groupValues?.getOrNull(1)?.let { before ->
            val topic = cleanTopic(before)
            if (topic.isNotEmpty() && !isEnglishFiller(topic)) return topic
        }
        return null
    }

    private fun stripLeadingEnglishFiller(text: String): String {
        var current = text.trim()
        repeat(4) {
            val stripped = LeadingEnglishFiller.replaceFirst(current, "").trim()
            if (stripped == current) return current
            current = stripped
        }
        return current
    }

    private fun cleanTopic(topic: String): String =
        topic.trim().trim('「', '」', '"', '“', '”', '\'', ' ', '，', ',', '：', ':')

    private fun isEnglishFiller(token: String): Boolean =
        token.lowercase() in EnglishFillerTokens

    private fun isMostlyEnglish(text: String): Boolean {
        var latin = 0
        var cjk = 0
        for (ch in text) {
            when {
                ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
                ch.code in 0x4E00..0x9FFF -> cjk++
            }
        }
        return latin > 0 && latin >= cjk
    }

    private fun kindFallback(kind: AnomalyAlert.Kind): String = when (kind) {
        AnomalyAlert.Kind.SURGE -> SurgeSuffix
        AnomalyAlert.Kind.BREAKING -> SurgeSuffix
        AnomalyAlert.Kind.REVERSAL -> "本批出现结论反转信号"
        AnomalyAlert.Kind.DEBUNK -> "本批出现辟谣相关报道"
    }
}
