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

internal val ReadingInsightNotGeneratedMetrics = ReadingInsightPeriodMetrics(
    readCount = 0,
    averageDepth = 0f,
    emptyLabel = "还没有这个周期的洞察",
)

fun readingInsightValidReadsInWindow(
    facts: List<AiProfileReadingFactRecord>,
    startMs: Long,
    endMs: Long,
): List<AiProfileReadingFactRecord> = facts.filter {
    it.lastReadAtMillis in startMs until endMs && it.totalDwellMs >= READING_FACT_MIN_DWELL_MS
}

internal fun readingInsightMetricsOfValidReads(
    inWindow: List<AiProfileReadingFactRecord>,
): ReadingInsightPeriodMetrics {
    val depth = if (inWindow.isEmpty()) 0f else inWindow.map { it.engagementRatio }.average().toFloat()
    return ReadingInsightPeriodMetrics(
        readCount = inWindow.size,
        averageDepth = depth,
        emptyLabel = null,
    )
}

/** 画像任务落周期快照时用；页面展示走 [deriveReadingInsight]。 */
fun readingInsightBlindSpots(
    facts: List<AiProfileReadingFactRecord>,
    followTopics: List<String>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    matchInputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): List<String> = readingInsightBlindSpotsOfMatches(
    matches = readingInsightValidReadsInWindow(
        facts,
        readingInsightPeriodStartMs(period, nowMs, zone),
        readingInsightPeriodEndMs(period, nowMs, zone),
    ).map { fact -> matchReadingInsightFact(fact, followTopics, followTopics, matchInputs) },
    followTopics = followTopics,
)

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

/** 当前周期加对照周期的回看窗口。更早的收藏事实继续存着，但不进这次现算。 */
fun readingInsightFactsInComputeWindow(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<AiProfileReadingFactRecord> {
    val periodStart = readingInsightPeriodStartMs(period, nowMs, zone)
    val periodEnd = readingInsightPeriodEndMs(period, nowMs, zone)
    val (contrastStart, contrastEnd) = readingInsightContrastWindow(period, nowMs)
    val start = minOf(periodStart, contrastStart)
    val end = maxOf(periodEnd, contrastEnd)
    return facts.filter { it.lastReadAtMillis in start until end }
}

/** 快照层要覆盖全部周期，回看近半年加对照，大约一年。 */
fun readingInsightFactsInMaxComputeWindow(
    facts: List<AiProfileReadingFactRecord>,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<AiProfileReadingFactRecord> = readingInsightFactsInComputeWindow(
    facts = facts,
    period = ReadingInsightPeriod.LAST_HALF_YEAR,
    nowMs = nowMs,
    zone = zone,
)

/** 旧快照若仍是「你关注了「主题」……」整句，收成主题本身；已经是主题就原样留下。 */
fun readingInsightBlindSpotPhrase(spot: String): String? {
    val quoted = QuotedTopic.find(spot)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    return qualifyReadingInsightPhrase(quoted.ifEmpty { spot })
}

/** 盲点就是主题本身。旧整句才从「」里取出主题；不再把套话拆开去配文章。 */
internal fun blindSpotNeedles(blindSpots: List<String>): List<String> =
    blindSpots.mapNotNull { readingInsightBlindSpotPhrase(it) }.distinct()

private val QuotedTopic = Regex("「([^」]+)」")
