package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyReversalTitlePolicyTest {
    @Test
    fun allianceLaunchNamesNoClaim() {
        assertNull(AnomalyReversalTitlePolicy.claimOf("西北网络辟谣联盟正式启动"))
        assertNull(AnomalyReversalTitlePolicy.claimOf("西北网络辟谣联盟在西安启动"))
        assertNull(AnomalyReversalTitlePolicy.claimOf("如何提高辟谣能力"))
        assertNull(AnomalyReversalTitlePolicy.claimOf("官方尚未辟谣网传水库溃坝"))
    }

    @Test
    fun debunkNamesTheClaimBeingDenied() {
        assertEquals(
            "教师工资减半",
            AnomalyReversalTitlePolicy.claimOf("教育部辟谣：网传教师工资减半不实"),
        )
        assertEquals(
            "碘盐可防辐射",
            AnomalyReversalTitlePolicy.claimOf("市卫健委辟谣碘盐可防辐射"),
        )
        assertEquals(
            "教师工资减半",
            AnomalyReversalTitlePolicy.claimOf("网传教师工资减半不实"),
        )
    }

    @Test
    fun allianceCoverageDoesNotBecomeADebunkGroup() {
        val items = listOf(
            item("西北网络辟谣联盟在西安启动", "https://www.chinanews.com.cn/sh/2026/12-16/10749986.shtml"),
            item("西北网络辟谣联盟正式启动", "http://m.cnwest.com/sxxw/a/2026/12/16/23493615.html"),
            item("今日要闻三则", "https://example.com/plain"),
        )
        val summary = AnomalyStatsEngine().computeSummary(items)
        assertEquals(0, summary.reversalHits)
        assertTrue(AnomalyAlertRuleBuilder.buildDeterministicAnomalyAlerts(items, summary).isEmpty())
    }

    @Test
    fun differentClaimsStayInDifferentGroupsAndSearchTheClaim() {
        val wage = item("教育部辟谣：网传教师工资减半不实", "https://example.com/wage")
        val salt = item("市卫健委辟谣碘盐可防辐射", "https://example.com/salt")
        val alliance = item("西北网络辟谣联盟在西安启动", "https://www.chinanews.com.cn/a")
        val filler = item("今日要闻三则", "https://example.com/plain")
        val items = listOf(wage, salt, alliance, filler)
        val alerts = AnomalyAlertRuleBuilder.buildDeterministicAnomalyAlerts(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.DEBUNK }
        assertEquals(setOf(listOf(wage.link), listOf(salt.link)), groups.map { it.evidenceLinks }.toSet())
        assertEquals(
            setOf("本批出现「教师工资减半」辟谣", "本批出现「碘盐可防辐射」辟谣"),
            groups.map { it.text }.toSet(),
        )
        assertTrue(groups.any { it.searchQuery == "教师工资减半 辟谣" })
        assertTrue(groups.any { it.searchQuery == "碘盐可防辐射 辟谣" })
        assertTrue(groups.none { it.evidenceLinks.contains(alliance.link) })
    }

    @Test
    fun threeDebunkClaimsAllBecomeGroups() {
        val items = listOf(
            item("教育部辟谣：网传教师工资减半不实", "https://a.example/wage"),
            item("市卫健委辟谣碘盐可防辐射", "https://b.example/salt"),
            item("气象台辟谣：网传本市今夜有暴雨不实", "https://c.example/rain"),
            item("今日要闻三则", "https://d.example/plain"),
        )
        val alerts = AnomalyAlertRuleBuilder.buildDeterministicAnomalyAlerts(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.DEBUNK }
        assertEquals(3, groups.size)
        assertEquals(
            setOf(
                "本批出现「教师工资减半」辟谣",
                "本批出现「碘盐可防辐射」辟谣",
                "本批出现「本市今夜有暴雨」辟谣",
            ),
            groups.map { it.text }.toSet(),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = emptyList(),
            incoming = groups,
            feedItems = items,
            readSignatures = emptySet(),
            nowMs = 1_740_960_000_000L,
        )
        assertEquals(3, merged.size)
    }

    @Test
    fun differentReversalsBecomeNamedGroups() {
        assertEquals("决赛最后一分钟", AnomalyReversalTitlePolicy.matterOf("决赛最后一分钟出现大反转"))
        assertEquals(
            "阿里加速转向国产算力的核心逻辑",
            AnomalyReversalTitlePolicy.matterOf("阿里加速转向国产算力的核心逻辑，被严重误读了"),
        )
        val match = item("决赛最后一分钟出现大反转", "https://sports.example/final")
        val chip = item("阿里加速转向国产算力的核心逻辑，被严重误读了", "https://tech.example/chip")
        val filler = item("今日要闻三则", "https://example.com/plain")
        val items = listOf(match, chip, filler)
        val alerts = AnomalyAlertRuleBuilder.buildDeterministicAnomalyAlerts(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.REVERSAL }
        assertEquals(
            setOf("本批出现「决赛最后一分钟」反转", "本批出现「阿里加速转向国产算力⋯」反转"),
            groups.map { it.text }.toSet(),
        )
        assertEquals(setOf(listOf(match.link), listOf(chip.link)), groups.map { it.evidenceLinks }.toSet())
        assertTrue(groups.any { it.searchQuery == "阿里加速转向国产算力的核心逻辑" })
    }

    @Test
    fun hedgedClaimsStillBecomeGroups() {
        val vaccine = item("疾控中心辟谣：网传某疫苗可能致癌不实", "https://a.example/vaccine")
        val quake = item("本市疑似地震的说法出现反转", "https://b.example/quake")
        val filler = item("今日要闻三则", "https://c.example/plain")
        val items = listOf(vaccine, quake, filler)
        val alerts = AnomalyAlertRuleBuilder.buildDeterministicAnomalyAlerts(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        assertTrue(alerts.any { it.kind == AnomalyAlert.Kind.DEBUNK && it.text == "本批出现「某疫苗可能致癌」辟谣" })
        assertTrue(alerts.any { it.kind == AnomalyAlert.Kind.REVERSAL && it.evidenceLinks == listOf(quake.link) })
    }

    @Test
    fun webResultMustDebunkTheSameClaim() {
        val query = "教师工资减半 辟谣"
        val alliance = WebSearchResult(
            title = "西北网络辟谣联盟正式启动",
            url = "http://m.cnwest.com/sxxw/a/2026/12/16/23493615.html",
            snippet = "西北网络辟谣联盟在西安启动",
        )
        val sameClaim = WebSearchResult(
            title = "省教育厅辟谣网传教师工资减半不实",
            url = "https://example.com/same",
            snippet = "针对网传教师工资减半的说法",
        )
        val sameWordsOnly = WebSearchResult(
            title = "教师工资减半方案进入讨论",
            url = "https://example.com/talk",
            snippet = "教师工资减半尚未形成决定",
        )
        assertFalse(AnomalyEvidenceTextPolicy.matchesDebunkClaim(query, alliance))
        assertFalse(AnomalyEvidenceTextPolicy.matchesDebunkClaim(query, sameWordsOnly))
        assertTrue(AnomalyEvidenceTextPolicy.matchesDebunkClaim(query, sameClaim))
    }

    private fun item(title: String, link: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "",
        source = "测试来源",
    )
}
