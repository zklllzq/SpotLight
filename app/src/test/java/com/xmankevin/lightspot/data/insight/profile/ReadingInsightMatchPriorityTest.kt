package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightMatchPriorityTest {

    @Test
    fun favoriteTag_beatsHeapTitle() {
        val fact = fact(
            link = "https://fav",
            title = "无关标题",
            heapTitle = "美联储降息",
        )
        val hit = matchReadingInsightShareName(
            fact = fact,
            followNames = listOf("芯片", "降息"),
            inputs = ReadingInsightMatchInputs(
                favoriteLinks = setOf("https://fav"),
                favoriteTagsByLink = mapOf("https://fav" to listOf("台积电")),
                tagToTopic = mapOf("台积电" to "芯片"),
            ),
        )
        assertEquals("芯片", hit)
    }

    @Test
    fun heapTitle_matchesFollowNameAsWholePhrase() {
        val fact = fact(
            link = "https://heap",
            title = "无关标题",
            heapTitle = "美联储降息",
        )
        val hit = matchReadingInsightShareName(
            fact = fact,
            followNames = listOf("降息"),
            inputs = ReadingInsightMatchInputs(),
        )
        assertEquals("降息", hit)
    }

    @Test
    fun completeHeapTitle_canBeShareName() {
        val fact = fact(
            link = "https://heap",
            title = "无关标题",
            heapTitle = "折叠屏铰链",
        )
        val hit = matchReadingInsightShareName(
            fact = fact,
            followNames = listOf("芯片"),
            inputs = ReadingInsightMatchInputs(),
        )
        assertEquals("折叠屏铰链", hit)
    }

    @Test
    fun titleAndSnippet_stillMatchWhenEarlierPathsMiss() {
        val fact = fact(
            link = "https://plain",
            title = "端侧 AI 进展",
            peerMatchText = "端侧 AI 进展\n摘要",
        )
        val hit = matchReadingInsightShareName(
            fact = fact,
            followNames = listOf("端侧 AI"),
            inputs = ReadingInsightMatchInputs(),
        )
        assertEquals("端侧 AI", hit)
    }

    @Test
    fun topicShares_keepAtMostTen() {
        val now = 1_700_000_000_000L
        val start = readingInsightPeriodStartMs(ReadingInsightPeriod.THIS_WEEK, now)
        val facts = (1..12).map { index ->
            fact(
                link = "https://$index",
                title = "主题${index}完整短语",
                lastReadAtMillis = start + index * 1_000L,
            )
        }
        val shares = readingInsightTopicShares(
            facts = facts,
            topics = emptyList(),
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        assertEquals(10, shares.size)
        assertTrue(shares.none { it.topic.length > ReadingInsightPhraseMaxChars })
    }

    @Test
    fun oneMatch_shareTakesFavorite_blindKeepsHeapHit() {
        val fact = fact(
            link = "https://fav",
            title = "无关标题",
            heapTitle = "美联储降息",
        )
        val match = matchReadingInsightFact(
            fact = fact,
            shareTopics = listOf("芯片", "降息"),
            followNames = listOf("芯片", "降息"),
            inputs = ReadingInsightMatchInputs(
                favoriteLinks = setOf("https://fav"),
                favoriteTagsByLink = mapOf("https://fav" to listOf("台积电")),
                tagToTopic = mapOf("台积电" to "芯片"),
            ),
        )
        assertEquals("芯片", match.shareName)
        assertTrue(match.followHits.contains("芯片"))
        assertTrue(match.followHits.contains("降息"))
    }

    @Test
    fun oldTitleOnlySharePath_isRemoved() {
        val share = SourceGuard.read("data/insight/profile/ReadingInsightTopicShare.kt")
        assertFalse(share.hasCode("take(6)"))
        assertFalse(share.hasCode("haystack.contains(topic)"))
        val derived = SourceGuard.read("data/insight/profile/ReadingInsightDerived.kt")
        assertFalse(derived.hasCode("take(6)"))
        assertTrue(derived.hasCode("take(ReadingInsightTopicShareMax)"))
        assertEquals(10, ReadingInsightTopicShareMax)
    }

    private fun fact(
        link: String,
        title: String,
        heapTitle: String = "",
        peerMatchText: String = title,
        lastReadAtMillis: Long = 1L,
    ) = AiProfileReadingFactRecord(
        link = link,
        title = title,
        peerMatchText = peerMatchText,
        lastReadAtMillis = lastReadAtMillis,
        totalDwellMs = 4_000L,
        wordCount = 80,
        engagementRatio = 0.4f,
        heapTitle = heapTitle,
        heapId = if (heapTitle.isBlank()) "" else "heap-$heapTitle",
    )
}
