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
        assertTrue(AnomalyAlertRuleBuilder.candidates(items, summary).isEmpty())
    }

    @Test
    fun differentClaimsStayInDifferentGroupsAndSearchTheClaim() {
        val wage = item("教育部辟谣：网传教师工资减半不实", "https://example.com/wage")
        val salt = item("市卫健委辟谣碘盐可防辐射", "https://example.com/salt")
        val alliance = item("西北网络辟谣联盟在西安启动", "https://www.chinanews.com.cn/a")
        val filler = item("今日要闻三则", "https://example.com/plain")
        val items = listOf(wage, salt, alliance, filler)
        val alerts = AnomalyAlertRuleBuilder.candidates(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.DEBUNK }
        assertEquals(setOf(listOf(wage.link), listOf(salt.link)), groups.map { it.links() }.toSet())
        assertEquals(
            setOf("教师工资减半", "碘盐可防辐射"),
            groups.map { it.seed }.toSet(),
        )
        assertTrue(groups.any { it.searchQuery == "教师工资减半 辟谣" })
        assertTrue(groups.any { it.searchQuery == "碘盐可防辐射 辟谣" })
        assertTrue(groups.none { alliance.link in it.links() })
    }

    @Test
    fun threeDebunkClaimsAllBecomeGroups() {
        val items = listOf(
            item("教育部辟谣：网传教师工资减半不实", "https://a.example/wage"),
            item("市卫健委辟谣碘盐可防辐射", "https://b.example/salt"),
            item("气象台辟谣：网传本市今夜有暴雨不实", "https://c.example/rain"),
            item("今日要闻三则", "https://d.example/plain"),
        )
        val alerts = AnomalyAlertRuleBuilder.candidates(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.DEBUNK }
        assertEquals(3, groups.size)
        assertEquals(
            setOf(
                "教师工资减半",
                "碘盐可防辐射",
                "本市今夜有暴雨",
            ),
            groups.map { it.seed }.toSet(),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = emptyList(),
            incoming = AnomalyAlertRuleBuilder.alerts(groups, groups.indices.associateWith { groups[it].seed }),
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
        val alerts = AnomalyAlertRuleBuilder.candidates(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        val groups = alerts.filter { it.kind == AnomalyAlert.Kind.REVERSAL }
        assertEquals(
            setOf("决赛最后一分钟", "阿里加速转向国产算力的核心逻辑"),
            groups.map { it.seed }.toSet(),
        )
        assertEquals(setOf(listOf(match.link), listOf(chip.link)), groups.map { it.links() }.toSet())
        assertTrue(groups.any { it.searchQuery == "阿里加速转向国产算力的核心逻辑" })
    }

    @Test
    fun reversalMatterStopsAtClauseNextToKeyword() {
        val title = "索尼撤回对腾龙的收购提案，原计划将其收购为全资子公司"
        assertEquals("对腾龙的收购提案", AnomalyReversalTitlePolicy.matterOf(title))
        val tamron = item(title, "https://www.ithome.com/1/045/375.htm")
        val group = buildGroups(listOf(tamron) + fillers()).single { it.kind == AnomalyAlert.Kind.REVERSAL }
        assertEquals("对腾龙的收购提案", group.seed)
        assertEquals("对腾龙的收购提案", group.searchQuery)
    }

    @Test
    fun debunkClaimDropsQuotesAndHearsayNoun() {
        val title = "追觅回应供应商欠款、员工工资传言：“200亿欠款”消息不实，将依法依规履行支付义务"
        assertEquals("200亿欠款", AnomalyReversalTitlePolicy.claimOf(title))
        val dreame = item(title, "https://www.ithome.com/1/045/400.htm")
        val group = buildGroups(listOf(dreame) + fillers()).single { it.kind == AnomalyAlert.Kind.DEBUNK }
        assertEquals("200亿欠款", group.seed)
    }

    @Test
    fun digestTitleUsesOnlyTheStoryWithReversalWording() {
        val title = "早报｜京东公布年终奖，采销平均26薪/苹果专利探索电致变色实现可变光圈/Plaud否认退出中国市场传闻"
        assertEquals("退出中国市场传闻", AnomalyReversalTitlePolicy.matterOf(title))
        val digest = item(title, "https://www.ifanr.com/1704652")
        val groups = buildGroups(listOf(digest) + fillers()).filter { it.kind == AnomalyAlert.Kind.REVERSAL }
        assertEquals(listOf("退出中国市场传闻"), groups.map { it.seed })
        assertFalse(groups.any { it.seed.contains("采销") || it.seed.contains("年终奖") })
        val stale = AnomalyAlert(
            text = "本批出现「京东采销年终奖平均26薪」反转",
            kind = AnomalyAlert.Kind.REVERSAL,
            evidenceLinks = listOf(digest.link),
            signature = "stale-jd",
            seed = "采销平均26薪/苹果专利探索电致变色实现可变光圈",
        )
        assertTrue(
            liveAnomalyAlerts(
                alerts = listOf(stale),
                feedItems = listOf(digest) + fillers(),
                readSignatures = emptySet(),
                nowMs = 1_740_960_000_000L,
            ).isEmpty(),
        )
    }

    @Test
    fun reversalMatterKeepsQuotesInPairs() {
        assertEquals("“大规模裁员30%”传闻", AnomalyReversalTitlePolicy.matterOf("某公司否认“大规模裁员30%”传闻"))
        assertEquals("涨价，停产", AnomalyReversalTitlePolicy.claimOf("辟谣：“涨价，停产”说法不实"))
    }

    @Test
    fun debunkClaimStopsAtFirstClause() {
        assertEquals(
            "教师工资减半",
            AnomalyReversalTitlePolicy.claimOf("教育部辟谣：网传教师工资减半，系谣言"),
        )
        assertEquals(
            "本市今夜有暴雨",
            AnomalyReversalTitlePolicy.claimOf("气象台辟谣：近日，网传本市今夜有暴雨不实"),
        )
    }

    @Test
    fun sameEvidenceUnderNewSignatureKeepsOneGroup() {
        val tamron = item("索尼撤回对腾龙的收购提案，原计划将其收购为全资子公司", "https://www.ithome.com/1/045/375.htm")
        val incoming = AnomalyAlertRuleBuilder.alerts(buildGroups(listOf(tamron) + fillers()), mapOf(0 to "索尼收购腾龙"))
        fun mergedWith(previousText: String) = mergeInboxTriageAnomalyAlerts(
            previous = listOf(incoming.single().copy(text = previousText, signature = "legacy-signature")),
            incoming = incoming,
            feedItems = listOf(tamron),
            readSignatures = emptySet(),
            nowMs = 1_740_960_000_000L,
        )
        // 旧组主题合格就认回旧组；主题残缺的旧组撤掉，由新组顶上，两种都只留一组。
        assertEquals("legacy-signature", mergedWith("本批出现「索尼收购腾龙提案」反转").single().signature)
        assertEquals(incoming, mergedWith("本批出现「对腾龙的收购提案，原⋯」反转"))
    }

    @Test
    fun hedgedClaimsStillBecomeGroups() {
        val vaccine = item("疾控中心辟谣：网传某疫苗可能致癌不实", "https://a.example/vaccine")
        val quake = item("本市疑似地震的说法出现反转", "https://b.example/quake")
        val filler = item("今日要闻三则", "https://c.example/plain")
        val items = listOf(vaccine, quake, filler)
        val alerts = AnomalyAlertRuleBuilder.candidates(
            items,
            AnomalyStatsEngine().computeSummary(items),
        )
        assertTrue(alerts.any { it.kind == AnomalyAlert.Kind.DEBUNK && it.seed == "某疫苗可能致癌" })
        assertTrue(alerts.any { it.kind == AnomalyAlert.Kind.REVERSAL && it.links() == listOf(quake.link) })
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

    /** 规则引擎每批至少 [AnomalyAlertConstraints.MIN_BATCH_SIZE] 条，补无关资讯凑批。 */
    private fun fillers() = listOf(
        item("今日要闻三则", "https://example.com/plain"),
        item("本周天气预报", "https://example.com/weather"),
    )

    private fun AnomalyTopicCandidate.links() = evidence.map { it.link }

    private fun buildGroups(items: List<FeedItem>): List<AnomalyTopicCandidate> =
        AnomalyAlertRuleBuilder.candidates(items, AnomalyStatsEngine().computeSummary(items))

    private fun item(title: String, link: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "",
        source = "测试来源",
    )
}
