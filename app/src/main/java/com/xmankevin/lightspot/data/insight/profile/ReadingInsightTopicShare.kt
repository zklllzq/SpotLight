package com.xmankevin.lightspot.data.insight.profile

data class ReadingInsightTopicShare(
    val topic: String,
    val percent: Int,
)

fun readingInsightTopicShares(
    facts: List<AiProfileReadingFactRecord>,
    topics: List<String>,
    period: ReadingInsightPeriod,
    nowMs: Long,
): List<ReadingInsightTopicShare> = readingInsightTopicSharesInWindow(
    facts = facts,
    topics = topics,
    startMs = readingInsightPeriodStartMs(period, nowMs),
    endMs = readingInsightPeriodEndMs(period, nowMs),
)

fun readingInsightContrastWindow(
    period: ReadingInsightPeriod,
    nowMs: Long,
): Pair<Long, Long> = when (period) {
    ReadingInsightPeriod.THIS_WEEK ->
        readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_WEEK, nowMs) to
            readingInsightPeriodEndMs(ReadingInsightPeriod.LAST_WEEK, nowMs)
    ReadingInsightPeriod.LAST_WEEK -> {
        val lastStart = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_WEEK, nowMs)
        (lastStart - 7L * 24L * 60L * 60L * 1000L) to lastStart
    }
    ReadingInsightPeriod.LAST_30_DAYS -> {
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_30_DAYS, nowMs)
        (start - 30L * 24L * 60L * 60L * 1000L) to start
    }
    ReadingInsightPeriod.LAST_90_DAYS -> {
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_90_DAYS, nowMs)
        (start - 90L * 24L * 60L * 60L * 1000L) to start
    }
    ReadingInsightPeriod.LAST_HALF_YEAR -> {
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_HALF_YEAR, nowMs)
        (start - 182L * 24L * 60L * 60L * 1000L) to start
    }
}

fun readingInsightTopicSharesInWindow(
    facts: List<AiProfileReadingFactRecord>,
    topics: List<String>,
    startMs: Long,
    endMs: Long,
): List<ReadingInsightTopicShare> {
    val inPeriod = facts.filter {
        it.lastReadAtMillis in startMs until endMs && it.totalDwellMs >= READING_FACT_MIN_DWELL_MS
    }
    if (inPeriod.isEmpty()) return emptyList()
    val named = topics.map { it.trim() }.filter { it.isNotEmpty() && it != "其它" && it != "其他" }.distinct()
    val assigned = linkedMapOf<String, Int>()
    named.forEach { assigned[it] = 0 }
    inPeriod.forEach { fact ->
        val haystack = fact.title + fact.peerMatchText
        val hit = named.firstOrNull { topic -> haystack.contains(topic) }
        if (hit != null) {
            assigned[hit] = assigned.getValue(hit) + 1
        } else {
            val inferred = readingInsightPhraseFromTitle(fact.title)
            if (inferred != null) {
                assigned[inferred] = (assigned[inferred] ?: 0) + 1
            }
        }
    }
    val total = inPeriod.size.coerceAtLeast(1)
    return assigned.entries
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .take(6)
        .map { (topic, count) ->
            ReadingInsightTopicShare(topic, ((count * 100f) / total).toInt().coerceAtLeast(1))
        }
}

fun readingInsightShortHeadline(
    topics: List<String>,
    drift: String = "",
): String {
    val top = topics.map { it.trim() }.firstOrNull { it.isNotEmpty() }
    val driftText = drift.trim()
    return when {
        top != null && driftText.isNotEmpty() -> "偏向$top，$driftText"
        top != null -> "偏向$top"
        else -> "画像已生成"
    }
}

data class ReadingInsightDriftRow(
    val label: String,
    val value: String,
    val detail: String,
)

fun readingInsightPeriodConclusion(
    period: ReadingInsightPeriod,
    readCount: Int,
    averageDepth: Float,
    previousReadCount: Int,
    previousAverageDepth: Float,
    topTopic: String,
): String {
    val depthPct = (averageDepth * 100f).toInt()
    val topic = topTopic.trim()
    return when (period) {
        ReadingInsightPeriod.THIS_WEEK -> when {
            readCount <= 0 -> "这一周还没有有效阅读"
            previousReadCount > 0 && averageDepth > previousAverageDepth + 0.05f -> "这一周你读得更深了"
            previousReadCount > 0 && readCount > previousReadCount -> "这一周你读得更多了"
            previousReadCount > 0 && readCount < previousReadCount -> "这一周读得比上周少"
            depthPct >= 60 -> "这一周你读得更深了"
            else -> "这一周读了 $readCount 篇，平均深度 ${depthPct}%"
        }
        ReadingInsightPeriod.LAST_WEEK -> when {
            readCount <= 0 -> "上一周还没有有效阅读"
            readCount >= previousReadCount && depthPct < 55 -> "上一周读得多、读得浅"
            depthPct >= 60 -> "上一周你读得更深了"
            else -> "上一周读了 $readCount 篇，平均深度 ${depthPct}%"
        }
        ReadingInsightPeriod.LAST_30_DAYS -> when {
            topic.isNotEmpty() -> "这一个月兴趣在往${topic}收拢"
            readCount <= 0 -> "这一个月还没有有效阅读"
            else -> "这一个月读了 $readCount 篇，平均深度 ${depthPct}%"
        }
        ReadingInsightPeriod.LAST_90_DAYS -> when {
            topic.isNotEmpty() -> "近 90 天兴趣在往${topic}收拢"
            readCount <= 0 -> "近 90 天还没有有效阅读"
            else -> "近 90 天读了 $readCount 篇，平均深度 ${depthPct}%"
        }
        ReadingInsightPeriod.LAST_HALF_YEAR -> when {
            topic.isNotEmpty() -> "近半年兴趣在往${topic}收拢"
            readCount <= 0 -> "近半年还没有有效阅读"
            else -> "近半年读了 $readCount 篇，平均深度 ${depthPct}%"
        }
    }
}

fun readingInsightComputedDriftRows(
    thisShares: List<ReadingInsightTopicShare>,
    previousShares: List<ReadingInsightTopicShare>,
): List<ReadingInsightDriftRow> {
    val prev = previousShares.associate { it.topic to it.percent }
    val rows = mutableListOf<ReadingInsightDriftRow>()
    thisShares.filter { it.topic != "其它" && it.topic != "其他" }.forEach { share ->
        val before = prev[share.topic] ?: 0
        val delta = share.percent - before
        when {
            delta >= 5 -> rows += ReadingInsightDriftRow("在升温", share.topic, "比对照周期多了 ${delta}%")
            delta <= -5 -> rows += ReadingInsightDriftRow("在退潮", share.topic, "比对照周期少了 ${-delta}%")
        }
    }
    previousShares.filter { it.topic != "其它" && it.topic != "其他" }.forEach { share ->
        if (thisShares.none { it.topic == share.topic } && share.percent >= 8) {
            rows += ReadingInsightDriftRow("在退潮", share.topic, "这个周期几乎没再读到")
        }
    }
    return capReadingInsightDriftRows(rows)
}

/** 盲点宫格上限，以及升温、退潮各自的上限。有几条出几条，不超过这个数。 */
internal const val ReadingInsightSignalCardMax = 4

internal fun capReadingInsightDriftRows(
    rows: List<ReadingInsightDriftRow>,
): List<ReadingInsightDriftRow> {
    var warming = 0
    var cooling = 0
    return rows.distinctBy { it.label + it.value }.filter { row ->
        when (row.label) {
            "在升温" -> {
                val keep = warming < ReadingInsightSignalCardMax
                if (keep) warming++
                keep
            }
            "在退潮" -> {
                val keep = cooling < ReadingInsightSignalCardMax
                if (keep) cooling++
                keep
            }
            else -> true
        }
    }
}

fun readingInsightDriftRows(driftTopics: List<String>): List<ReadingInsightDriftRow> {
    val cleaned = driftTopics.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleaned.isEmpty()) return emptyList()
    val rows = mutableListOf<ReadingInsightDriftRow>()
    cleaned.forEachIndexed { index, raw ->
        val warming = raw.contains("升温") || raw.contains("上升") || raw.contains("更多")
        val cooling = raw.contains("退潮") || raw.contains("下降") || raw.contains("减少") || raw.contains("更少")
        val label = when {
            warming && !cooling -> "在升温"
            cooling && !warming -> "在退潮"
            index == 0 -> "在升温"
            index == 1 -> "在退潮"
            else -> "兴趣漂移"
        }
        val value = qualifyReadingInsightPhrase(
            raw
                .replace("在升温", "")
                .replace("在退潮", "")
                .replace("升温", "")
                .replace("退潮", "")
                .trim(' ', '，', ',', '、', '：', ':')
                .ifBlank { raw },
        ) ?: return@forEachIndexed
        val detail = when (label) {
            "在升温" -> "比上周更常出现"
            "在退潮" -> "比上周更少出现"
            else -> raw
        }
        rows += ReadingInsightDriftRow(label = label, value = value, detail = detail)
    }
    return capReadingInsightDriftRows(rows)
}

fun readingInsightWeekChangeLine(
    thisWeekCount: Int,
    lastWeekCount: Int,
    drift: String,
): String {
    val delta = if (lastWeekCount <= 0) {
        if (thisWeekCount > 0) "本周开始有阅读记录" else ""
    } else {
        val pct = (((thisWeekCount - lastWeekCount) * 100f) / lastWeekCount).toInt()
        when {
            pct > 0 -> "比上周多了 ${pct}%"
            pct < 0 -> "比上周少了 ${-pct}%"
            else -> "和上周读过篇数持平"
        }
    }
    return listOf(delta, drift.trim()).filter { it.isNotEmpty() }.joinToString("，")
}
