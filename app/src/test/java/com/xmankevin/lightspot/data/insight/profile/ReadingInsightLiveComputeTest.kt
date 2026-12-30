package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightLiveComputeTest {

    @Test
    fun blindSpots_ignoreSourceName() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val spots = readingInsightBlindSpots(
            facts = listOf(
                fact("https://a", "无关标题", start + 1_000L, source = "折叠屏日报"),
            ),
            followTopics = listOf("折叠屏"),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        assertEquals(listOf("折叠屏"), spots)
    }

    @Test
    fun blindSpots_countAllMatchedFollowNames_notOnlyShareWinner() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val spots = readingInsightBlindSpots(
            facts = listOf(
                fact("https://fav", "无关标题", start + 1_000L, heapTitle = "美联储降息"),
            ),
            followTopics = listOf("芯片", "降息"),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
            matchInputs = ReadingInsightMatchInputs(
                favoriteLinks = setOf("https://fav"),
                favoriteTagsByLink = mapOf("https://fav" to listOf("台积电")),
                tagToTopic = mapOf("台积电" to "芯片"),
            ),
        )
        assertTrue(spots.none { it == "芯片" })
        assertTrue(spots.none { it == "降息" })
    }

    @Test
    fun fillUnread_matchesTitleThatFactWillKeep() {
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("https://unread"),
            readLinks = emptySet(),
            blindSpots = listOf("折叠屏"),
            titlesByLink = mapOf("https://unread" to "折叠屏铰链怎么选"),
            descriptionsByLink = mapOf("https://unread" to "无关摘要"),
        )
        assertEquals("https://unread", link)
    }

    @Test
    fun fillUnread_usesCurrentHeapTitleWhenFactMissing() {
        val link = pickUnreadBlindSpotArticle(
            unreadLinks = listOf("https://unread"),
            readLinks = emptySet(),
            blindSpots = listOf("降息"),
            titlesByLink = mapOf("https://unread" to "无关标题"),
            descriptionsByLink = mapOf("https://unread" to "无关摘要"),
            matchInputs = ReadingInsightMatchInputs(
                heapTitleByLink = mapOf("https://unread" to "美联储降息"),
            ),
        )
        assertEquals("https://unread", link)
    }

    @Test
    fun contrastWindow_filtersItsOwnValidReads() {
        val now = 1_700_000_000_000L
        val thisWeek = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val derived = derive(
            listOf(
                fact("https://now", "折叠屏评测", thisWeek + 1_000L),
                fact("https://prev-1", "端侧芯片", thisWeek - 1_000L),
                fact("https://prev-2", "端侧芯片", thisWeek - 2_000L),
            ),
            now,
        )
        assertEquals(1, derived.metrics.readCount)
        assertEquals(2, derived.contrastMetrics.readCount)
        assertTrue(derived.driftRows.any { it.label == "在退潮" && it.value == "端侧芯片" })
    }

    @Test
    fun thisWeek_isComputedOnceAndShared_evenWhenPagesPassFactsInDifferentOrder() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val facts = listOf(
            fact("https://1", "折叠屏评测", start + 1_000L),
            fact("https://2", "端侧芯片", start + 2_000L),
            fact("https://3", "机器人量产", start + 3_000L),
        )
        val study = derive(facts, now)
        val habit = derive(facts.sortedByDescending { it.lastReadAtMillis }, now + 5L)
        assertSame("书房和习惯页本周必须是同一次现算", study, habit)
        assertEquals(listOf("机器人量产", "端侧芯片", "折叠屏评测"), study.topicShares.map { it.topic })

        val settings = SourceGuard.read("ui/screens/SettingsViewModel.kt")
        val build = KotlinAst.functionTail(settings, "buildHabitSummary")
        assertTrue(build.hasCode("deriveReadingInsight("))
        assertFalse(build.hasCode("driftTopics"))
        val refresh = KotlinAst.functionTail(SourceGuard.read("ui/screens/MyAiProfileViewModel.kt"), "refreshInsightDerived")
        assertTrue(refresh.hasCode("deriveReadingInsight("))
        assertTrue("匹配输入不得在主线程装", refresh.hasCode("withContext(computeDispatcher)"))
    }

    @Test
    fun rollingPeriod_reusesResultWhileReadsInWindowStayTheSame() {
        val now = 1_700_000_000_000L
        val facts = listOf(fact("https://1", "折叠屏评测", now - 5L * 24L * 60L * 60L * 1000L))
        val first = deriveReadingInsight(ReadingInsightPeriod.LAST_30_DAYS, facts, null, emptyList(), now)
        assertSame(first, deriveReadingInsight(ReadingInsightPeriod.LAST_30_DAYS, facts, null, emptyList(), now + 1_000L))
        val more = facts + fact("https://2", "端侧芯片", now - 1_000L)
        assertEquals(2, deriveReadingInsight(ReadingInsightPeriod.LAST_30_DAYS, more, null, emptyList(), now).topicShares.size)
    }

    @Test
    fun thisWeekWithoutReads_staysThisWeekForStudyCard() {
        val now = 1_700_000_000_000L
        val lastWeek = readingInsightPeriodStartMs(ReadingInsightPeriod.LAST_WEEK, now)
        val facts = listOf(fact("https://prev", "折叠屏评测", lastWeek + 1_000L))
        val snapshots = listOf(ReadingInsightSnapshot(id = "week", periodLabel = "本周"))
        val study = deriveReadingInsight(ReadingInsightPeriod.THIS_WEEK, facts, null, snapshots, now)
        assertEquals(ReadingInsightPeriod.THIS_WEEK, study.period)
        assertEquals("上周的篇数不得写进「本周我的习惯」", 0, study.metrics.readCount)
        assertTrue(study.topicShares.isEmpty())
        assertEquals(1, study.contrastMetrics.readCount)
        assertEquals(
            ReadingInsightPeriod.LAST_WEEK,
            resolveReadingInsightPeriod(facts, ReadingInsightPeriod.THIS_WEEK, now),
        )
    }

    @Test
    fun fillLinks_giveEachBlindSpotItsOwnFirstArticle() {
        val items = listOf("折叠屏铰链", "机器人量产", "折叠屏评测").mapIndexed { index, title ->
            FeedItem(title = title, link = "https://$index", description = "", pubDate = "", source = "")
        }
        assertEquals(
            listOf("https://1", null, "https://0"),
            readingInsightBlindSpotFillLinks(listOf("机器人", "芯片", "折叠屏"), items),
        )
    }

    @Test
    fun derive_matchesEachValidReadOnce() {
        val derived = SourceGuard.read("data/insight/profile/ReadingInsightDerived.kt")
        val body = KotlinAst.functionTail(derived, "computeReadingInsight")
        assertEquals(2, Regex("""matchReadingInsightFact\(""").findAll(body).count())
        assertTrue(body.hasCode("readingInsightTopicSharesOfMatches(periodMatches"))
        assertTrue(body.hasCode("readingInsightBlindSpotsOfMatches(periodMatches"))
    }

    @Test
    fun oldBlindSpotAndFillPaths_areRemoved() {
        val metrics = SourceGuard.read("data/insight/profile/ReadingInsightPeriodMetrics.kt")
        assertFalse(KotlinAst.functionTail(metrics, "readingInsightBlindSpots").hasCode("fact.source"))
        val derived = SourceGuard.read("data/insight/profile/ReadingInsightDerived.kt")
        val fill = KotlinAst.functionTail(derived, "readingInsightBlindSpotFillLinks")
        assertTrue(fill.hasCode("matchReadingInsightFact"))
        assertFalse(fill.hasCode("haystack.contains(needle"))
    }

    private fun derive(facts: List<AiProfileReadingFactRecord>, now: Long) = deriveReadingInsight(
        period = ReadingInsightPeriod.THIS_WEEK,
        facts = facts,
        profile = null,
        snapshots = listOf(ReadingInsightSnapshot(id = "week", periodLabel = "本周")),
        nowMs = now,
    )

    private fun fact(
        link: String,
        title: String,
        at: Long,
        source: String = "",
        heapTitle: String = "",
    ) = AiProfileReadingFactRecord(
        link = link,
        title = title,
        source = source,
        peerMatchText = title,
        lastReadAtMillis = at,
        totalDwellMs = 4_000L,
        wordCount = 80,
        engagementRatio = 0.4f,
        heapId = if (heapTitle.isBlank()) "" else "heap",
        heapTitle = heapTitle,
    )
}
