package com.xmankevin.lightspot.data.insight.anomaly

import java.text.Normalizer

internal const val AnomalyEvidenceSourceCap = 10
internal const val AnomalyEvidenceTimelineCap = 20

internal data class AnomalyWebEvidenceMerge(
    val sources: List<AnomalyAlert.EvidenceSource>,
    val timeline: List<AnomalyAlert.TimelinePoint>,
)

/**
 * 保留旧报道，只允许同一网址补足时间。新结果里信息基本一致的，先用本地缓存，再用大陆更好访问的权威来源。
 * 时间点超过 [AnomalyEvidenceTimelineCap] 时删最旧的。来源最多 [AnomalyEvidenceSourceCap] 条。
 */
internal fun mergeAnomalyWebEvidence(
    previousSources: List<AnomalyAlert.EvidenceSource>,
    previousTimeline: List<AnomalyAlert.TimelinePoint>,
    freshSources: List<AnomalyAlert.EvidenceSource>,
    freshTimeline: List<AnomalyAlert.TimelinePoint>,
    localSources: List<AnomalyAlert.EvidenceSource>,
    nowMillis: Long,
): AnomalyWebEvidenceMerge {
    val sources = pickEvidenceSources(previousSources + freshSources, localSources)
    val timeline = trimOldestTimeline(
        appendFreshTimeline(previousTimeline, freshTimeline, localSources),
        AnomalyEvidenceTimelineCap,
        nowMillis,
    )
    return AnomalyWebEvidenceMerge(sources, timeline)
}

internal fun anomalyEvidenceSameStory(left: String, right: String): Boolean {
    val a = normalizeStory(left)
    val b = normalizeStory(right)
    if (a.length < 4 || b.length < 4) return false
    if (a == b) return true
    val short = minOf(a.length, b.length)
    val long = maxOf(a.length, b.length)
    return short >= 8 && long <= short * 2 && (a.contains(b) || b.contains(a))
}

private fun pickEvidenceSources(
    pool: List<AnomalyAlert.EvidenceSource>,
    localSources: List<AnomalyAlert.EvidenceSource>,
): List<AnomalyAlert.EvidenceSource> {
    val clusters = ArrayList<MutableList<AnomalyAlert.EvidenceSource>>()
    for (source in pool) {
        if (source.title.isBlank() || source.url.isBlank()) continue
        val cluster = clusters.firstOrNull { group ->
            group.any { sameEvidence(it, source) }
        }
        if (cluster == null) clusters += mutableListOf(source) else cluster += source
    }
    val localKeys = localSources.map { evidenceLinkKey(it.url) }.filter { it.isNotEmpty() }.toSet()
    val winners = clusters.map { group ->
        val localHit = localSources.firstOrNull { candidate ->
            group.any { sameEvidence(it, candidate) }
        }
        val winner = localHit ?: group.maxBy { anomalySourceRank(it.host, it.url, localKeys) }
        val dated = group.firstOrNull { it.url == winner.url && it.dateOrRelTime.isEvidenceTimestamp() }
            ?: group.firstOrNull { it.url == winner.url && it.dateOrRelTime.isNotBlank() }
        if (dated == null || winner.cachedArticleLink.isNotBlank()) winner
        else winner.copy(dateOrRelTime = dated.dateOrRelTime)
    }
    return winners
        .sortedByDescending { anomalySourceRank(it.host, it.url, localKeys) }
        .take(AnomalyEvidenceSourceCap)
}

private fun appendFreshTimeline(
    previous: List<AnomalyAlert.TimelinePoint>,
    fresh: List<AnomalyAlert.TimelinePoint>,
    localSources: List<AnomalyAlert.EvidenceSource>,
): List<AnomalyAlert.TimelinePoint> {
    val kept = ArrayList(previous)
    for (point in fresh) {
        if (point.summary.isBlank()) continue
        val duplicate = kept.indexOfFirst { sameTimeline(it, point) }
        if (duplicate >= 0) {
            val old = kept[duplicate]
            if (old.url.isNotBlank() && old.url == point.url && old.cachedArticleLink.isBlank() &&
                !old.dateOrRelTime.isEvidenceTimestamp() && point.dateOrRelTime.isEvidenceTimestamp()
            ) {
                kept[duplicate] = old.copy(dateOrRelTime = point.dateOrRelTime)
            }
            continue
        }
        val localHit = localSources.firstOrNull { candidate ->
            anomalyEvidenceSameStory(candidate.title, point.summary) || sameUrl(candidate.url, point.url)
        }
        val adopted = if (localHit == null) {
            point
        } else {
            point.copy(
                url = localHit.url,
                sourceHost = localHit.host.ifBlank { point.sourceHost },
                cachedArticleLink = localHit.cachedArticleLink,
                cachedArticleSource = localHit.cachedArticleSource,
                cachedArticlePubDate = localHit.cachedArticlePubDate,
            )
        }
        if (kept.any { sameTimeline(it, adopted) }) continue
        kept += adopted
    }
    return kept
}

private fun trimOldestTimeline(
    points: List<AnomalyAlert.TimelinePoint>,
    max: Int,
    nowMillis: Long,
): List<AnomalyAlert.TimelinePoint> {
    if (points.size <= max) return points
    val oldestFirst = points.mapIndexed { index, point ->
        Triple(evidenceTimeMillis(point.dateOrRelTime, nowMillis) ?: Long.MIN_VALUE, index, point)
    }.sortedWith(compareBy({ it.first }, { it.second }))
    val drop = oldestFirst.take(points.size - max).map { it.second }.toSet()
    return points.filterIndexed { index, _ -> index !in drop }
}

private fun sameEvidence(
    left: AnomalyAlert.EvidenceSource,
    right: AnomalyAlert.EvidenceSource,
): Boolean = sameUrl(left.url, right.url) || anomalyEvidenceSameStory(left.title, right.title)

private fun sameTimeline(
    left: AnomalyAlert.TimelinePoint,
    right: AnomalyAlert.TimelinePoint,
): Boolean = sameUrl(left.url, right.url) || anomalyEvidenceSameStory(left.summary, right.summary)

private fun sameUrl(left: String, right: String): Boolean {
    val a = evidenceLinkKey(left)
    val b = evidenceLinkKey(right)
    return a.isNotEmpty() && a == b
}

private fun anomalySourceRank(host: String, url: String, localKeys: Set<String>): Int {
    val key = evidenceLinkKey(url)
    if (key.isNotEmpty() && key in localKeys) return 1_000_000
    val trust = AnomalyAuthoritativeHosts.resolveTrustScore(host)
    return mainlandAccess(host) * 10 + trust
}

private fun mainlandAccess(host: String): Int {
    val normalized = host.lowercase()
    return when {
        normalized == "gov.cn" || normalized.endsWith(".gov.cn") -> 50
        normalized.endsWith("xinhuanet.com") ||
            normalized.endsWith("people.com.cn") ||
            normalized.endsWith("cctv.com") -> 48
        normalized.endsWith("thepaper.cn") ||
            normalized.endsWith("caixin.com") ||
            normalized.endsWith("36kr.com") -> 40
        normalized.endsWith("sixthtone.com") -> 24
        normalized.endsWith("reuters.com") || normalized.endsWith("apnews.com") -> 20
        normalized.endsWith("bbc.com") ||
            normalized.endsWith("bbc.co.uk") ||
            normalized.endsWith("nytimes.com") ||
            normalized.endsWith("ft.com") ||
            normalized.endsWith("bloomberg.com") ||
            normalized.endsWith("wsj.com") ||
            normalized.endsWith("economist.com") -> 8
        else -> 12
    }
}

private fun normalizeStory(raw: String): String {
    val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
    val out = StringBuilder(normalized.length)
    for (ch in normalized) {
        if (ch.isLetterOrDigit()) out.append(ch)
    }
    return out.toString()
}
