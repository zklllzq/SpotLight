package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.remote.websearch.decodeDeepSeekSearchResults
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyEvidenceTimePolicyTest {

    @Test
    fun searchTimeSurvivesSourceOnlySnapshotAndTimelineRefresh() {
        val raw = """{"results":[{"url":"https://example.com/2026/11/28/story","title":"芯片行业新进展",
            "summary":"回顾2022年3月5日的往事","date":"2026-11-28T18:21:30+00:00"}]}"""
        val hits = decodeDeepSeekSearchResults(raw)
        val stamp = "2026-11-28T18:21:30+00:00"
        val fresh = collectAnomalyWebEvidence(hits)
        assertEquals(stamp, fresh.timeline.single().dateOrRelTime)
        assertEquals(stamp, fresh.sources.single().dateOrRelTime)
        val alert = AnomalyAlert("芯片话题骤增", AnomalyAlert.Kind.SURGE, emptyList(), "sig", evidenceSources = fresh.sources)
        val json = LightSpotJsonEngine.shared
        val restored = json.decodeFromString(AnomalyAlert.serializer(), json.encodeToString(AnomalyAlert.serializer(), alert))
        val refreshed = refreshAnomalyEvidenceTimes(restored)
        val now = Instant.parse("2026-11-29T00:00:00Z").toEpochMilli()
        for (snapshot in listOf(restored, refreshed)) {
            val node = evidenceChainNodes(snapshot.evidenceSources.orEmpty(), snapshot.timeline.orEmpty(), now).single()
            assertEquals(stamp, node.whenLabel)
            assertEquals(Instant.parse("2026-11-28T18:21:30Z").toEpochMilli(), node.sortMillis)
            assertTrue(formatEvidenceTimeLabel(node.whenLabel, now).isNotBlank())
        }
    }

    @Test
    fun missingMetadataUsesShortExcerptOrPathAndDoesNotInventTime() {
        val hits = decodeDeepSeekSearchResults(
            """{"results":[
                {"url":"https://example.com/story","date":null,"snippet":"发布于2026年11月28日","summary":"长摘要不带时间"},
                {"url":"https://example.com/20261128/story","date":"unknown"},
                {"url":"https://example.com/story?redirect=/2026/11/28/","date":"2026-02-30T12:00:00Z"}
            ]}""",
        )
        assertEquals("2026年11月28日", hits[0].evidenceDate())
        assertEquals("2026-11-28", hits[1].evidenceDate())
        assertNull(hits[2].evidenceDate())
        assertEquals("2026-11-28", extractEvidenceUrlDate("https://example.com/2026/1128/story.html"))
        assertEquals("2026-11-28", extractEvidenceUrlDate("https://example.com/story-2026-11-28.html"))
        assertNull(extractEvidenceUrlDate("https://example.com/20260230/story"))
        assertEquals("2026-11", extractEvidenceUrlDate("https://example.com/20261399/2026/11/story"))
        assertEquals("2026-11-28", extractEvidenceUrlDate("https://example.com/20261399/2026-11-28.html"))
        assertEquals("2026-12-26", extractEvidenceUrlDate("https://news.qq.com/rain/a/20261226A05TFG00"))
        assertEquals("2026-12-26", extractEvidenceUrlDate("https://view.inews.qq.com/k/20261226A05TFG00"))
    }

    @Test
    fun midnightSearchStampIsDateOnlyAndPageClockWins() {
        val hits = decodeDeepSeekSearchResults(
            """{"results":[{"url":"https://news.qq.com/rain/a/20261226A05TFG00","title":"早报",
                "snippet":"周末也值得一看","date":"2026-12-26T00:00:00+08:00"}]}""",
        )
        assertEquals("2026-12-26", hits.single().evidenceDate())
        val now = Instant.parse("2026-12-26T04:00:00Z").toEpochMilli()
        assertEquals("今天", formatEvidenceTimeLabel("2026-12-26", now))
        assertEquals("今天", formatEvidenceTimeLabel("2026-12-26T00:00:00+08:00", now))
        assertEquals(
            "2026-12-26T09:01:00",
            extractEvidencePageDateTime("爱范儿\n2026年12月26日09:01广东", now),
        )
        assertEquals(
            "2026-12-26T10:59:00",
            extractEvidencePageDateTime("行业 12月26日 10:59", now),
        )
        assertTrue(formatEvidenceTimeLabel("2026-12-26T09:01:00", now).contains("09:01"))
    }

    @Test
    fun refreshTurnsStoredMidnightIntoDateOnly() {
        val alert = AnomalyAlert(
            text = "「芯片」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = emptyList(),
            signature = "sig",
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2026-12-26T00:00:00+08:00",
                    summary = "早报标题要足够长才能留下",
                    sourceHost = "news.qq.com",
                    url = "https://news.qq.com/rain/a/20261226A05TFG00",
                ),
            ),
        )
        assertEquals("2026-12-26", refreshAnomalyEvidenceTimes(alert).timeline!!.single().dateOrRelTime)
        assertEquals(AnomalyAlert.EnrichState.PENDING, reopenImpreciseEvidenceTimes(alert).enrichState)
    }

    @Test
    fun sameUrlCanGainPrecisionButOtherPagesOnThatHostKeepTheirOwnIdentity() {
        val url = "https://a.com/old"
        val stamp = "2026-11-28T08:00:00Z"
        val source = AnomalyAlert.EvidenceSource("a.com", "旧报道的标题", url)
        val point = AnomalyAlert.TimelinePoint("昨天", "旧报道的摘要", "a.com", url)
        val merged = mergeAnomalyWebEvidence(
            listOf(source), listOf(point), listOf(source.copy(dateOrRelTime = stamp)),
            listOf(point.copy(dateOrRelTime = stamp)), emptyList(), Instant.parse(stamp).toEpochMilli(),
        )
        assertEquals(stamp, merged.sources.single().dateOrRelTime)
        assertEquals(stamp, merged.timeline.single().dateOrRelTime)
        val other = source.copy(url = "https://a.com/other", cachedArticleLink = "https://a.com/other")
        val nodes = evidenceChainNodes(listOf(other), merged.timeline, Instant.parse(stamp).toEpochMilli())
        assertTrue(nodes.single { it.link == url }.cachedArticleLink.isBlank())
    }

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

    @Test
    fun storedWebTitlesLoseBylineButLocalAndLongOnesStay() {
        val glued = "涉及商业秘密还要过“脱密关” □ 本报记者 刘中全 办案法官商淼告诉记者"
        val long = "这是一条四十三到四十八个字之间的正常摘要，它原来就完整显示在证据卡上面，升级之后也不能被多切掉一段"
        val url = "http://epaper.legaldaily.com.cn/fzrb/content/20261223/Articel06002GN.htm"
        val alert = AnomalyAlert(
            "商业秘密话题骤增", AnomalyAlert.Kind.SURGE, emptyList(), "sig",
            evidenceSources = listOf(
                AnomalyAlert.EvidenceSource("epaper.legaldaily.com.cn", glued, url),
                AnomalyAlert.EvidenceSource("local.com", glued, "https://local.com/a", cachedArticleLink = "https://local.com/a"),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("2026-12-23", glued, "epaper.legaldaily.com.cn", url),
                AnomalyAlert.TimelinePoint("2026-12-22", long, "b.com", "https://b.com/x"),
            ),
        )
        val once = refreshAnomalyEvidenceTimes(alert)
        assertEquals("涉及商业秘密还要过“脱密关”", once.evidenceSources!![0].title)
        assertEquals(glued, once.evidenceSources[1].title)
        assertEquals("涉及商业秘密还要过“脱密关”", once.timeline!![0].summary)
        assertEquals(long, once.timeline[1].summary)
        assertEquals(once, refreshAnomalyEvidenceTimes(once))
    }
}
