package com.xmankevin.lightspot.data.insight.profile
private const val READING_FACTS_PROMPT_TOP_N = 15

fun buildReadingFactsBlock(
    facts: List<AiProfileReadingFactRecord>,
    liveLabelsByLink: Map<String, InboxTriageLabelAtRead> = emptyMap(),
): String {
    if (facts.isEmpty()) return ""
    val top = facts
        .sortedWith(
            compareByDescending<AiProfileReadingFactRecord> { it.engagementRatio }
                .thenByDescending { it.lastReadAtMillis },
        )
        .take(READING_FACTS_PROMPT_TOP_N)
    return buildString {
        appendLine("【隐式阅读行为（B-阅读事实，须纳入 readerSummary 中的阅读习惯/深度/与分流一致性描述）】")
        for (fact in top) {
            val label = when (liveLabelsByLink[fact.link]) {
                InboxTriageLabelAtRead.NOW -> "NOW"
                InboxTriageLabelAtRead.LATER -> "LATER"
                InboxTriageLabelAtRead.SKIP -> "SKIP"
                InboxTriageLabelAtRead.UNKNOWN, null -> null
            }
            val dwellMin = (fact.totalDwellMs / 60_000f).let { m ->
                if (m >= 1f) "${m.toInt()}分" else "${(fact.totalDwellMs / 1000f).toInt()}秒"
            }
            val depth = "深度${"%.2f".format(fact.engagementRatio)}"
            val line = if (label == null) {
                "· ${fact.title.take(40)}｜$depth｜${fact.wordCount}字｜累计$dwellMin"
            } else {
                "· ${fact.title.take(40)}｜$label｜$depth｜${fact.wordCount}字｜累计$dwellMin"
            }
            appendLine(line)
        }
    }.trim()
}
