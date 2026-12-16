package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.EvidenceChainMember
import com.xmankevin.lightspot.data.insight.anomaly.evidenceChainNodes
import com.xmankevin.lightspot.data.insight.anomaly.evidenceLinkKey
import com.xmankevin.lightspot.data.insight.anomaly.evidenceTimeMillis
import com.xmankevin.lightspot.data.insight.anomaly.formatEvidenceTimeLabel
import com.xmankevin.lightspot.data.insight.anomaly.shownEvidenceNodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EvidenceChainStepsTest {
    private val noon: Long = LocalDate.of(2026, 6, 15)
        .atTime(12, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Test
    fun duplicateLinkKeepsTheNewerCardOnce() {
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource(
                    "tmtpost.com",
                    "旧标题",
                    "https://www.tmtpost.com/8242573.html",
                    1,
                ),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    "昨天",
                    "昨天的报道",
                    "tmtpost.com",
                    "https://www.tmtpost.com/8242573.html",
                ),
                AnomalyAlert.TimelinePoint(
                    "今天",
                    "今天的报道",
                    "tmtpost.com",
                    "https://www.tmtpost.com/8242573.html",
                ),
            ),
            nowMillis = noon,
        )
        assertEquals(listOf("今天的报道"), nodes.map { it.title })
        assertEquals(listOf("https://www.tmtpost.com/8242573.html"), nodes.map { it.key })
    }

    @Test
    fun newestFirstAndOnlyTheFirstDotUsesThemeColor() {
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource("bbc.com", "没有时间的来源", "https://www.bbc.com/a", 1),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("昨天", "昨天的报道", "reuters.com"),
                AnomalyAlert.TimelinePoint("今天", "今天的报道", "reuters.com"),
                AnomalyAlert.TimelinePoint("3小时前", "三小时前的报道", "ap.org"),
            ),
            nowMillis = noon,
        )
        assertEquals(listOf("今天的报道", "三小时前的报道", "昨天的报道", "没有时间的来源"), nodes.map { it.title })
        assertTrue(nodes[0].emphasizeDot)
        assertFalse(nodes[1].emphasizeDot)
        assertFalse(nodes[2].emphasizeDot)
        assertFalse(nodes[3].emphasizeDot)
        assertEquals("", nodes[3].whenLabel)
    }

    @Test
    fun timelinePageUrlBecomesTheCardLink() {
        val nodes = evidenceChainNodes(
            evidence = emptyList(),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("今天", "带链接的报道", "ap.org", "https://ap.org/a"),
            ),
            nowMillis = noon,
        )
        assertEquals("https://ap.org/a", nodes.single().link)
        assertEquals("ap.org", nodes.single().site)
    }

    @Test
    fun matchingSourceKeepsItsLinkAndDuplicateTitleDrops() {
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource("reuters.com", "今天的报道", "https://www.reuters.com/a", 3),
                AnomalyAlert.EvidenceSource("bbc.com", "另一家的标题", "https://www.bbc.com/a", 2),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("今天", "今天的报道", "reuters.com"),
            ),
            nowMillis = noon,
        )
        assertEquals(2, nodes.size)
        assertEquals("https://www.reuters.com/a", nodes[0].link)
        assertEquals("另一家的标题", nodes[1].title)
    }

    @Test
    fun moreThanThreeStayFoldedUntilExpanded() {
        val nodes = evidenceChainNodes(
            evidence = emptyList(),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("今天", "一", "a.com"),
                AnomalyAlert.TimelinePoint("昨天", "二", "b.com"),
                AnomalyAlert.TimelinePoint("前天", "三", "c.com"),
                AnomalyAlert.TimelinePoint("2026-06-01", "四", "d.com"),
            ),
            nowMillis = noon,
        )
        assertEquals(3, shownEvidenceNodes(nodes, expanded = false).size)
        assertEquals(4, shownEvidenceNodes(nodes, expanded = true).size)
        assertEquals("一", shownEvidenceNodes(nodes, expanded = false).first().title)
    }

    @Test
    fun groupTitleIsNotRepeatedInTheChain() {
        val group = "「调试骤增」话题骤增"
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource("a.com", group, "https://a.com/1", 1),
                AnomalyAlert.EvidenceSource("b.com", "本地资讯正文", "https://b.com/2", 1),
                AnomalyAlert.EvidenceSource("c.com", "某话题递增", "https://c.com/3", 1),
            ),
            timeline = emptyList(),
            nowMillis = noon,
            groupTitle = group,
        )
        assertEquals(listOf("本地资讯正文"), nodes.map { it.title })
    }

    @Test
    fun groupArticlesJoinTheChainByTimeAndDoNotRepeatTheSameLink() {
        val older = LocalDate.of(2026, 6, 10)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val newer = LocalDate.of(2026, 6, 14)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource("news.example", "网页标题", "https://news.example/local", 1),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("2026-06-12", "另一家报道", "ap.org", "https://ap.org/a"),
            ),
            nowMillis = noon,
            members = listOf(
                EvidenceChainMember(
                    link = "https://news.example/local",
                    title = "组内旧稿",
                    source = "示例来源",
                    pubDate = "2026-06-10",
                    sortMillis = older,
                    bucket = "LATER",
                ),
                EvidenceChainMember(
                    link = "https://tmtpost.com/1",
                    title = "组内新稿",
                    source = "钛媒体",
                    pubDate = "2026-06-14",
                    sortMillis = newer,
                    bucket = "NOW",
                ),
            ),
        )
        assertEquals(listOf("组内新稿", "另一家报道", "组内旧稿"), nodes.map { it.title })
        assertEquals("NOW", nodes[0].bucket)
        assertEquals("LATER", nodes[2].bucket)
        assertEquals("示例来源", nodes[2].site)
        assertEquals(1, nodes.count { it.link.contains("news.example") })
    }

    @Test
    fun linkKeyDropsWwwQueryAndSlash() {
        assertEquals(
            evidenceLinkKey("https://www.Reuters.com/a/"),
            evidenceLinkKey("https://reuters.com/a?utm=1"),
        )
    }

    @Test
    fun urlDateBeatsStaleTimelineLabelAndSortsNewestFirst() {
        val nodes = evidenceChainNodes(
            evidence = listOf(
                AnomalyAlert.EvidenceSource(
                    "old.com",
                    "没有时间的来源",
                    "https://old.com/plain",
                    1,
                ),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2022年3月",
                    summary = "URL 上是新年",
                    sourceHost = "news.com",
                    url = "https://news.com/2026/11/28/a",
                ),
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "昨天",
                    summary = "相对时间",
                    sourceHost = "b.com",
                    url = "https://b.com/no-date",
                ),
            ),
            nowMillis = noon,
        )
        assertEquals("2026-11-28", nodes.first { it.title == "URL 上是新年" }.whenLabel)
        assertEquals(
            listOf("URL 上是新年", "相对时间", "没有时间的来源"),
            nodes.map { it.title },
        )
        assertTrue(nodes.last().sortMillis == null)
    }

    @Test
    fun rfc822AndRelativeMixSortNewestFirst() {
        val rfc = "Thu, 26 Nov 2026 18:38:49 +0800"
        val rfcMs = evidenceTimeMillis(rfc, noon)
        assertTrue(rfcMs != null && rfcMs > 0L)
        val nodes = evidenceChainNodes(
            evidence = emptyList(),
            timeline = listOf(
                AnomalyAlert.TimelinePoint("3小时前", "三小时前", "a.org", "https://a.org/1"),
                AnomalyAlert.TimelinePoint(rfc, "RFC 稿", "tmtpost.com", "https://tmtpost.com/1"),
            ),
            nowMillis = noon,
        )
        assertEquals(listOf("RFC 稿", "三小时前"), nodes.map { it.title })
    }

    @Test
    fun formatEvidenceTimeLabelDoesNotMangleRelative() {
        val label = formatEvidenceTimeLabel("3小时前", noon)
        assertTrue(label.isNotBlank())
        assertFalse(label.contains("小时前"))
    }
}