package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.model.FeedItem

/** 单测里只关心其中一步时的短写法，全部落到正式的匹配和现算函数上，不另写判断。 */

internal fun matchReadingInsightShareName(
    fact: AiProfileReadingFactRecord,
    followNames: List<String>,
    inputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): String? = matchReadingInsightFact(fact, followNames, followNames, inputs).shareName

internal fun readingInsightTopicShares(
    facts: List<AiProfileReadingFactRecord>,
    topics: List<String>,
    period: ReadingInsightPeriod,
    nowMs: Long,
): List<ReadingInsightTopicShare> = readingInsightTopicSharesOfMatches(
    readingInsightValidReadsInWindow(
        facts,
        readingInsightPeriodStartMs(period, nowMs),
        readingInsightPeriodEndMs(period, nowMs),
    ).map { matchReadingInsightFact(it, topics, topics) },
    topics,
)

internal fun readingInsightPeriodMetrics(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
    generated: Boolean = true,
): ReadingInsightPeriodMetrics = if (!generated) {
    ReadingInsightNotGeneratedMetrics
} else {
    readingInsightMetricsOfValidReads(
        readingInsightValidReadsInWindow(
            facts,
            readingInsightPeriodStartMs(period, nowMs),
            readingInsightPeriodEndMs(period, nowMs),
        ),
    )
}

internal fun readingInsightContrastMetrics(
    facts: List<AiProfileReadingFactRecord>,
    period: ReadingInsightPeriod,
    nowMs: Long,
): ReadingInsightPeriodMetrics {
    val (start, end) = readingInsightContrastWindow(period, nowMs)
    return readingInsightMetricsOfValidReads(readingInsightValidReadsInWindow(facts, start, end))
}

/** 习惯页的走法：请求的周期没有阅读就换到第一个有的。 */
internal fun deriveForHabitPage(
    requestedPeriod: ReadingInsightPeriod,
    facts: List<AiProfileReadingFactRecord>,
    profile: AiUserProfile?,
    snapshots: List<ReadingInsightSnapshot>,
    nowMs: Long,
): ReadingInsightDerived = deriveReadingInsight(
    period = resolveReadingInsightPeriod(facts, requestedPeriod, nowMs),
    facts = facts,
    profile = profile,
    snapshots = snapshots,
    nowMs = nowMs,
)

internal fun pickUnreadBlindSpotArticle(
    unreadLinks: List<String>,
    readLinks: Set<String>,
    blindSpots: List<String>,
    titlesByLink: Map<String, String>,
    descriptionsByLink: Map<String, String> = emptyMap(),
    matchInputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): String? = readingInsightBlindSpotFillLinks(
    blindSpots = blindSpots,
    candidates = readingInsightFillCandidateItems(
        cachedItems = unreadLinks.map { link ->
            FeedItem(
                title = titlesByLink[link].orEmpty(),
                link = link,
                description = descriptionsByLink[link].orEmpty(),
                pubDate = "",
                source = "",
            )
        },
        readLinks = readLinks,
        favoriteLinks = matchInputs.favoriteLinks,
    ),
    matchInputs = matchInputs,
).firstOrNull { it != null }

internal fun computeReadingInsightFollowCentroids(
    followTags: List<String>,
    followTopics: List<String>,
    tagToTopic: Map<String, String>,
    favoriteTagsByLink: Map<String, List<String>>,
    articleVectorsByLink: Map<String, FloatArray>,
): Map<String, FloatArray> = ReadingInsightCentroidLedgerStore().replaceAll(
    followTags = followTags,
    followTopics = followTopics,
    tagToTopic = tagToTopic,
    favoriteTagsByLink = favoriteTagsByLink,
    articleVectorsByLink = articleVectorsByLink,
)
