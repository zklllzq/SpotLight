package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Test

class AnomalyWebEvidenceMergeTest {
    private val now = 1_740_960_000_000L

    @Test
    fun newArticlesKeepOldTimelineAndRefreshSearchState() {
        val oldPoint = AnomalyAlert.TimelinePoint("2026-06-01", "旧报道原文", "a.com", "https://a.com/old")
        val previous = alert(
            links = listOf("https://old"),
            timeline = listOf(oldPoint),
            state = AnomalyAlert.EnrichState.ENRICHED,
        )
        val incoming = alert(
            links = listOf("https://old", "https://new"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.PENDING,
            query = "新词",
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = listOf(previous),
            incoming = listOf(incoming),
            feedItems = listOf(fresh("https://old"), fresh("https://new")),
            readSignatures = emptySet(),
            nowMs = now,
        )
        val kept = merged.single()
        assertEquals(AnomalyAlert.EnrichState.PENDING, kept.enrichState)
        assertEquals(listOf("https://old", "https://new"), kept.evidenceLinks)
        assertEquals(listOf(oldPoint), kept.timeline)
        assertEquals("新词", kept.searchQuery)
    }

    @Test
    fun failedSearchRebuildsTheQueryFromTheArticleTitle() {
        val alert = alert(
            links = listOf("https://www.tmtpost.com/8218607.html"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.FAILED,
            query = "被严重误读了",
        )
        val refreshed = alert.withFreshSearchQuery(
            listOf(
                FeedItem(
                    title = "阿里加速转向国产算力的核心逻辑，被严重误读了",
                    link = "https://www.tmtpost.com/8218607.html",
                    description = "d",
                    pubDate = "Thu, 26 Nov 2026 18:38:49 +0800",
                    source = "钛媒体",
                ),
            ),
        )
        assertTrue(refreshed.searchQuery.contains("阿里加速转向国产"))
        assertTrue(refreshed.searchQuery.contains("算力的核心逻辑"))
        assertFalse(refreshed.searchQuery == "被严重误读了")
    }

    @Test
    fun emptyFailedSearchReopensWhenTheSameArticlesArriveAgain() {
        val previous = alert(
            links = listOf("https://old"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.FAILED,
            query = "被严重误读了",
        )
        val incoming = alert(
            links = listOf("https://old"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.PENDING,
            query = "阿里加速转向国产 算力的核心逻辑",
        )
        val kept = mergeInboxTriageAnomalyAlerts(
            previous = listOf(previous),
            incoming = listOf(incoming),
            feedItems = listOf(fresh("https://old")),
            readSignatures = emptySet(),
            nowMs = now,
        ).single()
        assertEquals(AnomalyAlert.EnrichState.PENDING, kept.enrichState)
        assertEquals("阿里加速转向国产 算力的核心逻辑", kept.searchQuery)
        assertTrue(kept.needsEvidenceSearch())
    }

    @Test
    fun enrichedTimelineIsNotReopened() {
        val previous = alert(
            links = listOf("https://old"),
            timeline = listOf(AnomalyAlert.TimelinePoint("2026-11-27", "教材谣言", "gmw.cn", "https://gmw.cn/a")),
            state = AnomalyAlert.EnrichState.ENRICHED,
            query = "教育部辟谣",
        )
        val incoming = alert(
            links = listOf("https://old"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.PENDING,
            query = "教育部辟谣",
        )
        val kept = mergeInboxTriageAnomalyAlerts(
            previous = listOf(previous),
            incoming = listOf(incoming),
            feedItems = listOf(fresh("https://old")),
            readSignatures = emptySet(),
            nowMs = now,
        ).single()
        assertEquals(AnomalyAlert.EnrichState.ENRICHED, kept.enrichState)
        assertEquals(1, kept.timeline?.size)
    }

    @Test
    fun similarFreshPointDoesNotRewriteOldTimeline() {
        val oldPoint = AnomalyAlert.TimelinePoint("2026-06-01", "芯片出口管制升级", "reuters.com", "https://reuters.com/a")
        val merged = mergeAnomalyWebEvidence(
            previousSources = emptyList(),
            previousTimeline = listOf(oldPoint),
            freshSources = emptyList(),
            freshTimeline = listOf(
                AnomalyAlert.TimelinePoint("2026-06-10", "芯片出口管制升级", "thepaper.cn", "https://thepaper.cn/a"),
            ),
            localSources = emptyList(),
            nowMillis = now,
        )
        assertEquals(listOf(oldPoint), merged.timeline)
    }

    @Test
    fun timelineOverCapDropsOldestAndKeepsTheRestVerbatim() {
        val points = (1..21).map { day ->
            AnomalyAlert.TimelinePoint("2026-06-${day.toString().padStart(2, '0')}", "报道$day", "a.com", "https://a.com/$day")
        }
        val merged = mergeAnomalyWebEvidence(
            previousSources = emptyList(),
            previousTimeline = points,
            freshSources = emptyList(),
            freshTimeline = emptyList(),
            localSources = emptyList(),
            nowMillis = now,
        )
        assertEquals(20, merged.timeline.size)
        assertEquals(points.drop(1), merged.timeline)
    }

    @Test
    fun sameStoryPrefersLocalThenMainlandAccessibleOfficial() {
        val local = AnomalyAlert.EvidenceSource("example.com", "芯片出口管制升级", "https://local.example/a", 0)
        val reuters = AnomalyAlert.EvidenceSource("reuters.com", "芯片出口管制升级", "https://reuters.com/a", 5)
        val paper = AnomalyAlert.EvidenceSource("thepaper.cn", "芯片出口管制升级", "https://thepaper.cn/a", 3)
        val withLocal = mergeAnomalyWebEvidence(
            previousSources = listOf(reuters),
            previousTimeline = emptyList(),
            freshSources = listOf(paper),
            freshTimeline = emptyList(),
            localSources = listOf(local),
            nowMillis = now,
        )
        assertEquals("https://local.example/a", withLocal.sources.single().url)
        val withoutLocal = mergeAnomalyWebEvidence(
            previousSources = listOf(reuters),
            previousTimeline = emptyList(),
            freshSources = listOf(paper),
            freshTimeline = emptyList(),
            localSources = emptyList(),
            nowMillis = now,
        )
        assertEquals("https://thepaper.cn/a", withoutLocal.sources.single().url)
    }

    @Test
    fun freshTimelineUsesLocalUrlWhenTheStoryMatches() {
        val local = AnomalyAlert.EvidenceSource(
            host = "news.example.com",
            title = "芯片出口管制升级",
            url = "https://news.example.com/local",
            cachedArticleLink = "https://news.example.com/local",
            cachedArticleSource = "示例来源",
            cachedArticlePubDate = "Tue, 24 Nov 2026 12:00:00 GMT",
        )
        val merged = mergeAnomalyWebEvidence(
            previousSources = emptyList(),
            previousTimeline = emptyList(),
            freshSources = emptyList(),
            freshTimeline = listOf(
                AnomalyAlert.TimelinePoint("2026-06-10", "芯片出口管制升级", "reuters.com", "https://reuters.com/a"),
            ),
            localSources = listOf(local),
            nowMillis = now,
        )
        val point = merged.timeline.single()
        assertEquals("芯片出口管制升级", point.summary)
        assertEquals("https://news.example.com/local", point.url)
        assertEquals("https://news.example.com/local", point.cachedArticleLink)
        assertEquals("示例来源", point.cachedArticleSource)
        assertEquals("Tue, 24 Nov 2026 12:00:00 GMT", point.cachedArticlePubDate)
        assertTrue(point.dateOrRelTime == "2026-06-10")
    }

    @Test
    fun leadInSurgeDoesNotStayOnTheList() {
        val leadIn = alert(
            links = listOf("https://old"),
            timeline = emptyList(),
            state = AnomalyAlert.EnrichState.FAILED,
        ).copy(text = "「读懂」话题骤增", signature = "sig-lead-in")
        val kept = mergeInboxTriageAnomalyAlerts(
            previous = listOf(leadIn),
            incoming = emptyList(),
            feedItems = listOf(fresh("https://old")),
            readSignatures = emptySet(),
            nowMs = now,
        )
        assertTrue(kept.isEmpty())
    }

    private fun alert(
        links: List<String>,
        timeline: List<AnomalyAlert.TimelinePoint>,
        state: AnomalyAlert.EnrichState,
        query: String = "",
    ) = AnomalyAlert(
        text = "「芯片出口管制」话题骤增",
        kind = AnomalyAlert.Kind.SURGE,
        evidenceLinks = links,
        signature = "sig-keep",
        searchQuery = query,
        timeline = timeline,
        enrichState = state,
    )

    private fun fresh(link: String): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "d",
        pubDate = epochMillisToRfc822PubDate(now - 3_600_000L),
        source = "源",
    )
}
