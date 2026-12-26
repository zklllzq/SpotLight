package com.xmankevin.lightspot.data.insight.profile

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class ReadingInsightPeriod {
    THIS_WEEK,
    LAST_WEEK,
    LAST_30_DAYS,
    LAST_90_DAYS,
    LAST_HALF_YEAR,
}

data class ReadingInsightPeriodMetrics(
    val readCount: Int,
    val averageDepth: Float,
    val emptyLabel: String?,
)

fun readingInsightPeriodStartMs(
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    return when (period) {
        ReadingInsightPeriod.THIS_WEEK ->
            now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .atStartOfDay(zone).toInstant().toEpochMilli()
        ReadingInsightPeriod.LAST_WEEK ->
            now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .minusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()
        ReadingInsightPeriod.LAST_30_DAYS -> nowMs - 30L * 24L * 60L * 60L * 1000L
        ReadingInsightPeriod.LAST_90_DAYS -> nowMs - 90L * 24L * 60L * 60L * 1000L
        ReadingInsightPeriod.LAST_HALF_YEAR -> nowMs - 182L * 24L * 60L * 60L * 1000L
    }
}

fun readingInsightPeriodEndMs(
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long = when (period) {
    ReadingInsightPeriod.LAST_WEEK -> readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, nowMs, zone)
    ReadingInsightPeriod.THIS_WEEK,
    ReadingInsightPeriod.LAST_30_DAYS,
    ReadingInsightPeriod.LAST_90_DAYS,
    ReadingInsightPeriod.LAST_HALF_YEAR,
    -> nowMs + 1L
}

fun readingInsightPeriodMetrics(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    generated: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
): ReadingInsightPeriodMetrics {
    if (!generated) {
        return ReadingInsightPeriodMetrics(
            readCount = 0,
            averageDepth = 0f,
            emptyLabel = "还没有这个周期的洞察",
        )
    }
    return readingInsightMetricsInWindow(
        facts = facts,
        startMs = readingInsightPeriodStartMs(period, nowMs, zone),
        endMs = readingInsightPeriodEndMs(period, nowMs, zone),
    )
}

internal fun readingInsightMetricsInWindow(
    facts: List<AiProfileReadingFactRecord>,
    startMs: Long,
    endMs: Long,
): ReadingInsightPeriodMetrics {
    val inWindow = facts.filter {
        it.lastReadAtMillis in startMs until endMs && it.totalDwellMs >= READING_FACT_MIN_DWELL_MS
    }
    val depth = if (inWindow.isEmpty()) 0f else inWindow.map { it.engagementRatio }.average().toFloat()
    return ReadingInsightPeriodMetrics(
        readCount = inWindow.size,
        averageDepth = depth,
        emptyLabel = null,
    )
}

fun readingInsightBlindSpots(
    facts: List<AiProfileReadingFactRecord>,
    followTopics: List<String>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<String> {
    val start = readingInsightPeriodStartMs(period, nowMs, zone)
    val end = readingInsightPeriodEndMs(period, nowMs, zone)
    val inPeriod = facts.filter {
        it.lastReadAtMillis in start until end && it.totalDwellMs >= READING_FACT_MIN_DWELL_MS
    }
    return followTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct().mapNotNull { raw ->
        val topic = qualifyReadingInsightPhrase(raw) ?: return@mapNotNull null
        val needle = topic.lowercase()
        val hits = inPeriod.count { fact ->
            fact.title.lowercase().contains(needle) ||
                fact.peerMatchText.lowercase().contains(needle) ||
                fact.source.lowercase().contains(needle)
        }
        if (hits > 0) {
            null
        } else {
            "你关注了「$topic」，这个周期读了 ${inPeriod.size} 篇，没有一篇对得上"
        }
    }.take(3)
}

fun readingInsightPeriodHasValidReads(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    val start = readingInsightPeriodStartMs(period, nowMs, zone)
    val end = readingInsightPeriodEndMs(period, nowMs, zone)
    return facts.any { it.lastReadAtMillis in start until end && it.totalDwellMs >= READING_FACT_MIN_DWELL_MS }
}

fun pickUnreadBlindSpotArticle(
    unreadLinks: List<String>,
    readLinks: Set<String>,
    blindSpots: List<String>,
    titlesByLink: Map<String, String>,
    descriptionsByLink: Map<String, String> = emptyMap(),
): String? {
    val needles = blindSpotNeedles(blindSpots)
    if (needles.isEmpty()) return null
    return unreadLinks.firstOrNull { link ->
        if (link in readLinks) return@firstOrNull false
        val haystack = titlesByLink[link].orEmpty() + descriptionsByLink[link].orEmpty()
        needles.any { needle -> haystack.contains(needle, ignoreCase = true) }
    }
}

/** 盲点句里用「」点名了主题就只按主题找；没点名的旧文案才拆词，避免「你关注」这类套话配到无关文章。 */
internal fun blindSpotNeedles(blindSpots: List<String>): List<String> =
    blindSpots.map { it.trim() }.filter { it.isNotEmpty() }.flatMap { text ->
        val quoted = QuotedTopic.findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
        quoted.ifEmpty {
            val parts = text.split('，', ',', '、', '。', '；', ';', '：', ':', ' ', '的', '了', '与', '和')
                .map { it.trim() }
            (listOf(text) + parts).filter { it.length >= 2 }
        }
    }.distinct()

private val QuotedTopic = Regex("「([^」]+)」")
