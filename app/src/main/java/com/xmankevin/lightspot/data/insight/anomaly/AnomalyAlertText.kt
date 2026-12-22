package com.xmankevin.lightspot.data.insight.anomaly
/**
 * 异常组标题：`本批出现「主题」话题骤增 / 辟谣 / 反转`。引号里只放 [AnomalyTopicPolicy] 判合格的主题。
 * 落盘用 [title] 写全主题；界面用 [displayTitle]，超长打点。
 * 已落盘的旧标题也从这里取主题，取不出合格主题的组不显示。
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
    private val QuotedBatch = Regex("""^(?:本批出现)?[「"](.+?)[」"](话题骤增|辟谣|结论反转|反转)$""")

    /** 主题在界面上最多显示这么多个字。 */
    private const val DisplayTopicMaxChars = 10

    /** 打点不能落在日期或数字中间。 */
    private val DateOrNumber = Regex(
        """\d{4}[-/.]\d{1,2}(?:[-/.]\d{1,2})?|(?:\d{2,4}年)?\d{1,2}月(?:\d{1,2}[日号])?|\d+(?:\.\d+)?[%万亿年日号]*""",
    )

    /** 旧版落盘组名引号里只写原话的前这么多个字。签名和旧忽略记录都按它认。 */
    private const val IdentitySeedChars = 10
    private val IdentityEdge = charArrayOf('「', '」', '"', '“', '”', '\'', ' ', '，', ',', '：', ':')

    fun title(topic: String, kind: AnomalyAlert.Kind): String = "$BatchPrefix「$topic」${suffixOf(kind)}"

    /**
     * 规则认出的原话在旧版组名引号里的写法：前 10 个字，超长接 ⋯。
     * 只用来认组，不上屏。模型怎么起名都不影响它，升级前点过已读、忽略的组仍认得出。
     */
    fun identityCore(seed: String): String {
        val cleaned = seed.trim(*IdentityEdge).trimEnd('⋯', '…')
        if (cleaned.codePointCount(0, cleaned.length) <= IdentitySeedChars) return cleaned
        return cleaned.substring(0, cleaned.offsetByCodePoints(0, IdentitySeedChars)) + "⋯"
    }

    /** 界面上的组名。只管显示，忽略、合并和检索都用完整主题。 */
    fun displayTitle(topic: String, kind: AnomalyAlert.Kind): String = title(clipForDisplay(topic), kind)

    /** 超过 [DisplayTopicMaxChars] 个字只留前面的，再接 ⋯；截断处切到日期或数字时，整段日期不显示。 */
    private fun clipForDisplay(topic: String): String {
        if (topic.codePointCount(0, topic.length) <= DisplayTopicMaxChars) return topic
        val limit = topic.offsetByCodePoints(0, DisplayTopicMaxChars)
        val split = DateOrNumber.findAll(topic).firstOrNull { it.range.first < limit && it.range.last >= limit }
        val end = when {
            split == null -> limit
            split.range.first > 0 -> split.range.first
            else -> split.range.last + 1
        }
        if (end == topic.length) return topic
        return AnomalyTitlePunctuationPolicy.dropUnpaired(topic.substring(0, end)).trimEnd() + "⋯"
    }

    /** 这一组的合格主题。旧组名被省略号截断时，从检索词里取回完整说法再判；仍不合格就是 null。 */
    fun topicOf(alert: AnomalyAlert): String? {
        val core = when (alert.kind) {
            AnomalyAlert.Kind.SURGE -> extractedSurgeTopic(alert.text)
            AnomalyAlert.Kind.DEBUNK, AnomalyAlert.Kind.REVERSAL -> quotedCore(alert.text, alert.kind)
            AnomalyAlert.Kind.BREAKING -> null
        } ?: return null
        val full = restoreClipped(core, alert.searchQuery)
        val claim = if (alert.kind == AnomalyAlert.Kind.DEBUNK) {
            AnomalyReversalTitlePolicy.normalizeClaim(full) ?: full
        } else {
            full
        }
        return AnomalyTopicPolicy.qualify(claim)
    }

    private fun restoreClipped(core: String, searchQuery: String): String {
        val kept = core.trimEnd('⋯', '…')
        if (kept.length == core.length) return core
        val full = AnomalyReversalTitlePolicy.claimOfSearchQuery(searchQuery)
        return if (kept.isNotEmpty() && full.startsWith(kept)) full else core
    }

    private fun quotedCore(text: String, kind: AnomalyAlert.Kind): String? {
        val match = QuotedBatch.matchEntire(text.trim()) ?: return null
        val suffix = match.groupValues[2].removePrefix("结论")
        return match.groupValues[1].takeIf { suffix == suffixOf(kind) }
    }

    private fun suffixOf(kind: AnomalyAlert.Kind): String = when (kind) {
        AnomalyAlert.Kind.SURGE, AnomalyAlert.Kind.BREAKING -> SurgeSuffix
        AnomalyAlert.Kind.DEBUNK -> DebunkSuffix
        AnomalyAlert.Kind.REVERSAL -> ReversalSuffix
    }

    fun extractedSurgeTopic(raw: String): String? {
        val text = trimTitleEdges(raw)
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

    private fun trimTitleEdges(raw: String): String =
        AnomalyTitlePunctuationPolicy.trimEdges(raw) { it == '\'' }

    private fun cleanTopic(topic: String): String =
        AnomalyTitlePunctuationPolicy.trimEdges(topic) { it in TopicEdgePunct }

    private val TopicEdgePunct = charArrayOf('\'', '，', ',', '：', ':')

    private fun isEnglishFiller(token: String): Boolean =
        token.lowercase() in EnglishFillerTokens
}
