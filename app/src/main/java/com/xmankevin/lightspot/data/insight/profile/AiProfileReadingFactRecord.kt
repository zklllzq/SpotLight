package com.xmankevin.lightspot.data.insight.profile
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore

import kotlinx.serialization.Serializable
@Serializable
enum class InboxTriageLabelAtRead {
    NOW,
    LATER,
    SKIP,
    UNKNOWN,
}

@Serializable
data class AiProfileReadingFactRecord(
    val link: String,
    val title: String,
    val source: String = "",
    /** 关页快照：title+description 截断，供速览实体重合匹配。 */
    val peerMatchText: String = "",
    val lastReadAtMillis: Long,
    val totalDwellMs: Long,
    val wordCount: Int,
    val engagementRatio: Float,
    val heapId: String = "",
    val heapTitle: String = "",
    /** 所在组被并进 [heapId] 之前的原组编号；没有合并时为空。 */
    val mergedFromHeapId: String = "",
)

/** 速览「近期阅读」窗口（3 天），与 ReadLinks 数值对齐、命名独立。 */
const val READING_FACT_INSIGHT_RECENT_MS = 3 * 24 * 60 * 60 * 1000L

/** 有效阅读最低累计 dwell（ms）。 */
const val READING_FACT_MIN_DWELL_MS = 3_000L

/** 洞察计算用的未收藏阅读事实保留 1 年。已读名单和其它缓存仍按 7 天。 */
const val READING_FACT_INSIGHT_RETENTION_MS = 365L * 24L * 60L * 60L * 1000L

/** 画像总结和分流提示词只看这个窗口内的阅读事实，与已读名单同为 7 天。 */
const val READING_FACT_PROMPT_WINDOW_MS = ReadLinksDataStore.READ_LINK_RETENTION_MS

/** 阅读事实增量刷新触发门槛：距上次画像生成后累计新事实达到该数才 enqueue（其余由每日分流前兜底同步）。 */
const val READING_FACTS_REFRESH_MIN_NEW_FACTS = 3

/** 预估阅读速度（字/分钟），用于 engagementRatio。1.4.9.07 起按扫新闻 500 字。 */
const val READING_FACT_ESTIMATED_WPM = 500

fun computeReadingEngagementRatio(totalDwellMs: Long, wordCount: Int): Float {
    if (wordCount <= 0 || totalDwellMs <= 0L) return 0f
    val estimatedReadMs = (wordCount.toFloat() / READING_FACT_ESTIMATED_WPM) * 60_000f
    if (estimatedReadMs <= 0f) return 0f
    return (totalDwellMs.toFloat() / estimatedReadMs).coerceIn(0f, 1f)
}

fun recomputeReadingFactEngagement(fact: AiProfileReadingFactRecord): AiProfileReadingFactRecord =
    fact.copy(
        engagementRatio = computeReadingEngagementRatio(fact.totalDwellMs, fact.wordCount),
    )

fun recomputeReadingFactsEngagement(
    facts: List<AiProfileReadingFactRecord>,
): List<AiProfileReadingFactRecord> = facts.map(::recomputeReadingFactEngagement)

fun readingFactEngagementMatchesCurrentSpeed(fact: AiProfileReadingFactRecord): Boolean {
    val expected = computeReadingEngagementRatio(fact.totalDwellMs, fact.wordCount)
    return kotlin.math.abs(fact.engagementRatio - expected) < 0.0001f
}

fun readingFactsNeedDepthRecompute(facts: List<AiProfileReadingFactRecord>): Boolean =
    facts.any { !readingFactEngagementMatchesCurrentSpeed(it) }

fun buildPeerMatchTextForReadingFact(title: String, description: String?): String {
    var s = "${title.trim()}\n${description.orEmpty().trim()}"
    s = s.replace(Regex("""IT之家\s*\d{1,2}月\d{1,2}日消息"""), " ")
    s = s.replace(Regex("""IT之家\s*\d{1,2}月\d{1,2}日讯"""), " ")
    s = s.replace(Regex("""\d{1,2}月\d{1,2}日消息"""), " ")
    s = s.replace(Regex("""\d{1,2}月\d{1,2}日讯"""), " ")
    return s.trim().take(200)
}

fun filterRecentReadingFactsForInsight(
    facts: List<AiProfileReadingFactRecord>,
    now: Long = System.currentTimeMillis(),
): List<AiProfileReadingFactRecord> =
    facts.filter { now - it.lastReadAtMillis <= READING_FACT_INSIGHT_RECENT_MS }
