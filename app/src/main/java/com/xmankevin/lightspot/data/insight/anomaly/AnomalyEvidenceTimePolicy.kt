package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import java.time.LocalDate

/**
 * 异常组证据卡落盘口径（抽日期 / 外部标题去署名 / 升级刷新）。
 *
 * 搜索服务的结构化发布时间优先；缺失时 URL 路径带日优先于搜索 snippet。
 * URL 只有年月时只给 `yyyy-MM`，不补日；snippet 里同年月（或未写年月）的精确日期优先。
 * 升级后 [refreshAnomalyEvidenceTimes] 把落盘旧标签按本口径重写一遍（不联网）。
 */
internal const val EVIDENCE_TIME_PARSE_REV = 4

/** 升 rev 时递增，[AnomalyWebEnricher] 见变化后清 LRU。 */
@Volatile
internal var evidenceTimeParseLruEpoch: Int = 0

internal fun bumpEvidenceTimeParseLruEpoch() {
    evidenceTimeParseLruEpoch++
}

private val URL_DAY = Regex("""(?:^|[/_-])(20\d{2})[-/]?(\d{2})[-/]?(\d{2})(?=[/_.-]|$)""")
private val URL_DATE = Regex("""(?:^|/)(20\d{2})[-/](\d{1,2})(?:[-/](\d{1,2}))?(?=[/_.-]|$)""")
private val DATE_REGEXES: List<Regex> = listOf(
    Regex("""(?<!\d)\d{4}[-/.]\d{1,2}[-/.]\d{1,2}(?!\d)"""),
    Regex("""(?<!\d)\d{4}\s*年\s*\d{1,2}\s*月(?:\s*\d{1,2}\s*日)?"""),
    Regex("""(?<!\d)\d{1,2}\s*月\s*\d{1,2}\s*日"""),
    Regex("""(?:昨日|今日|今天|昨天|前天|刚刚|[0-9]{1,2}\s*小时前|[0-9]{1,2}\s*分钟前)"""),
)

private val MONTH_ONLY_LABEL = Regex("""^(\d{4})(?:-(\d{1,2})|\s*年\s*(\d{1,2})\s*月)$""")
private val LABEL_YEAR_MONTH = Regex("""^(\d{4})\s*[-/.年]\s*(\d{1,2})""")
private val LABEL_MONTH = Regex("""^(\d{1,2})\s*月""")

/** 从网页 URL 路径抽日期：带日为 `yyyy-MM-dd`，只有年月为 `yyyy-MM`。 */
internal fun extractEvidenceUrlDate(url: String): String? {
    val path = url.trim().substringBefore('?').substringBefore('#').let {
        if ("://" in it) it.substringAfter("://").substringAfter('/', "") else it
    }
    // 八位数字串可能是文章编号而非日期：不合法就继续试后面的写法。
    return (URL_DAY.findAll(path) + URL_DATE.findAll(path)).firstNotNullOfOrNull(::urlDate)
}

private fun urlDate(match: MatchResult): String? {
    val (year, month, day) = match.destructured
    if (month.toInt() !in 1..12) return null
    if (day.isEmpty()) return "$year-${month.padStart(2, '0')}"
    return runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()).toString() }.getOrNull()
}

/** 只精确到月的标签（`yyyy-MM` / `yyyy年M月`）→ (年, 月)；否则 null。 */
internal fun evidenceMonthOnly(label: String): Pair<Int, Int>? {
    val match = MONTH_ONLY_LABEL.matchEntire(label.trim()) ?: return null
    val month = match.groupValues[2].ifEmpty { match.groupValues[3] }.toIntOrNull() ?: return null
    if (month !in 1..12) return null
    return match.groupValues[1].toInt() to month
}

/** API 返回带时区的 RFC 3339。旧快照重新合并时也不能被 URL 上的日降为零点。 */
internal fun String.isEvidenceTimestamp(): Boolean =
    getOrNull(10) == 'T' && parsePubDateForLabel(this) > 0L

internal fun WebSearchResult.evidenceDate(): String? =
    publishedAt?.takeIf { it.isEvidenceTimestamp() }
        ?: extractEvidenceTimelineDate(shortSnippet, url, snippet)

/**
 * 合并 URL 日期与 snippet 日期：URL 带日取 URL；URL 只有年月时，
 * snippet 精确到日且与 URL 同年月（或 snippet 没写年月）取 snippet，否则取 URL 年月。
 */
internal fun mergeEvidenceDate(urlDate: String?, snippetDate: String?): String? {
    val snippet = snippetDate?.trim()?.takeIf { it.isNotEmpty() }
    if (snippet != null && snippet.isEvidenceTimestamp()) return snippet
    val urlMonth = urlDate?.let(::evidenceMonthOnly) ?: return urlDate ?: snippet
    if (snippet == null || evidenceMonthOnly(snippet) != null) return urlDate
    val sameMonth = LABEL_YEAR_MONTH.find(snippet)?.let { ym ->
        ym.groupValues[1].toInt() == urlMonth.first && ym.groupValues[2].toInt() == urlMonth.second
    } ?: LABEL_MONTH.find(snippet)?.let { m -> m.groupValues[1].toInt() == urlMonth.second } ?: true
    return if (sameMonth) snippet else urlDate
}

/** 抽证据时间标签：URL 日期与 snippet 正则结果按 [mergeEvidenceDate] 合并。 */
internal fun extractEvidenceTimelineDate(snippet: String, url: String, summary: String = ""): String? {
    fun extract(text: String): String? = if (text.isBlank()) null else
        DATE_REGEXES.firstNotNullOfOrNull { regex -> regex.find(text)?.value }
    return mergeEvidenceDate(extractEvidenceUrlDate(url), extract(snippet) ?: extract(summary))
}

/**
 * 按新口径刷新单条异常提醒上的证据时间和外部标题（不联网、不改本地资讯的标题与 cachedArticlePubDate）。
 */
internal fun refreshAnomalyEvidenceTimes(alert: AnomalyAlert): AnomalyAlert {
    val storedTimeline = alert.timeline.orEmpty()
    val storedSources = alert.evidenceSources.orEmpty()
    if (storedTimeline.isEmpty() && storedSources.isEmpty()) return alert
    val oldTimeline = storedTimeline.map { point ->
        if (point.cachedArticleLink.isNotBlank()) point
        else point.copy(summary = AnomalyEvidenceTextPolicy.withoutBylineTail(point.summary))
    }
    val oldSources = storedSources.map { source ->
        if (source.cachedArticleLink.isNotBlank()) source
        else source.copy(title = AnomalyEvidenceTextPolicy.withoutBylineTail(source.title))
    }

    val refreshedTimeline = oldTimeline.map { point ->
        val fromUrl = extractEvidenceUrlDate(point.url)
        val current = point.dateOrRelTime.trim()
        // rev 1 把只有年月的 URL 补成当月 1 日写进了落盘
        val stored = if (fromUrl != null && current == "$fromUrl-01") null else current
        val next = mergeEvidenceDate(fromUrl, stored)
        if (next.isNullOrBlank() || next == current) point else point.copy(dateOrRelTime = next)
    }

    val timelineUrls = refreshedTimeline.map { evidenceLinkKey(it.url) }.filter { it.isNotEmpty() }.toHashSet()
    val timelineTitles = refreshedTimeline.map { it.summary.trim() }.filter { it.isNotEmpty() }.toHashSet()
    val extras = ArrayList<AnomalyAlert.TimelinePoint>()
    for (source in oldSources) {
        val url = source.url.trim()
        if (url.isEmpty()) continue
        val key = evidenceLinkKey(url)
        if (key.isNotEmpty() && key in timelineUrls) continue
        val title = source.title.trim()
        if (title.isEmpty() || title in timelineTitles) continue
        if (refreshedTimeline.size + extras.size >= AnomalyEvidenceTimelineCap) break
        val date = mergeEvidenceDate(extractEvidenceUrlDate(url), source.dateOrRelTime) ?: continue
        if (key.isNotEmpty()) timelineUrls.add(key)
        timelineTitles.add(title)
        extras += AnomalyAlert.TimelinePoint(
            dateOrRelTime = date,
            summary = title,
            sourceHost = source.host.trim(),
            url = url,
            cachedArticleLink = source.cachedArticleLink,
            cachedArticleSource = source.cachedArticleSource,
            cachedArticlePubDate = source.cachedArticlePubDate,
        )
    }

    val mergedTimeline = if (extras.isEmpty()) refreshedTimeline else refreshedTimeline + extras
    if (mergedTimeline == storedTimeline && oldSources == storedSources) return alert
    return alert.copy(
        timeline = mergedTimeline.takeIf { it.isNotEmpty() },
        evidenceSources = oldSources.takeIf { it.isNotEmpty() },
    )
}

internal fun refreshAnomalyEvidenceTimesList(alerts: List<AnomalyAlert>): List<AnomalyAlert> =
    alerts.map(::refreshAnomalyEvidenceTimes)
