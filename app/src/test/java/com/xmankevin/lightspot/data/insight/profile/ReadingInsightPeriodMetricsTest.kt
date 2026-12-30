package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightPeriodMetricsTest {

    @Test
    fun readCountAndDepth_followValidFactsInPeriod() {
        val now = 1_700_000_000_000L
        val weekStart = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val facts = listOf(
            fact("a", weekStart + 1_000L, 0.4f),
            fact("b", weekStart + 2_000L, 0.6f),
            fact("c", weekStart - 1_000L, 0.9f),
        )
        val week = readingInsightPeriodMetrics(facts, period = ReadingInsightPeriod.THIS_WEEK, nowMs = now)
        assertEquals(2, week.readCount)
        assertEquals(0.5f, week.averageDepth, 0.001f)
    }

    @Test
    fun missingPeriod_hasNoMetrics() {
        val metrics = readingInsightPeriodMetrics(
            facts = emptyList(),
            period = ReadingInsightPeriod.LAST_WEEK,
            nowMs = 1_700_000_000_000L,
            generated = false,
        )
        assertEquals(0, metrics.readCount)
        assertEquals("还没有这个周期的洞察", metrics.emptyLabel)
    }

    @Test
    fun fillArticle_hidesWhenNoUnreadBlindSpotMatch() {
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("read-already"),
            readLinks = setOf("read-already"),
            blindSpots = listOf("芯片"),
            titlesByLink = mapOf("read-already" to "芯片进展"),
        )
        assertNull(link)
    }

    @Test
    fun fillArticle_matchesQuotedTopicInsideBlindSpotSentence() {
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("unread-power"),
            readLinks = emptySet(),
            blindSpots = listOf("你关注了「端侧 AI」，但几乎没读过功耗与散热这一面"),
            titlesByLink = mapOf("unread-power" to "端侧 AI 功耗怎么压下来"),
        )
        assertEquals("unread-power", link)
    }

    @Test
    fun blindSpotPhrase_isTheFollowedTopic() {
        assertEquals(
            "折叠屏",
            readingInsightBlindSpotPhrase("你关注了「折叠屏」，这个周期读了 3 篇，没有一篇对得上"),
        )
        assertEquals("芯片", readingInsightBlindSpotPhrase("芯片"))
    }

    @Test
    fun fillArticle_ignoresBoilerplateWhenTopicIsQuoted() {
        val spot = "你关注了「折叠屏」，这个周期读了 3 篇，没有一篇对得上"
        assertEquals(listOf("折叠屏"), blindSpotNeedles(listOf(spot)))
        assertNull(
            pickUnreadBlindSpotArticle(
                unreadLinks = listOf("other"),
                readLinks = emptySet(),
                blindSpots = listOf(spot),
                titlesByLink = mapOf("other" to "你关注的城市明天降温"),
            ),
        )
    }

    @Test
    fun contrastMetrics_lastWeekComparesWithWeekBefore() {
        val now = 1_700_000_000_000L
        val thisWeek = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val lastWeek = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_WEEK, now)
        val facts = listOf(
            fact("本周一", thisWeek + 1_000L, 0.9f),
            fact("本周二", thisWeek + 2_000L, 0.9f),
            fact("上上周", lastWeek - 1_000L, 0.2f),
        )
        assertEquals(1, readingInsightContrastMetrics(facts, ReadingInsightPeriod.LAST_WEEK, now).readCount)
        assertEquals(0, readingInsightContrastMetrics(facts, ReadingInsightPeriod.THIS_WEEK, now).readCount)
    }

    @Test
    fun derived_conclusionFollowsLiveReadsNotStoredText() {
        val now = 1_700_000_000_000L
        val week = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val derived = deriveForHabitPage(
            requestedPeriod = ReadingInsightPeriod.THIS_WEEK,
            facts = listOf(fact("a", week + 1_000L, 0.4f), fact("b", week + 2_000L, 0.4f)),
            profile = null,
            snapshots = listOf(
                ReadingInsightSnapshot(id = "s", periodLabel = "本周", suggestions = listOf("这一周读了 1 篇，平均深度 40%")),
            ),
            nowMs = now,
        )
        assertEquals(2, derived.metrics.readCount)
        assertEquals("这一周读了 2 篇，平均深度 40%", derived.conclusion)
    }

    @Test
    fun derived_fallsBackToAvailablePeriodAndKeepsFillOrder() {
        val now = 1_700_000_000_000L
        val lastWeek = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_WEEK, now)
        val derived = deriveForHabitPage(
            requestedPeriod = ReadingInsightPeriod.THIS_WEEK,
            facts = listOf(fact("端侧 AI 进展", lastWeek + 1_000L, 0.6f)),
            profile = null,
            snapshots = emptyList(),
            nowMs = now,
        )
        assertEquals(ReadingInsightPeriod.LAST_WEEK, derived.period)
        assertEquals("还没有这个周期的洞察", derived.metrics.emptyLabel)
        assertEquals(
            derived.blindSpots.size,
            readingInsightBlindSpotFillLinks(derived.blindSpots, emptyList()).size,
        )
    }

    @Test
    fun computeWindow_dropsFactsOlderThanPeriodAndContrast() {
        val now = 1_700_000_000_000L
        val day = 24L * 60L * 60L * 1000L
        val weekStart = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val facts = listOf(
            fact("in-week", weekStart + 1_000L, 0.5f),
            fact("too-old", now - 20L * day, 0.5f),
        )
        val window = readingInsightFactsInComputeWindow(facts, ReadingInsightPeriod.THIS_WEEK, now)
        assertEquals(listOf("in-week"), window.map { it.link })
    }

    @Test
    fun last90DaysAndHalfYear_useRollingWindows() {
        val now = 1_700_000_000_000L
        val day = 24L * 60L * 60L * 1000L
        assertEquals(now - 90L * day, readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_90_DAYS, now))
        assertEquals(now - 182L * day, readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_HALF_YEAR, now))
        val facts = listOf(
            fact("ninety", now - 80L * day, 0.5f),
            fact("half", now - 150L * day, 0.5f),
            fact("too-old", now - 200L * day, 0.5f),
        )
        assertEquals(1, readingInsightPeriodMetrics(facts, ReadingInsightPeriod.LAST_90_DAYS, now).readCount)
        assertEquals(2, readingInsightPeriodMetrics(facts, ReadingInsightPeriod.LAST_HALF_YEAR, now).readCount)
    }

    @Test
    fun topicShares_countLast30DayTitles() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_30_DAYS, now)
        val facts = listOf(
            fact("端侧 AI 进展", start + 1_000L, 0.5f),
            fact("端侧 AI 芯片", start + 2_000L, 0.5f),
            fact("折叠屏评测", start + 3_000L, 0.5f),
            fact("其它新闻", start + 4_000L, 0.5f),
        )
        val shares = readingInsightTopicShares(
            facts = facts,
            topics = listOf("端侧 AI", "折叠屏"),
            period = ReadingInsightPeriod.LAST_30_DAYS,
            nowMs = now,
        )
        assertEquals(50, shares.first { it.topic == "端侧 AI" }.percent)
        assertEquals(25, shares.first { it.topic == "折叠屏" }.percent)
        assertTrue(shares.none { it.topic == "其它" || it.topic == "其他" })
        assertTrue(shares.any { it.topic != "端侧 AI" && it.topic != "折叠屏" })
    }

    @Test
    fun topicShares_keepsCompleteTitlePhraseAndDropsHardCut() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val shares = readingInsightTopicShares(
            facts = listOf(
                fact("追觅回应供应商欠款", start + 1_000L, 0.5f),
                fact("追觅回应供应商欠款后续", start + 2_000L, 0.5f),
            ),
            topics = emptyList(),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        assertTrue(shares.any { it.topic == "追觅回应供应商欠款" })
        assertTrue(shares.none { it.topic == "追觅回应供应商欠" })
        assertTrue(shares.none { it.topic.length > ReadingInsightPhraseMaxChars })
    }

    @Test
    fun phrases_mustBeCompleteAndWithinLimit() {
        assertEquals("追觅回应供应商欠款", readingInsightPhraseFromTitle("追觅回应供应商欠款：供应商发声"))
        assertEquals(null, qualifyReadingInsightPhrase("追觅回应供应商欠"))
        assertEquals(null, qualifyReadingInsightPhrase("一二三四五六七八九十一二三四五六七"))
        assertEquals("一二三四五六七八九十一二三四五六", qualifyReadingInsightPhrase("一二三四五六七八九十一二三四五六"))
        assertEquals(
            null,
            qualifyReadingInsightPhrase("华为发布新一代折", listOf("华为发布新一代折叠屏手机")),
        )
    }

    @Test
    fun blindSpots_followUnreadFollowTopicsInPeriod() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val spots = readingInsightBlindSpots(
            facts = listOf(fact("端侧 AI 进展", start + 1_000L, 0.6f)),
            followTopics = listOf("端侧 AI", "折叠屏", "开源工具"),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        assertEquals(listOf("折叠屏", "开源工具"), spots)
    }

    @Test
    fun blindSpots_capsAtSameLimitAsDriftRows() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val spots = readingInsightBlindSpots(
            facts = listOf(fact("本周读过", start + 1_000L, 0.6f)),
            followTopics = listOf("主题甲", "主题乙", "主题丙", "主题丁", "主题戊"),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        assertEquals(listOf("主题甲", "主题乙", "主题丙", "主题丁"), spots)
        assertEquals(ReadingInsightSignalCardMax, spots.size)
    }

    @Test
    fun periodHasValidReads_hidesEmptyWindows() {
        val now = 1_700_000_000_000L
        val weekStart = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val facts = listOf(fact("本周", weekStart + 1_000L, 0.5f))
        assertTrue(readingInsightPeriodHasValidReads(facts, ReadingInsightPeriod.THIS_WEEK, now))
        assertTrue(!readingInsightPeriodHasValidReads(facts, ReadingInsightPeriod.LAST_WEEK, now))
    }

    @Test
    fun computedDrift_usesShareDelta() {
        val rows = readingInsightComputedDriftRows(
            thisShares = listOf(ReadingInsightTopicShare("端侧 AI", 40), ReadingInsightTopicShare("折叠屏", 10)),
            previousShares = listOf(ReadingInsightTopicShare("端侧 AI", 20), ReadingInsightTopicShare("折叠屏", 30)),
        )
        assertTrue(rows.any { it.label == "在升温" && it.value == "端侧 AI" })
        assertTrue(rows.any { it.label == "在退潮" && it.value == "折叠屏" })
    }

    @Test
    fun computedDrift_capsWarmingAndCoolingSeparately() {
        val rows = readingInsightComputedDriftRows(
            thisShares = listOf(
                ReadingInsightTopicShare("端侧 AI", 30),
                ReadingInsightTopicShare("折叠屏", 25),
                ReadingInsightTopicShare("开源工具", 20),
                ReadingInsightTopicShare("功耗散热", 15),
                ReadingInsightTopicShare("影像算法", 10),
            ),
            previousShares = listOf(
                ReadingInsightTopicShare("端侧 AI", 10),
                ReadingInsightTopicShare("折叠屏", 10),
                ReadingInsightTopicShare("开源工具", 10),
                ReadingInsightTopicShare("功耗散热", 10),
                ReadingInsightTopicShare("影像算法", 5),
                ReadingInsightTopicShare("旧主题甲", 20),
                ReadingInsightTopicShare("旧主题乙", 18),
                ReadingInsightTopicShare("旧主题丙", 16),
                ReadingInsightTopicShare("旧主题丁", 14),
                ReadingInsightTopicShare("旧主题戊", 12),
            ),
        )
        assertEquals(4, rows.count { it.label == "在升温" })
        assertEquals(4, rows.count { it.label == "在退潮" })
        assertEquals(8, rows.size)
        assertTrue(rows.none { it.value == "影像算法" })
        assertTrue(rows.none { it.value == "旧主题戊" })
    }

    @Test
    fun fillArticle_skipsFavoriteEvenIfUnread() {
        val links = readingInsightBlindSpotFillLinks(
            blindSpots = listOf("芯片"),
            candidates = readingInsightFillCandidateItems(
                cachedItems = listOf(
                    FeedItem(title = "芯片进展", link = "fav", description = "", pubDate = "", source = ""),
                    FeedItem(title = "芯片路线", link = "unread", description = "", pubDate = "", source = ""),
                ),
                readLinks = emptySet(),
                favoriteLinks = setOf("fav"),
            ),
        )
        assertEquals(listOf("unread"), links)
    }

    @Test
    fun fillArticle_matchesDescriptionWhenTitleMisses() {
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("unread-desc"),
            readLinks = emptySet(),
            blindSpots = listOf("功耗与散热"),
            titlesByLink = mapOf("unread-desc" to "今日要闻"),
            descriptionsByLink = mapOf("unread-desc" to "这篇讲功耗与散热怎么取舍"),
        )
        assertEquals("unread-desc", link)
    }

    @Test
    fun shortHeadline_usesTopTopicNotLongSummary() {
        assertEquals("偏向端侧 AI", readingInsightShortHeadline(listOf("端侧 AI", "折叠屏")))
        assertEquals("画像已生成", readingInsightShortHeadline(emptyList()))
    }

    @Test
    fun periodConclusion_isShortAndNotReaderSummary() {
        val line = readingInsightPeriodConclusion(
            period = ReadingInsightPeriod.THIS_WEEK,
            readCount = 8,
            averageDepth = 0.72f,
            previousReadCount = 6,
            previousAverageDepth = 0.50f,
            topTopic = "端侧 AI",
        )
        assertEquals("这一周你读得更深了", line)
    }

    private fun fact(link: String, at: Long, depth: Float) = AiProfileReadingFactRecord(
        link = link,
        title = link,
        lastReadAtMillis = at,
        totalDwellMs = 4_000L,
        wordCount = 100,
        engagementRatio = depth,
    )

    @Test
    fun phrases_keepHyphenatedNamesWhole() {
        assertEquals("GPT-5 发布", readingInsightPhraseFromTitle("GPT-5 发布"))
        assertEquals("华为新机", readingInsightPhraseFromTitle("华为新机 - 首发评测"))
        assertEquals(null, readingInsightPhraseFromTitle("Why Apple released a new chip"))
        assertEquals(null, qualifyReadingInsightPhrase("Why"))
        assertEquals(null, qualifyReadingInsightPhrase("12.27）"))
        assertEquals(null, qualifyReadingInsightPhrase("12.27"))
        assertEquals(null, qualifyReadingInsightPhrase("2026-12-27"))
        assertEquals(null, qualifyReadingInsightPhrase("早报 12.27"))
    }

    @Test
    fun phrases_keepVersionedProductNames() {
        listOf("GPT-5.5", "GPT 5.5", "iOS 26.2", "DeepSeek V4.1", "Claude 5.6 发布").forEach { name ->
            assertEquals(name, qualifyReadingInsightPhrase(name))
        }
    }

    @Test
    fun fillArticle_usesSamePeerTextAsReadingFact() {
        val description = "前言".repeat(120) + "折叠屏铰链"
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("late-desc"),
            readLinks = emptySet(),
            blindSpots = listOf("折叠屏"),
            titlesByLink = mapOf("late-desc" to "今日要闻"),
            descriptionsByLink = mapOf("late-desc" to description),
        )
        assertNull(link)
        val factPeer = buildPeerMatchTextForReadingFact("今日要闻", description)
        assertTrue(factPeer.contains("折叠屏").not())
    }

    @Test
    fun blindSpots_keepEightCharFollowTopicThatStartsAnOldTitle() {
        val now = System.currentTimeMillis()
        val old = fact("old", now - 90L * 24 * 60 * 60 * 1000, 0.5f).copy(title = "人工智能监管政策出台细则")
        val spots = readingInsightBlindSpots(listOf(old), listOf("人工智能监管政策"), ReadingInsightPeriod.LAST_30_DAYS, now)
        assertEquals("人工智能监管政策", spots.single())
    }
}
