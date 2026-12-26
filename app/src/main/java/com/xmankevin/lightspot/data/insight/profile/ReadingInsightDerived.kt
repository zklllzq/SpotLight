package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.model.FeedItem

/** 洞察快照里这个周期的名字；生成、习惯页和书房摘要卡共用。 */
val ReadingInsightPeriod.snapshotLabel: String
    get() = when (this) {
        ReadingInsightPeriod.THIS_WEEK -> "本周"
        ReadingInsightPeriod.LAST_WEEK -> "上周"
        ReadingInsightPeriod.LAST_30_DAYS -> "近 30 天"
        ReadingInsightPeriod.LAST_90_DAYS -> "近 90 天"
        ReadingInsightPeriod.LAST_HALF_YEAR -> "近半年"
    }

/** 习惯页一个周期要展示的全部现算结果。 */
data class ReadingInsightDerived(
    val period: ReadingInsightPeriod,
    val availablePeriods: List<ReadingInsightPeriod>,
    val metrics: ReadingInsightPeriodMetrics,
    val conclusion: String,
    val topicShares: List<ReadingInsightTopicShare>,
    val driftRows: List<ReadingInsightDriftRow>,
    val blindSpots: List<String>,
    /** 与 [blindSpots] 同序；没有可补的未读篇时为 null。 */
    val fillLinks: List<String?>,
)

/** 关注主题加关注标签，去空去重；盲点只按这一份判断。 */
fun readingInsightFollowNeedles(profile: AiUserProfile?): List<String> =
    cleanTopics(profile?.topFollowTopics.orEmpty() + profile?.topFollowTags.orEmpty())

/** 主题占比的候选主题：先快照关注主题，再画像关注主题和标签。快照短语还要排除旧版从标题硬切的半截；关注主题是用户自己的，不拿标题比对。 */
fun readingInsightShareTopics(
    snapshot: ReadingInsightSnapshot?,
    profile: AiUserProfile?,
    sourceTitles: List<String> = emptyList(),
): List<String> = cleanTopics(
    qualifyReadingInsightPhrases(snapshot?.focusTopics.orEmpty(), sourceTitles) +
        qualifyReadingInsightPhrases(readingInsightFollowNeedles(profile)),
)

/** 对照周期（上一段同长时间）的有效阅读指标。 */
fun readingInsightContrastMetrics(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
): ReadingInsightPeriodMetrics {
    val (start, end) = readingInsightContrastWindow(period, nowMs)
    return readingInsightMetricsInWindow(facts, start, end)
}

/** 有阅读事实就现算盲点；还没有事实时才用快照里存的。 */
fun readingInsightLiveBlindSpots(
    facts: List<AiProfileReadingFactRecord>,
    profile: AiUserProfile?,
    snapshot: ReadingInsightSnapshot?,
    period: ReadingInsightPeriod,
    nowMs: Long,
): List<String> = if (facts.isEmpty()) {
    snapshot?.blindSpots.orEmpty().mapNotNull { spot ->
        val quoted = QuotedInsightTopic.find(spot)?.groupValues?.getOrNull(1)
        if (quoted != null && qualifyReadingInsightPhrase(quoted) == null) null else spot
    }
} else {
    readingInsightBlindSpots(
        facts = facts,
        followTopics = qualifyReadingInsightPhrases(readingInsightFollowNeedles(profile)),
        period = period,
        nowMs = nowMs,
    )
}

/** 要遍历整份资讯缓存，调用方须放在后台线程。 */
fun deriveReadingInsight(
    requestedPeriod: ReadingInsightPeriod,
    facts: List<AiProfileReadingFactRecord>,
    profile: AiUserProfile?,
    snapshots: List<ReadingInsightSnapshot>,
    cachedItems: List<FeedItem>,
    readLinks: Set<String>,
    nowMs: Long,
): ReadingInsightDerived {
    val available = ReadingInsightPeriod.entries.filter { readingInsightPeriodHasValidReads(facts, it, nowMs) }
    val period = if (available.isEmpty() || requestedPeriod in available) requestedPeriod else available.first()
    val snapshot = snapshots.firstOrNull { it.periodLabel == period.snapshotLabel }
    val metrics = readingInsightPeriodMetrics(
        facts = facts,
        period = period,
        nowMs = nowMs,
        generated = snapshot != null,
    )
    val contrast = readingInsightContrastMetrics(facts, period, nowMs)
    val sourceTitles = facts.map { it.title }
    val shareTopics = readingInsightShareTopics(snapshot, profile, sourceTitles)
    val shares = readingInsightTopicShares(facts, shareTopics, period, nowMs)
    val (contrastStart, contrastEnd) = readingInsightContrastWindow(period, nowMs)
    val driftRows = if (facts.isEmpty()) {
        readingInsightDriftRows(snapshot?.driftTopics.orEmpty())
    } else {
        readingInsightComputedDriftRows(
            thisShares = shares,
            previousShares = readingInsightTopicSharesInWindow(facts, shareTopics, contrastStart, contrastEnd),
        )
    }
    val blindSpots = readingInsightLiveBlindSpots(facts, profile, snapshot, period, nowMs)
    // 和旁边的「读过」「平均深度」同一次计算，不用生成画像时存下的旧结论。
    val conclusion = readingInsightPeriodConclusion(
        period = period,
        readCount = metrics.readCount,
        averageDepth = metrics.averageDepth,
        previousReadCount = contrast.readCount,
        previousAverageDepth = contrast.averageDepth,
        topTopic = shareTopics.firstOrNull().orEmpty(),
    )
    return ReadingInsightDerived(
        period = period,
        availablePeriods = available,
        metrics = metrics,
        conclusion = conclusion,
        topicShares = shares,
        driftRows = driftRows,
        blindSpots = blindSpots,
        fillLinks = blindSpotFillLinks(blindSpots, cachedItems, readLinks),
    )
}

private fun blindSpotFillLinks(
    blindSpots: List<String>,
    cachedItems: List<FeedItem>,
    readLinks: Set<String>,
): List<String?> {
    if (blindSpots.isEmpty()) return emptyList()
    val unread = cachedItems.filter { it.link !in readLinks }
    val unreadLinks = unread.map { it.link }
    val titles = unread.associate { it.link to it.title }
    val descriptions = unread.associate { it.link to it.description }
    return blindSpots.map { spot ->
        pickUnreadBlindSpotArticle(
            unreadLinks = unreadLinks,
            readLinks = readLinks,
            blindSpots = listOf(spot),
            titlesByLink = titles,
            descriptionsByLink = descriptions,
        )
    }
}

private fun cleanTopics(raw: List<String>): List<String> =
    raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

private val QuotedInsightTopic = Regex("「([^」]+)」")
