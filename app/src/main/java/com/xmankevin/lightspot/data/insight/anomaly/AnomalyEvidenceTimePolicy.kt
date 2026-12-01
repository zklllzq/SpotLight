package com.xmankevin.lightspot.data.insight.anomaly

/**
 * 异常组证据卡发布时间口径（抽日期 / 升级刷新）。
 *
 * URL 路径带日时优先于搜索 snippet，避免正文里的历史年份盖住链接上的真实发稿日。
 * URL 只有年月时只给 `yyyy-MM`，不补日；snippet 里同年月（或未写年月）的精确日期优先。
 * 升级后 [refreshAnomalyEvidenceTimes] 把落盘旧标签按本口径重写一遍（不联网）。
 */
internal const val EVIDENCE_TIME_PARSE_REV = 2

/** 升 rev 时递增，[AnomalyWebEnricher] 见变化后清 LRU。 */
@Volatile
internal var evidenceTimeParseLruEpoch: Int = 0

internal fun bumpEvidenceTimeParseLruEpoch() {
    evidenceTimeParseLruEpoch++
}

private val URL_DATE = Regex("""/(20\d{2})[-/](\d{1,2})(?:[-/](\d{1,2}))?(?:/|\?|$)""")
private val DATE_REGEXES: List<Regex> = listOf(
    Regex("""\b\d{4}[-/.]\d{1,2}[-/.]\d{1,2}\b"""),
    Regex("""\b\d{4}\s*年\s*\d{1,2}\s*月(?:\s*\d{1,2}\s*日)?"""),
    Regex("""\b\d{1,2}\s*月\s*\d{1,2}\s*日"""),
    Regex("""(?:昨日|今日|今天|昨天|前天|刚刚|[0-9]{1,2}\s*小时前|[0-9]{1,2}\s*分钟前)"""),
)

private val MONTH_ONLY_LABEL = Regex("""^(\d{4})(?:-(\d{1,2})|\s*年\s*(\d{1,2})\s*月)$""")
private val LABEL_YEAR_MONTH = Regex("""^(\d{4})\s*[-/.年]\s*(\d{1,2})""")
private val LABEL_MONTH = Regex("""^(\d{1,2})\s*月""")

/** 从网页 URL 路径抽日期：带日为 `yyyy-MM-dd`，只有年月为 `yyyy-MM`。 */
internal fun extractEvidenceUrlDate(url: String): String? {
    val match = URL_DATE.find(url.trim()) ?: return null
    val year = match.groupValues[1]
    val month = match.groupValues[2].padStart(2, '0')
    val dayRaw = match.groupValues[3]
    return if (dayRaw.isNotEmpty()) "$year-$month-${dayRaw.padStart(2, '0')}" else "$year-$month"
}

/** 只精确到月的标签（`yyyy-MM` / `yyyy年M月`）→ (年, 月)；否则 null。 */
internal fun evidenceMonthOnly(label: String): Pair<Int, Int>? {
    val match = MONTH_ONLY_LABEL.matchEntire(label.trim()) ?: return null
    val month = match.groupValues[2].ifEmpty { match.groupValues[3] }.toIntOrNull() ?: return null
    return match.groupValues[1].toInt() to month
}

/**
 * 合并 URL 日期与 snippet 日期：URL 带日取 URL；URL 只有年月时，
 * snippet 精确到日且与 URL 同年月（或 snippet 没写年月）取 snippet，否则取 URL 年月。
 */
internal fun mergeEvidenceDate(urlDate: String?, snippetDate: String?): String? {
    val snippet = snippetDate?.trim()?.takeIf { it.isNotEmpty() }
    val urlMonth = urlDate?.let(::evidenceMonthOnly) ?: return urlDate ?: snippet
    if (snippet == null || evidenceMonthOnly(snippet) != null) return urlDate
    val sameMonth = LABEL_YEAR_MONTH.find(snippet)?.let { ym ->
        ym.groupValues[1].toInt() == urlMonth.first && ym.groupValues[2].toInt() == urlMonth.second
    } ?: LABEL_MONTH.find(snippet)?.let { m -> m.groupValues[1].toInt() == urlMonth.second } ?: true
    return if (sameMonth) snippet else urlDate
}

/** 抽证据时间标签：URL 日期与 snippet 正则结果按 [mergeEvidenceDate] 合并。 */
internal fun extractEvidenceTimelineDate(snippet: String, url: String): String? {
    val text = snippet.trim()
    val fromSnippet = if (text.isEmpty()) null else DATE_REGEXES.firstNotNullOfOrNull { regex -> regex.find(text)?.value }
    return mergeEvidenceDate(extractEvidenceUrlDate(url), fromSnippet)
}

/**
 * 按新口径刷新单条异常提醒上的证据时间（不联网、不改 cachedArticlePubDate）。
 */
internal fun refreshAnomalyEvidenceTimes(alert: AnomalyAlert): AnomalyAlert {
    val oldTimeline = alert.timeline.orEmpty()
    val oldSources = alert.evidenceSources.orEmpty()
    if (oldTimeline.isEmpty() && oldSources.isEmpty()) return alert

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
        val date = extractEvidenceUrlDate(url) ?: continue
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
    val timelineChanged = mergedTimeline != oldTimeline
    if (!timelineChanged) return alert
    return alert.copy(timeline = mergedTimeline.takeIf { it.isNotEmpty() })
}

internal fun refreshAnomalyEvidenceTimesList(alerts: List<AnomalyAlert>): List<AnomalyAlert> =
    alerts.map(::refreshAnomalyEvidenceTimes)
