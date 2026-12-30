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

/** 一个周期要展示的全部现算结果，书房和习惯页共用。补一篇跟着未读列表走，另算。 */
data class ReadingInsightDerived(
    val period: ReadingInsightPeriod,
    val availablePeriods: List<ReadingInsightPeriod>,
    val metrics: ReadingInsightPeriodMetrics,
    val conclusion: String,
    val shareTopics: List<String>,
    val topicShares: List<ReadingInsightTopicShare>,
    val driftRows: List<ReadingInsightDriftRow>,
    val blindSpots: List<String>,
    /** 对照周期（上一段同长时间）的有效阅读指标。 */
    val contrastMetrics: ReadingInsightPeriodMetrics,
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

/** 请求的周期没有有效阅读时换成第一个有的；一个都没有就保持原样。习惯页切档位用。 */
fun resolveReadingInsightPeriod(
    facts: List<AiProfileReadingFactRecord>,
    requested: ReadingInsightPeriod,
    nowMs: Long,
): ReadingInsightPeriod {
    val available = readingInsightAvailablePeriods(facts, nowMs)
    return if (available.isEmpty() || requested in available) requested else available.first()
}

/**
 * 只算 [period] 这一个周期，不换周期。书房摘要卡固定传本周，习惯页先经 [resolveReadingInsightPeriod]。
 * 输入没变时直接返回上次那份结果。要遍历阅读事实，调用方须放在后台线程。
 */
fun deriveReadingInsight(
    period: ReadingInsightPeriod,
    facts: List<AiProfileReadingFactRecord>,
    profile: AiUserProfile?,
    snapshots: List<ReadingInsightSnapshot>,
    nowMs: Long,
    matchInputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): ReadingInsightDerived {
    // 两个页面交来的事实顺序不同；同票主题按出现先后排，先统一成从新到旧，名次和配色才一致。
    val windowFacts = readingInsightFactsInComputeWindow(facts, period, nowMs)
        .sortedByDescending { it.lastReadAtMillis }
    val snapshot = snapshots.firstOrNull { it.periodLabel == period.snapshotLabel }
    val (contrastStart, contrastEnd) = readingInsightContrastWindow(period, nowMs)
    return ReadingInsightComputeCache.getOrCompute(
        ReadingInsightComputeKey(
            period = period,
            availablePeriods = readingInsightAvailablePeriods(facts, nowMs),
            periodReads = readingInsightValidReadsInWindow(
                windowFacts,
                readingInsightPeriodStartMs(period, nowMs),
                readingInsightPeriodEndMs(period, nowMs),
            ),
            contrastReads = readingInsightValidReadsInWindow(windowFacts, contrastStart, contrastEnd),
            shareTopics = readingInsightShareTopics(snapshot, profile, windowFacts.map { it.title }),
            followTopics = qualifyReadingInsightPhrases(readingInsightFollowNeedles(profile)),
            generated = snapshot != null,
            hasFacts = facts.isNotEmpty(),
            matchInputs = matchInputs,
        ),
        ::computeReadingInsight,
    )
}

private fun computeReadingInsight(key: ReadingInsightComputeKey): ReadingInsightDerived {
    val metrics = if (key.generated) {
        readingInsightMetricsOfValidReads(key.periodReads)
    } else {
        ReadingInsightNotGeneratedMetrics
    }
    val contrast = readingInsightMetricsOfValidReads(key.contrastReads)
    val periodMatches = key.periodReads.map { fact ->
        matchReadingInsightFact(fact, key.shareTopics, key.followTopics, key.matchInputs)
    }
    val contrastMatches = key.contrastReads.map { fact ->
        matchReadingInsightFact(fact, key.shareTopics, key.followTopics, key.matchInputs)
    }
    val shares = readingInsightTopicSharesOfMatches(periodMatches, key.shareTopics)
    return ReadingInsightDerived(
        period = key.period,
        availablePeriods = key.availablePeriods,
        metrics = metrics,
        // 和旁边的「读过」「平均深度」同一次计算，不用生成画像时存下的旧结论。
        conclusion = readingInsightPeriodConclusion(
            period = key.period,
            readCount = metrics.readCount,
            averageDepth = metrics.averageDepth,
            previousReadCount = contrast.readCount,
            previousAverageDepth = contrast.averageDepth,
            topTopic = key.shareTopics.firstOrNull().orEmpty(),
        ),
        shareTopics = key.shareTopics,
        topicShares = shares,
        driftRows = readingInsightComputedDriftRows(
            thisShares = shares,
            previousShares = readingInsightTopicSharesOfMatches(contrastMatches, key.shareTopics),
        ),
        // 还没有任何阅读事实时谈不上盲点。
        blindSpots = if (key.hasFacts) {
            readingInsightBlindSpotsOfMatches(periodMatches, key.followTopics)
        } else {
            emptyList()
        },
        contrastMetrics = contrast,
    )
}

fun readingInsightTopicSharesOfMatches(
    matches: List<ReadingInsightFactMatch>,
    topics: List<String>,
): List<ReadingInsightTopicShare> {
    if (matches.isEmpty()) return emptyList()
    val assigned = linkedMapOf<String, Int>()
    topics.map { it.trim() }.filter { it.isNotEmpty() && it != "其它" && it != "其他" }.forEach { assigned[it] = 0 }
    matches.forEach { match ->
        val hit = match.shareName?.let { qualifyReadingInsightPhrase(it) }
        if (hit != null) assigned[hit] = (assigned[hit] ?: 0) + 1
    }
    return assigned.entries
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .take(ReadingInsightTopicShareMax)
        .map { (topic, count) ->
            ReadingInsightTopicShare(topic, ((count * 100f) / matches.size).toInt().coerceAtLeast(1))
        }
}

fun readingInsightBlindSpotsOfMatches(
    matches: List<ReadingInsightFactMatch>,
    followTopics: List<String>,
): List<String> {
    val hit = matches.flatMapTo(HashSet()) { it.followHits }
    return followTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct().mapNotNull { raw ->
        val topic = qualifyReadingInsightPhrase(raw) ?: return@mapNotNull null
        topic.takeUnless { hit.any { it.equals(topic, ignoreCase = true) } }
    }.take(ReadingInsightSignalCardMax)
}

/** 补一篇只从未收藏、还没读过的资讯里找。 */
fun readingInsightFillCandidateItems(
    cachedItems: List<FeedItem>,
    readLinks: Set<String>,
    favoriteLinks: Set<String>,
): List<FeedItem> = cachedItems.filter { item ->
    item.link !in readLinks && item.link !in favoriteLinks
}

/** 候选只过一遍：每篇按读完后会留下的标题和摘要匹配全部盲点，各盲点取最先对上的一篇。 */
fun readingInsightBlindSpotFillLinks(
    blindSpots: List<String>,
    candidates: List<FeedItem>,
    matchInputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): List<String?> {
    val needles = blindSpotNeedles(blindSpots)
    val firstByNeedle = HashMap<String, String>()
    for (item in candidates) {
        if (firstByNeedle.size == needles.size) break
        val fact = AiProfileReadingFactRecord(
            link = item.link,
            title = item.title.trim().take(80),
            peerMatchText = buildPeerMatchTextForReadingFact(item.title, item.description),
            lastReadAtMillis = 0L,
            totalDwellMs = 0L,
            wordCount = 0,
            engagementRatio = 0f,
        )
        matchReadingInsightFact(fact, needles, needles, matchInputs).followHits
            .forEach { needle -> firstByNeedle.putIfAbsent(needle, item.link) }
    }
    return blindSpots.map { spot -> readingInsightBlindSpotPhrase(spot)?.let(firstByNeedle::get) }
}

private fun readingInsightAvailablePeriods(
    facts: List<AiProfileReadingFactRecord>,
    nowMs: Long,
): List<ReadingInsightPeriod> =
    ReadingInsightPeriod.entries.filter { readingInsightPeriodHasValidReads(facts, it, nowMs) }

private fun cleanTopics(raw: List<String>): List<String> =
    raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
