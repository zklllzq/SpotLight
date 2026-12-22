package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
import com.xmankevin.lightspot.data.insight.triage.buildVisibleTopicHeaps
import com.xmankevin.lightspot.data.insight.triage.prependAnomalyHeaps
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTriageHeapMergeIgnoreTest {

    private fun item(link: String) = FeedItem(
        title = link,
        link = link,
        description = "d",
        pubDate = "",
        source = "S",
    )

    private fun named(
        id: String,
        vararg links: String,
    ) = HomeTopicVisibleHeap(
        heapId = id,
        title = id,
        articles = links.map {
            HomeTopicHeapArticle(item(it), "NOW", InboxTriageHeapBucketRank.NOW)
        },
        hero = null,
        bestRank = InboxTriageHeapBucketRank.NOW,
    )

    @Test
    fun mergeMovesCardsAndHidesSource() {
        val heaps = listOf(named("a", "https://a"), named("b", "https://b"))
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(
            heaps,
            listOf(InboxTriageHeapMergeRule("a", "b")),
        )
        assertEquals(listOf("b"), merged.map { it.heapId })
        assertEquals(listOf("https://b", "https://a"), merged.single().articles.map { it.item.link })
    }

    @Test
    fun mergedArticlesResortByPubDateInsideTarget() {
        val older = epochMillisToRfc822PubDate(1_700_000_000_000L)
        val newer = epochMillisToRfc822PubDate(1_750_000_000_000L)
        fun dated(id: String, link: String, pubDate: String): HomeTopicVisibleHeap {
            val heap = named(id, link)
            return heap.copy(
                articles = heap.articles.map { article ->
                    article.copy(item = article.item.copy(pubDate = pubDate))
                },
            )
        }
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(
            listOf(
                dated("b", "https://old", older),
                dated("a", "https://new", newer),
            ),
            listOf(InboxTriageHeapMergeRule("a", "b")),
        )
        assertEquals(
            listOf("https://new", "https://old"),
            merged.single().articles.map { it.item.link },
        )
    }

    @Test
    fun forbiddenTargetsStayUnavailable() {
        val ordinary = named("a", "https://a")
        val uncat = ordinary.copy(heapId = UNCATEGORIZED_HEAP_ID, isUncategorized = true)
        val anomaly = ordinary.copy(heapId = "anomaly_x", isAnomaly = true)
        assertFalse(
            InboxTriageHeapUserPolicy.canMergeHeaps(ordinary, uncat),
        )
        assertFalse(
            InboxTriageHeapUserPolicy.canMergeHeaps(ordinary, anomaly),
        )
        assertFalse(
            InboxTriageHeapUserPolicy.canMergeHeaps(ordinary, ordinary),
        )
        assertFalse(
            InboxTriageHeapUserPolicy.canMergeHeaps(anomaly, named("b", "https://b")),
        )
    }

    @Test
    fun chainAndMultiSourceResolveToFinalTarget() {
        val heaps = listOf(
            named("a", "https://a"),
            named("b", "https://b"),
            named("c", "https://c"),
            named("d", "https://d"),
            named("e", "https://e"),
        )
        val rules = listOf(
            InboxTriageHeapMergeRule("a", "b"),
            InboxTriageHeapMergeRule("b", "c"),
            InboxTriageHeapMergeRule("d", "c"),
            InboxTriageHeapMergeRule("e", "c"),
        )
        assertEquals("c", InboxTriageHeapUserPolicy.resolveTarget("a", rules))
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(heaps, rules)
        assertEquals(listOf("c"), merged.map { it.heapId })
        assertEquals(
            setOf("https://c", "https://b", "https://a", "https://d", "https://e"),
            merged.single().articles.map { it.item.link }.toSet(),
        )
    }

    @Test
    fun laterTriageIntoSourceStillLandsOnTarget() {
        val records = listOf(
            InboxTriageHeapRecord("a", "A", listOf(InboxTriageHeapMember("https://old-a", "NOW"))),
            InboxTriageHeapRecord("b", "B", listOf(InboxTriageHeapMember("https://b", "NOW"))),
        )
        val after = InboxTriageHeapUserPolicy.applyMergesToRecords(
            records + InboxTriageHeapRecord(
                "a",
                "A",
                listOf(InboxTriageHeapMember("https://new-a", "LATER")),
            ),
            listOf(InboxTriageHeapMergeRule("a", "b")),
        )
        val collapsed = InboxTriageHeapUserPolicy.applyMergesToRecords(
            listOf(
                InboxTriageHeapRecord(
                    "a",
                    "A",
                    listOf(
                        InboxTriageHeapMember("https://old-a", "NOW"),
                        InboxTriageHeapMember("https://new-a", "LATER"),
                    ),
                ),
                InboxTriageHeapRecord("b", "B", listOf(InboxTriageHeapMember("https://b", "NOW"))),
            ),
            listOf(InboxTriageHeapMergeRule("a", "b")),
        )
        assertEquals(listOf("b"), collapsed.map { it.heapId })
        assertTrue(collapsed.single().members.any { it.link == "https://new-a" })
        assertTrue(after.none { it.heapId == "a" } || after.any { it.heapId == "b" })
    }

    @Test
    fun emptyHeapRecords_doNotShowOnlyAnomalyHeaps() {
        val alert = AnomalyAlert(
            text = AnomalyAlertText.title("芯片", AnomalyAlert.Kind.SURGE),
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://e"),
            signature = "sig",
        )
        val heaps = prependAnomalyHeaps(
            topicHeaps = emptyList(),
            alerts = listOf(alert),
            feedItems = listOf(item("https://e")),
        )
        assertTrue(heaps.isEmpty())
    }

    @Test
    fun ignoreSurgeByExtractedTopicName() {
        val text = AnomalyAlertText.title("芯片", AnomalyAlert.Kind.SURGE)
        val topic = AnomalyAlertText.extractedSurgeTopic(text)
        assertEquals("芯片", topic)
        val alert = AnomalyAlert(
            text = text,
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://e"),
            signature = "sig",
        )
        val kept = InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(alert), ignoring("芯片"))
        assertTrue(kept.isEmpty())
        val other = alert.copy(text = AnomalyAlertText.title("电池", AnomalyAlert.Kind.SURGE))
        assertEquals(1, InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(other), ignoring("芯片")).size)
    }

    @Test
    fun ignoringAClippedSurgeUsesTheWholeTopic() {
        val topic = "手机内存价格连续三个月上涨"
        val alert = AnomalyAlert(
            text = AnomalyAlertText.title(topic, AnomalyAlert.Kind.SURGE),
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://e"),
            signature = "sig",
        )
        val heap = prependAnomalyHeaps(
            topicHeaps = buildVisibleTopicHeaps(feedItems = listOf(item("https://e")), records = emptyList()),
            alerts = listOf(alert),
            feedItems = listOf(item("https://e")),
        ).firstOrNull { it.isAnomaly }
        assertEquals("本批出现「手机内存价格连续三个⋯」话题骤增", heap?.title)
        assertEquals(topic, heap?.surgeTopic)
        val rules = InboxTriageHeapUserPolicy.withIgnoredSurge(InboxTriageUserRules.Empty, heap?.surgeTopic.orEmpty())
        assertTrue(InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(alert), rules).isEmpty())
    }

    @Test
    fun ignoredSurgeStaysIgnoredWhenTheModelRewordsItsName() {
        val first = surge(topic = "手机内存涨价", seed = "内存价格上调")
        val rules = InboxTriageHeapUserPolicy.withIgnoredSurge(InboxTriageUserRules.Empty, "手机内存涨价", first.seed)
        val renamed = surge(topic = "存储芯片又贵了", seed = "内存价格上调")
        assertTrue(InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(renamed), rules).isEmpty())
        val other = surge(topic = "芯片出口管制", seed = "出口管制收紧")
        assertEquals(1, InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(other), rules).size)
        val cancelled = InboxTriageHeapUserPolicy.withoutIgnoredSurge(rules, "手机内存涨价")
        assertTrue(cancelled.ignoredSurgeSeeds.isEmpty())
        assertEquals(1, InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(renamed), cancelled).size)
    }

    @Test
    fun formerIgnoreEntryStillHidesTheRenamedSurge() {
        val renamed = surge(topic = "内存价格继续上涨", seed = "手机内存价格连续三个月上涨")
        assertTrue(InboxTriageHeapUserPolicy.filterIgnoredSurges(listOf(renamed), ignoring("手机内存价格连续三个⋯")).isEmpty())
    }

    private fun surge(topic: String, seed: String) = AnomalyAlert(
        text = AnomalyAlertText.title(topic, AnomalyAlert.Kind.SURGE),
        kind = AnomalyAlert.Kind.SURGE,
        evidenceLinks = listOf("https://e"),
        signature = "sig",
        seed = seed,
    )

    private fun ignoring(topic: String) = InboxTriageUserRules(ignoredSurgeTopics = listOf(topic))

    @Test
    fun cancelIgnoreDoesNotInventEmptySurge() {
        val rules = InboxTriageHeapUserPolicy.withoutIgnoredSurge(
            InboxTriageUserRules(ignoredSurgeTopics = listOf("芯片")),
            "芯片",
        )
        assertTrue(rules.ignoredSurgeTopics.isEmpty())
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(item("https://e")),
            records = emptyList(),
        )
        assertTrue(heaps.none { it.isAnomaly })
    }

    @Test
    fun cycleDoesNotDropSource() {
        val rules = listOf(
            InboxTriageHeapMergeRule("a", "b"),
            InboxTriageHeapMergeRule("b", "a"),
        )
        assertEquals("a", InboxTriageHeapUserPolicy.resolveTarget("a", rules))
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(
            listOf(named("a", "https://a"), named("b", "https://b")),
            rules,
        )
        assertEquals(setOf("a", "b"), merged.map { it.heapId }.toSet())
    }

    @Test
    fun withMergeRejectsUncategorizedAndSelf() {
        assertNull(
            InboxTriageHeapUserPolicy.withMerge(
                InboxTriageUserRules.Empty,
                sourceId = "a",
                targetId = UNCATEGORIZED_HEAP_ID,
                sourceIsAnomaly = false,
                targetIsAnomaly = false,
                sourceIsUncategorized = false,
                targetIsUncategorized = true,
                sourceTitle = "A",
                targetTitle = "未分类",
            ),
        )
        assertNull(
            InboxTriageHeapUserPolicy.withMerge(
                InboxTriageUserRules.Empty,
                sourceId = "a",
                targetId = "a",
                sourceIsAnomaly = false,
                targetIsAnomaly = false,
                sourceIsUncategorized = false,
                targetIsUncategorized = false,
                sourceTitle = "A",
                targetTitle = "A",
            ),
        )
    }

    @Test
    fun withMerge_storesBothTitles() {
        val rules = InboxTriageHeapUserPolicy.withMerge(
            InboxTriageUserRules.Empty,
            sourceId = "huawei-zj",
            targetId = "huawei-car",
            sourceIsAnomaly = false,
            targetIsAnomaly = false,
            sourceIsUncategorized = false,
            targetIsUncategorized = false,
            sourceTitle = " 华为智驾 ",
            targetTitle = "华为汽车",
        )
        assertEquals(
            InboxTriageHeapMergeRule("huawei-zj", "huawei-car", "华为智驾", "华为汽车"),
            rules?.merges?.single(),
        )
    }

    private fun titled(id: String, title: String, vararg links: String) = named(id, *links).copy(title = title)

    @Test
    fun fullRerun_newIdsSameTitles_mergeStillApplies() {
        val rule = InboxTriageHeapMergeRule("huawei-zj", "huawei-car", "华为智驾", "华为汽车")
        val afterRerun = listOf(
            titled("t-华为智驾", "华为智驾", "https://zj"),
            titled("t-华为汽车", "华为汽车", "https://car"),
            titled("t-other", "其它议题", "https://other"),
        )
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(afterRerun, listOf(rule))
        assertEquals(listOf("t-华为汽车", "t-other"), merged.map { it.heapId })
        assertEquals(setOf("https://car", "https://zj"), merged.first().articles.map { it.item.link }.toSet())

        val records = InboxTriageHeapUserPolicy.applyMergesToRecords(
            listOf(
                InboxTriageHeapRecord("t-华为智驾", "华为智驾", listOf(InboxTriageHeapMember("https://zj", "NOW"))),
                InboxTriageHeapRecord("t-华为汽车", "华为汽车", listOf(InboxTriageHeapMember("https://car", "LATER"))),
            ),
            listOf(rule),
        )
        assertEquals(listOf("t-华为汽车"), records.map { it.heapId })
        assertEquals(setOf("https://car", "https://zj"), records.single().members.map { it.link }.toSet())
    }

    @Test
    fun bind_prefersId_fallsBackToTitle_andLeavesUnmatchedRuleInert() {
        val heaps = listOf("a" to "甲", "t-乙" to "乙")
        val rules = listOf(
            InboxTriageHeapMergeRule("a", "old-b", "改过名的甲", "乙"),
            InboxTriageHeapMergeRule("gone", "a", "消失的组", "甲"),
        )
        val bound = InboxTriageHeapUserPolicy.bindMergesToHeaps(rules, heaps)
        assertEquals(InboxTriageHeapMergeRule("a", "t-乙", "改过名的甲", "乙"), bound[0])
        assertEquals(rules[1], bound[1])
        val unchanged = listOf(InboxTriageHeapMergeRule("a", "t-乙", "甲", "乙"))
        assertSame(unchanged, InboxTriageHeapUserPolicy.bindMergesToHeaps(unchanged, heaps))
        val merged = InboxTriageHeapUserPolicy.applyMergesToVisible(
            listOf(titled("a", "甲", "https://a"), titled("t-乙", "乙", "https://b")),
            rules,
        )
        assertEquals(listOf("t-乙"), merged.map { it.heapId })
    }

    @Test
    fun withRuleTitles_fillsBlankTitlesFromSameIdHeap_only() {
        val heaps = listOf(
            InboxTriageHeapRecord("a", "甲", listOf(InboxTriageHeapMember("https://a", "NOW"))),
            InboxTriageHeapRecord("b", "乙", listOf(InboxTriageHeapMember("https://b", "NOW"))),
        )
        val legacy = listOf(
            InboxTriageHeapMergeRule("a", "b"),
            InboxTriageHeapMergeRule("a", "gone"),
            InboxTriageHeapMergeRule("b", "a", "自定乙", "自定甲"),
        )
        val filled = InboxTriageHeapUserPolicy.withRuleTitles(legacy, heaps)
        assertEquals(
            listOf(
                InboxTriageHeapMergeRule("a", "b", "甲", "乙"),
                InboxTriageHeapMergeRule("a", "gone", "甲", ""),
                InboxTriageHeapMergeRule("b", "a", "自定乙", "自定甲"),
            ),
            filled,
        )
        val done = listOf(InboxTriageHeapMergeRule("a", "b", "甲", "乙"))
        assertSame(done, InboxTriageHeapUserPolicy.withRuleTitles(done, heaps))
    }

    @Test
    fun withTitlesFrom_copiesTitlesFromAuthoritativeRule() {
        val mirror = listOf(InboxTriageHeapMergeRule("a", "b"), InboxTriageHeapMergeRule("c", "d"))
        val authority = listOf(InboxTriageHeapMergeRule("a", "b", "甲", "乙"))
        assertEquals(
            listOf(InboxTriageHeapMergeRule("a", "b", "甲", "乙"), InboxTriageHeapMergeRule("c", "d")),
            InboxTriageHeapUserPolicy.withTitlesFrom(mirror, authority),
        )
        assertSame(authority, InboxTriageHeapUserPolicy.withTitlesFrom(authority, authority))
    }
}
