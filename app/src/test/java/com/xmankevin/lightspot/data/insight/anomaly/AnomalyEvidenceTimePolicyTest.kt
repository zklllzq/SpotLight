package com.xmankevin.lightspot.data.insight.anomaly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyEvidenceTimePolicyTest {

    @Test
    fun urlDateWinsOverSnippetOldYear() {
        val snippet = "回顾 2022年3月 那次收购会议"
        val url = "https://news.example.com/2026/11/28/chip-story"
        assertEquals("2026-11-28", extractEvidenceTimelineDate(snippet, url))
    }

    @Test
    fun snippetUsedWhenUrlHasNoDate() {
        val snippet = "昨天 多家媒体报道"
        val url = "https://news.example.com/chip-story"
        assertEquals("昨天", extractEvidenceTimelineDate(snippet, url))
    }

    @Test
    fun urlMonthWithoutDay_staysMonthOnly() {
        assertEquals("2026-06", extractEvidenceUrlDate("https://example.com/2026/6/story"))
        assertEquals("2026年6月", formatEvidenceTimeLabel("2026-06"))
    }

    @Test
    fun monthOnlyUrl_keepsPreciseSnippetDayOfSameMonth() {
        val url = "https://news.example.com/2026/11/chip-story"
        assertEquals("2026-11-28", extractEvidenceTimelineDate("2026-11-28 多家媒体报道", url))
        assertEquals("11月28日", extractEvidenceTimelineDate("11月28日 发布会", url))
    }

    @Test
    fun monthOnlyUrl_winsOverSnippetOfOtherMonth() {
        val url = "https://news.example.com/2026/11/chip-story"
        assertEquals("2026-11", extractEvidenceTimelineDate("回顾 2022年3月5日 那次会议", url))
    }

    @Test
    fun refreshDropsRev1PaddedDay() {
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://a.com/2026/11/a"),
            signature = "sig",
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2026-11-01",
                    summary = "rev1 补日",
                    sourceHost = "a.com",
                    url = "https://a.com/2026/11/a",
                ),
            ),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        )
        assertEquals("2026-11", refreshAnomalyEvidenceTimes(alert).timeline!!.single().dateOrRelTime)
    }

    @Test
    fun refreshOverwritesTimelineWithUrlDate() {
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://a.com/2026/11/20/a"),
            signature = "sig",
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2022年3月",
                    summary = "旧抽错的报道",
                    sourceHost = "a.com",
                    url = "https://a.com/2026/11/20/a",
                ),
            ),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        )
        val refreshed = refreshAnomalyEvidenceTimes(alert)
        assertEquals("2026-11-20", refreshed.timeline!!.single().dateOrRelTime)
    }

    @Test
    fun refreshAddsTimelineForSourceWithUrlDateOnly() {
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://b.com/2026/10/01/b"),
            signature = "sig2",
            evidenceSources = listOf(
                AnomalyAlert.EvidenceSource(
                    host = "b.com",
                    title = "仅来源有链",
                    url = "https://b.com/2026/10/01/b",
                    trustScore = 1,
                ),
            ),
            timeline = emptyList(),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        )
        val refreshed = refreshAnomalyEvidenceTimes(alert)
        assertEquals(1, refreshed.timeline!!.size)
        assertEquals("2026-10-01", refreshed.timeline.single().dateOrRelTime)
        assertEquals("仅来源有链", refreshed.timeline.single().summary)
    }

    @Test
    fun refreshIsIdempotent() {
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://a.com/2026/11/20/a"),
            signature = "sig",
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2026-11-20",
                    summary = "已是 URL 日期",
                    sourceHost = "a.com",
                    url = "https://a.com/2026/11/20/a",
                ),
            ),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        )
        val once = refreshAnomalyEvidenceTimes(alert)
        val twice = refreshAnomalyEvidenceTimes(once)
        assertEquals(once, twice)
    }

    @Test
    fun emptyUrlKeepsSnippetOnlyPoint() {
        assertNull(extractEvidenceUrlDate("https://example.com/no-date-here"))
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://example.com/x"),
            signature = "sig",
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "3小时前",
                    summary = "无 URL 日期",
                    sourceHost = "example.com",
                    url = "https://example.com/x",
                ),
            ),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        )
        assertEquals("3小时前", refreshAnomalyEvidenceTimes(alert).timeline!!.single().dateOrRelTime)
    }

    @Test
    fun parseRevConstantIsPositive() {
        assertTrue(EVIDENCE_TIME_PARSE_REV >= 1)
    }
}
