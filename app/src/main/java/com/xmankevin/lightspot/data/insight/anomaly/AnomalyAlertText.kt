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
        """^(?:本批出现)?(?:(?:one|two|three|four|five|six|seven|eight|nine|ten|a|an|the|topic|topics|surge|surges|\d+)\s*)?话题骤增\s*[，,：:]\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val SurgeQuoted = Regex("""^(?:本批出现)?[「"](.+?)[」"]话题骤增$""")
    private val SurgeTopicBeforeLabel = Regex("""^(?:本批出现)?[「"]?(.+?)[」"]?话题骤增$""")
    private val EnglishFillerTokens = setOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "a", "an", "the", "topic", "topics", "surge", "surges",
    )
    private const val BatchPrefix = "本批出现"
    private const val SurgeSuffix = "话题骤增"
    private const val DebunkSuffix = "辟谣"
    private const val ReversalSuffix = "反转"
    /** 引号里超过这么多个字才截断。三类组名共用 [visibleQuotedCore]。 */
    private const val QuotedCoreMaxChars = 10
    /**
     * 东亚正文省略号，与 [com.xmankevin.lightspot.util.display.DisplayCopyFormatter] 一致：
     * 中文标题用 ⋯（U+22EF），不用英文的 …，也不用三个句点。
     */
    private const val EastAsianEllipsis = "⋯"
    private val QuotedBatch = Regex("""^(?:本批出现)?[「"](.+?)[」"](话题骤增|辟谣|结论反转|反转)$""")

    fun displayTitle(raw: String, kind: AnomalyAlert.Kind): String {
        val normalized = normalize(raw, kind).trim()
        if (normalized.length <= AnomalyAlertConstraints.TEXT_MAX_LEN) return normalized
        return normalized.take(AnomalyAlertConstraints.TEXT_MAX_LEN)
    }

    fun surgeTitle(topic: String): String {
        val cleaned = cleanTopic(topic)
        if (cleaned.isEmpty() || isEnglishFiller(cleaned)) return SurgeSuffix
        return quotedBatchTitle(cleaned, SurgeSuffix, AnomalyAlert.Kind.SURGE)
    }

    /** 前缀「本批出现」，引号里是被辟谣的说法。 */
    fun debunkTitle(claim: String): String = quotedBatchTitle(claim, DebunkSuffix, AnomalyAlert.Kind.DEBUNK)

    /** 前缀「本批出现」，引号里是发生反转的那件事。后缀是「反转」。 */
    fun reversalTitle(matter: String): String = quotedBatchTitle(matter, ReversalSuffix, AnomalyAlert.Kind.REVERSAL)

    private fun quotedBatchTitle(core: String, suffix: String, kind: AnomalyAlert.Kind): String {
        val shown = visibleQuotedCore(core)
        if (shown.isEmpty()) return kindFallback(kind)
        return "$BatchPrefix「$shown」$suffix"
    }

    /** 超过 [QuotedCoreMaxChars] 个字时只留前 10 个字，再接东亚省略号。已带省略号的不再截第二次。 */
    private fun visibleQuotedCore(core: String): String {
        val cleaned = cleanTopic(core).trimEnd('⋯', '…')
        if (cleaned.isEmpty()) return ""
        val count = cleaned.codePointCount(0, cleaned.length)
        if (count <= QuotedCoreMaxChars) return cleaned
        val end = cleaned.offsetByCodePoints(0, QuotedCoreMaxChars)
        return cleaned.substring(0, end) + EastAsianEllipsis
    }

    fun normalize(raw: String, kind: AnomalyAlert.Kind): String {
        var text = raw.trim().trim('"', '“', '”', '\'')
        if (text.isEmpty()) return kindFallback(kind)
        rebuildQuoted(text, kind)?.let { return it }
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

    private fun rebuildQuoted(text: String, kind: AnomalyAlert.Kind): String? {
        val match = QuotedBatch.matchEntire(text) ?: return null
        val core = cleanTopic(match.groupValues[1])
        if (core.isEmpty()) return null
        val suffixKind = when (match.groupValues[2]) {
            SurgeSuffix -> AnomalyAlert.Kind.SURGE
            DebunkSuffix -> AnomalyAlert.Kind.DEBUNK
            "结论反转", ReversalSuffix -> AnomalyAlert.Kind.REVERSAL
            else -> return null
        }
        if (suffixKind != kind) return null
        return when (kind) {
            AnomalyAlert.Kind.SURGE -> surgeTitle(core)
            AnomalyAlert.Kind.DEBUNK -> debunkTitle(core)
            AnomalyAlert.Kind.REVERSAL -> reversalTitle(core)
            AnomalyAlert.Kind.BREAKING -> null
        }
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
