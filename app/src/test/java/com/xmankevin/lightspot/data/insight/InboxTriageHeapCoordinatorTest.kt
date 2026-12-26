package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.mergeInboxTriageAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.buildVisibleTopicHeaps
import com.xmankevin.lightspot.data.insight.triage.heapsInDisplayedOrder
import com.xmankevin.lightspot.data.insight.triage.orderHeapRecordsToMatchHeaps
import com.xmankevin.lightspot.data.insight.triage.realignNamedHeapsAfterMembershipChange
import com.xmankevin.lightspot.data.insight.triage.heapScrollAnchorAfterRerun
import com.xmankevin.lightspot.data.insight.triage.homeAiHeapHeaderLazyIndex
import com.xmankevin.lightspot.data.insight.triage.inboxTriageBucketDisplayLabel
import com.xmankevin.lightspot.data.insight.triage.isHeapArticleOpenable
import com.xmankevin.lightspot.data.insight.triage.leftoverItemMatchesHeapTitle
import com.xmankevin.lightspot.data.insight.triage.mergeInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.triage.prependAnomalyHeaps
import com.xmankevin.lightspot.data.insight.triage.sliceVisibleTopicHeaps
import com.xmankevin.lightspot.data.insight.triage.previewArticles
import com.xmankevin.lightspot.data.insight.triage.shouldShowMoreCard
class InboxTriageHeapCoordinatorTest {

    private val fixedNowMs = 1_740_960_000_000L
    private val dayMs = 24L * 60L * 60L * 1000L

    private fun item(
        link: String,
        title: String = link,
        source: String = "S",
        imageUrl: String? = null,
        pubDate: String = "",
    ) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = pubDate,
        source = source,
        imageUrl = imageUrl,
    )

    private fun dated(link: String, offsetMs: Long, title: String = link) = item(
        link = link,
        title = title,
        pubDate = epochMillisToRfc822PubDate(fixedNowMs + offsetMs),
    )

    private fun ordinaryHeap(item: FeedItem) = HomeTopicVisibleHeap(
        heapId = "evt-named",
        title = "议题甲",
        articles = listOf(HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW)),
        hero = null,
        bestRank = InboxTriageHeapBucketRank.NOW,
    )

    @Test
    fun mixedHeap_threeDayOldNowSinksBelowTodaySkip() {
        val oldNow = dated("https://old-now", offsetMs = -3 * dayMs, title = "三天前")
        val newSkip = dated("https://new-skip", offsetMs = -3_600_000L, title = "今天")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(oldNow, newSkip),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-mix",
                    title = "混档议题",
                    members = listOf(
                        InboxTriageHeapMember(oldNow.link, "NOW"),
                        InboxTriageHeapMember(newSkip.link, "SKIP"),
                    ),
                ),
            ),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("evt-mix"), heaps.map { it.heapId })
        assertEquals(InboxTriageHeapBucketRank.NOW, heaps.single().bestRank)
        assertEquals(listOf(newSkip.link, oldNow.link), heaps.single().articles.map { it.item.link })
    }

    @Test
    fun mixedHeap_freshNowStillLeadsOlderLaterAndSkip() {
        val freshNow = dated("https://fresh-now", offsetMs = -1_800_000L)
        val dayOldLater = dated("https://day-old-later", offsetMs = -dayMs)
        val twoDayOldSkip = dated("https://two-day-skip", offsetMs = -2 * dayMs)
        val heap = buildVisibleTopicHeaps(
            feedItems = listOf(twoDayOldSkip, dayOldLater, freshNow),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-fresh",
                    title = "新鲜议题",
                    members = listOf(
                        InboxTriageHeapMember(twoDayOldSkip.link, "SKIP"),
                        InboxTriageHeapMember(dayOldLater.link, "LATER"),
                        InboxTriageHeapMember(freshNow.link, "NOW"),
                    ),
                ),
            ),
            nowMs = fixedNowMs,
        ).single()
        assertEquals(
            listOf(freshNow.link, dayOldLater.link, twoDayOldSkip.link),
            heap.articles.map { it.item.link },
        )
    }

    @Test
    fun mergeImportedHeaps_localWinsAndNewGroupsAppend() {
        val local = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-a",
                title = "议题甲",
                members = listOf(InboxTriageHeapMember("https://shared", "NOW")),
            ),
        )
        val imported = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-other-id",
                title = "议题甲",
                members = listOf(
                    InboxTriageHeapMember("https://shared", "SKIP"),
                    InboxTriageHeapMember("https://only-imported", "LATER"),
                ),
            ),
            InboxTriageHeapRecord(
                heapId = "evt-b",
                title = "议题乙",
                members = listOf(InboxTriageHeapMember("https://b", "NOW")),
            ),
            InboxTriageHeapRecord(
                heapId = "evt-dup",
                title = "全是本地已有",
                members = listOf(InboxTriageHeapMember("https://shared", "NOW")),
            ),
        )
        val merged = com.xmankevin.lightspot.data.insight.triage.mergeImportedInboxTriageHeapRecords(local, imported)
        assertEquals(listOf("evt-a", "evt-b"), merged.map { it.heapId })
        assertEquals("议题甲", merged.first().title)
        assertEquals(
            listOf("https://shared" to "NOW", "https://only-imported" to "LATER"),
            merged.first().members.map { it.link to it.bucket },
        )
        assertEquals(local, com.xmankevin.lightspot.data.insight.triage.mergeImportedInboxTriageHeapRecords(local, emptyList()))
    }

    @Test
    fun namedHeaps_orderByNewestArticle_notByNowRankOrInsertOrder() {
        val oldNow = dated("https://old-now", offsetMs = -3 * dayMs, title = "三天前")
        val newLater = dated("https://new-later", offsetMs = -3_600_000L, title = "今天")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(oldNow, newLater),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "old-heap",
                    title = "旧题",
                    members = listOf(InboxTriageHeapMember(oldNow.link, "NOW")),
                ),
                InboxTriageHeapRecord(
                    heapId = "new-heap",
                    title = "新题",
                    members = listOf(InboxTriageHeapMember(newLater.link, "LATER")),
                ),
            ),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("new-heap", "old-heap"), heaps.map { it.heapId })
    }

    @Test
    fun heapArticles_sameRank_newestFirst() {
        val older = dated("https://older", offsetMs = -2 * dayMs)
        val newer = dated("https://newer", offsetMs = -1_800_000L)
        val heap = buildVisibleTopicHeaps(
            feedItems = listOf(older, newer),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "same-rank",
                    title = "同档",
                    members = listOf(
                        InboxTriageHeapMember(older.link, "NOW"),
                        InboxTriageHeapMember(newer.link, "NOW"),
                    ),
                ),
            ),
            nowMs = fixedNowMs,
        ).single()
        assertEquals(listOf(newer.link, older.link), heap.articles.map { it.item.link })
    }

    @Test
    fun leftoverUncategorized_canBeSuppressedBeforeRestore() {
        val named = item("https://named")
        val loose = item("https://loose")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(named, loose),
            records = emptyList(),
            includeUncategorizedLeftover = false,
        )
        assertTrue(heaps.isEmpty())
    }

    @Test
    fun uncategorized_isSingleHeap() {
        val named = item("https://named")
        val loose = item("https://loose")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(named, loose),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-a",
                    title = "议题甲",
                    members = listOf(InboxTriageHeapMember(named.link, "NOW")),
                ),
            ),
        )
        assertEquals(listOf("evt-a", UNCATEGORIZED_HEAP_ID), heaps.map { it.heapId })
        assertEquals(listOf(loose.link), heaps.last().articles.map { it.item.link })
        assertTrue(heaps.last().isUncategorized)
    }

    @Test
    fun preserveRecordOrder_restoresPersistedUncategorizedMembers() {
        val named = item("https://named")
        val leftover = item("https://loose")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(named, leftover, item("https://later-not-in-record")),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-a",
                    title = "议题甲",
                    members = listOf(InboxTriageHeapMember(named.link, "NOW")),
                ),
                InboxTriageHeapRecord(
                    heapId = UNCATEGORIZED_HEAP_ID,
                    title = "未分类",
                    members = listOf(InboxTriageHeapMember(leftover.link, "SKIP")),
                ),
            ),
            includeUncategorizedLeftover = false,
            preserveRecordOrder = true,
        )
        assertEquals(listOf("evt-a", UNCATEGORIZED_HEAP_ID), heaps.map { it.heapId })
        assertEquals(listOf(leftover.link), heaps.last().articles.map { it.item.link })
    }

    @Test
    fun noCover_doesNotKeepEmptyHeroFrame() {
        val a = item("https://a")
        val b = item("https://b")
        val heap = buildVisibleTopicHeaps(
            feedItems = listOf(a, b),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-text",
                    title = "无封面",
                    members = listOf(
                        InboxTriageHeapMember(a.link, "NOW"),
                        InboxTriageHeapMember(b.link, "LATER"),
                    ),
                ),
            ),
        ).single()
        assertNull(heap.hero)
        assertEquals(listOf(a.link, b.link), heap.articles.map { it.item.link })
    }

    @Test
    fun firstCover_becomesHero() {
        val text = item("https://text")
        val cover = item("https://cover", imageUrl = "https://img/cover.jpg")
        val heap = buildVisibleTopicHeaps(
            feedItems = listOf(text, cover),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-cover",
                    title = "有图",
                    members = listOf(
                        InboxTriageHeapMember(text.link, "NOW"),
                        InboxTriageHeapMember(cover.link, "LATER"),
                    ),
                ),
            ),
        ).single()
        assertEquals(cover.link, heap.hero?.link)
    }

    @Test
    fun slice_doesNotMutateUnfilteredHeaps() {
        val keep = item("https://keep", source = "A")
        val drop = item("https://drop", source = "B")
        val original = buildVisibleTopicHeaps(
            feedItems = listOf(keep, drop),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-src",
                    title = "来源混",
                    members = listOf(
                        InboxTriageHeapMember(keep.link, "NOW"),
                        InboxTriageHeapMember(drop.link, "SKIP"),
                    ),
                ),
            ),
        )
        val snapshot = original.map { it.copy(articles = it.articles.toList()) }
        val sliced = sliceVisibleTopicHeaps(original, keep = { it.source == "A" })
        assertEquals(listOf(keep.link), sliced.single().articles.map { it.item.link })
        assertEquals(
            snapshot.single().articles.map { it.item.link },
            original.single().articles.map { it.item.link },
        )
        val restored = sliceVisibleTopicHeaps(original, keep = { true })
        assertEquals(listOf(keep.link, drop.link), restored.single().articles.map { it.item.link })
    }

    @Test
    fun filterEmptiesHeap_hidesIt() {
        val onlyB = item("https://b", source = "B")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(onlyB),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-b",
                    title = "只剩B",
                    members = listOf(InboxTriageHeapMember(onlyB.link, "NOW")),
                ),
            ),
        )
        val sliced = sliceVisibleTopicHeaps(heaps, keep = { it.source == "A" })
        assertTrue(sliced.isEmpty())
    }

    @Test
    fun filterKeepsAnomalyGroupAndDropsUnmatchedArticlesNotExternalLinks() {
        val matched = item("https://keep.example/a", source = "新源")
        val dropped = item("https://drop.example/b", source = "旧源")
        val heap = HomeTopicVisibleHeap(
            heapId = "anomaly_sig",
            title = "「芯片」话题骤增",
            articles = listOf(
                HomeTopicHeapArticle(matched, "NOW", InboxTriageHeapBucketRank.NOW),
                HomeTopicHeapArticle(dropped, "NOW", InboxTriageHeapBucketRank.NOW),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
            anomalySignature = "sig",
            anomalyEvidence = listOf(
                AnomalyAlert.EvidenceSource(
                    host = "drop.example",
                    title = "没筛中的报道",
                    url = dropped.link,
                    cachedArticleLink = dropped.link,
                ),
                AnomalyAlert.EvidenceSource(
                    host = "wire.example",
                    title = "外部报道",
                    url = "https://wire.example/story",
                ),
            ),
        )
        val sliced = sliceVisibleTopicHeaps(listOf(heap), keep = { it.source == "新源" })
        val kept = sliced.single()
        assertTrue(kept.isAnomaly)
        assertEquals(listOf(matched.link), kept.articles.map { it.item.link })
        assertEquals(listOf("https://wire.example/story"), kept.anomalyEvidence.map { it.url })
        val hidden = sliceVisibleTopicHeaps(listOf(heap), keep = { it.source == "没有" })
        assertTrue(hidden.isEmpty())
    }

    @Test
    fun filteredHero_promotesNextVisibleRow() {
        val hero = item("https://hero", source = "A", imageUrl = "https://img/h.jpg")
        val row = item("https://row", source = "B", imageUrl = "https://img/r.jpg")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(hero, row),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-hero",
                    title = "换大图",
                    members = listOf(
                        InboxTriageHeapMember(hero.link, "NOW"),
                        InboxTriageHeapMember(row.link, "LATER"),
                    ),
                ),
            ),
        )
        assertEquals(hero.link, heaps.single().hero?.link)
        val sliced = sliceVisibleTopicHeaps(heaps, keep = { it.source == "B" })
        assertEquals(row.link, sliced.single().hero?.link)
    }

    @Test
    fun anomalyHeaps_keepEveryLiveGroup_andSitInFront() {
        val named = item("https://named")
        val ev1 = item("https://ev1", imageUrl = "https://img/1.jpg")
        val ev2 = item("https://ev2")
        val ev3 = item("https://ev3")
        val heaps = prependAnomalyHeaps(
            topicHeaps = buildVisibleTopicHeaps(
                feedItems = listOf(named, ev1, ev2, ev3),
                records = listOf(
                    InboxTriageHeapRecord(
                        heapId = "evt-a",
                        title = "议题甲",
                        members = listOf(InboxTriageHeapMember(named.link, "NOW")),
                    ),
                ),
            ),
            alerts = listOf(
                alert("sig-a", "「美联储降息」话题骤增", listOf(ev1.link)),
                alert("sig-b", "「芯片出口管制」话题骤增", listOf(ev2.link)),
                alert("sig-c", "「泽连斯基访美」话题骤增", listOf(ev3.link)),
            ),
            feedItems = listOf(named, ev1, ev2, ev3),
        )
        assertEquals(3, heaps.count { it.isAnomaly })
        assertEquals(
            listOf("anomaly_sig-a", "anomaly_sig-b", "anomaly_sig-c", "evt-a", UNCATEGORIZED_HEAP_ID),
            heaps.map { it.heapId },
        )
        assertEquals("本批出现「美联储降息」话题骤增", heaps.first().title)
        assertEquals(ev1.link, heaps.first().hero?.link)
    }

    @Test
    fun anomalyHeaps_rewriteMixedEnglishSurgeTitle() {
        val ev1 = item("https://ev1", imageUrl = "https://img/1.jpg")
        val heaps = prependAnomalyHeaps(
            topicHeaps = listOf(ordinaryHeap(item("https://named"))),
            alerts = listOf(
                AnomalyAlert(
                    text = "one 话题骤增，美联储降息",
                    kind = AnomalyAlert.Kind.SURGE,
                    evidenceLinks = listOf(ev1.link),
                    signature = "sig-surge",
                ),
            ),
            feedItems = listOf(ev1, item("https://named")),
        )
        val surge = heaps.first { it.isAnomaly }
        assertEquals("本批出现「美联储降息」话题骤增", surge.title)
        assertTrue(surge.isAnomaly)
    }

    @Test
    fun anomalyHeaps_hideReadSignature() {
        val ev1 = item("https://ev1")
        val heaps = prependAnomalyHeaps(
            topicHeaps = emptyList(),
            alerts = listOf(
                AnomalyAlert(
                    text = "「美联储降息」话题骤增",
                    kind = AnomalyAlert.Kind.SURGE,
                    evidenceLinks = listOf(ev1.link),
                    signature = "sig-read",
                ),
            ),
            feedItems = listOf(ev1),
            readSignatures = setOf("sig-read"),
        )
        assertTrue(heaps.none { it.isAnomaly })
    }

    @Test
    fun anomalyHeaps_dropSourceConcentrationKind() {
        val fresh = dated("https://fresh", offsetMs = -1L * 60L * 60L * 1000L)
        val heaps = prependAnomalyHeaps(
            topicHeaps = listOf(ordinaryHeap(item("https://named"))),
            alerts = listOf(
                AnomalyAlert(
                    text = "某来源来源集中报道",
                    kind = AnomalyAlert.Kind.BREAKING,
                    evidenceLinks = listOf(fresh.link),
                    signature = "sig-source",
                ),
            ),
            feedItems = listOf(fresh, item("https://named")),
            nowMs = fixedNowMs,
        )
        assertTrue(heaps.none { it.isAnomaly })
    }

    @Test
    fun anomalyHeaps_dropOnlyGroupWhoseNewestArticleIsOver24h() {
        val stale = dated("https://stale", offsetMs = -25L * 60L * 60L * 1000L)
        val fresh = dated("https://fresh", offsetMs = -3L * 60L * 60L * 1000L)
        val named = item("https://named")
        val heaps = prependAnomalyHeaps(
            topicHeaps = listOf(ordinaryHeap(named)),
            alerts = listOf(
                AnomalyAlert(
                    text = "「芯片出口管制」话题骤增",
                    kind = AnomalyAlert.Kind.SURGE,
                    evidenceLinks = listOf(stale.link),
                    signature = "sig-stale",
                ),
                AnomalyAlert(
                    text = "「美联储降息」话题骤增",
                    kind = AnomalyAlert.Kind.SURGE,
                    evidenceLinks = listOf(fresh.link),
                    signature = "sig-fresh",
                ),
            ),
            feedItems = listOf(stale, fresh, named),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("anomaly_sig-fresh"), heaps.filter { it.isAnomaly }.map { it.heapId })
    }

    @Test
    fun mergeAnomalyAlerts_emptyIncomingKeepsPreviousUnexpired() {
        val fresh = dated("https://fresh", offsetMs = -3L * 60L * 60L * 1000L)
        val previous = listOf(
            AnomalyAlert(
                text = "「芯片出口管制」话题骤增",
                kind = AnomalyAlert.Kind.SURGE,
                evidenceLinks = listOf(fresh.link),
                signature = "sig-keep",
            ),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = previous,
            incoming = emptyList(),
            feedItems = listOf(fresh),
            readSignatures = emptySet(),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("sig-keep"), merged.map { it.signature })
    }

    @Test
    fun mergeAnomalyAlerts_doesNotDropSiblingWhenOneIsRead() {
        val a = dated("https://a", offsetMs = -2L * 60L * 60L * 1000L)
        val b = dated("https://b", offsetMs = -4L * 60L * 60L * 1000L)
        val previous = listOf(
            AnomalyAlert(
                text = "「美联储降息」话题骤增",
                kind = AnomalyAlert.Kind.SURGE,
                evidenceLinks = listOf(a.link),
                signature = "sig-a",
            ),
            AnomalyAlert(
                text = "本批出现「教师工资减半」辟谣",
                kind = AnomalyAlert.Kind.DEBUNK,
                evidenceLinks = listOf(b.link),
                signature = "sig-b",
            ),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = previous,
            incoming = emptyList(),
            feedItems = listOf(a, b),
            readSignatures = setOf("sig-a"),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("sig-b"), merged.map { it.signature })
    }

    @Test
    fun mergeAnomalyAlerts_fullRerunDropsPreviousGroups() {
        val oldItem = dated("https://old", offsetMs = -2L * 60L * 60L * 1000L)
        val fresh = dated("https://fresh", offsetMs = -30L * 60L * 1000L)
        val previous = listOf(
            AnomalyAlert(
                text = "「芯片出口管制」话题骤增",
                kind = AnomalyAlert.Kind.SURGE,
                evidenceLinks = listOf(oldItem.link),
                signature = "sig-old",
            ),
        )
        val incoming = listOf(
            AnomalyAlert(
                text = "「美联储降息」话题骤增",
                kind = AnomalyAlert.Kind.SURGE,
                evidenceLinks = listOf(fresh.link),
                signature = "sig-new",
            ),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = previous,
            incoming = incoming,
            feedItems = listOf(oldItem, fresh),
            readSignatures = emptySet(),
            nowMs = fixedNowMs,
            replaceAll = true,
        )
        assertEquals(listOf("sig-new"), merged.map { it.signature })
        val cleared = mergeInboxTriageAnomalyAlerts(
            previous = previous,
            incoming = emptyList(),
            feedItems = listOf(oldItem),
            readSignatures = emptySet(),
            nowMs = fixedNowMs,
            replaceAll = true,
        )
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun mergeAnomalyAlerts_newBatchDoesNotEvictOlderGroups() {
        val oldA = dated("https://old-a", offsetMs = -2L * 60L * 60L * 1000L, title = "索尼收购腾龙反转")
        val oldB = dated("https://old-b", offsetMs = -3L * 60L * 60L * 1000L, title = "教师工资减半辟谣")
        val fresh = dated("https://fresh", offsetMs = -30L * 60L * 1000L)
        val previous = listOf(
            AnomalyAlert(
                text = "本批出现「索尼收购腾龙」反转",
                kind = AnomalyAlert.Kind.REVERSAL,
                evidenceLinks = listOf(oldA.link),
                signature = "sig-reversal",
            ),
            AnomalyAlert(
                text = "本批出现「教师工资减半」辟谣",
                kind = AnomalyAlert.Kind.DEBUNK,
                evidenceLinks = listOf(oldB.link),
                signature = "sig-debunk",
            ),
        )
        val incoming = listOf(
            AnomalyAlert(
                text = "「芯片出口管制」话题骤增",
                kind = AnomalyAlert.Kind.SURGE,
                evidenceLinks = listOf(fresh.link),
                signature = "sig-surge",
            ),
        )
        val merged = mergeInboxTriageAnomalyAlerts(
            previous = previous,
            incoming = incoming,
            feedItems = listOf(oldA, oldB, fresh),
            readSignatures = emptySet(),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("sig-reversal", "sig-debunk", "sig-surge"), merged.map { it.signature })
    }

    @Test
    fun anomalyEvidence_outsideHomeList_isNotOpenable() {
        val onList = item("https://on")
        val named = item("https://named")
        val heap = prependAnomalyHeaps(
            topicHeaps = listOf(ordinaryHeap(named)),
            alerts = listOf(alert("sig-x", "「芯片出口管制」话题骤增", listOf("https://off", onList.link))),
            feedItems = listOf(onList, named),
        ).first { it.isAnomaly }
        assertTrue(heap.isAnomaly)
        assertEquals("本批出现「芯片出口管制」话题骤增", heap.title)
        assertNull(heap.hero)
        assertFalse(isHeapArticleOpenable(heap, "https://off"))
        assertTrue(isHeapArticleOpenable(heap, onList.link))
    }

    @Test
    fun heapScrollAnchor_firstPaint_doesNotJumpToFirstHeap() {
        val a = item("https://a")
        val next = listOf(
            HomeTopicVisibleHeap(
                heapId = "h1",
                title = "一",
                articles = listOf(HomeTopicHeapArticle(a, "NOW", InboxTriageHeapBucketRank.NOW)),
                hero = null,
                bestRank = InboxTriageHeapBucketRank.NOW,
            ),
        )
        assertNull(heapScrollAnchorAfterRerun(emptyList(), next, firstVisibleHeapId = null))
    }

    @Test
    fun heapScrollAnchor_keepsMatchByTitleWhenIdRenames() {
        val a = item("https://a")
        val before = listOf(
            HomeTopicVisibleHeap(
                heapId = "old-id",
                title = "同一议题",
                articles = listOf(HomeTopicHeapArticle(a, "NOW", InboxTriageHeapBucketRank.NOW)),
                hero = null,
                bestRank = InboxTriageHeapBucketRank.NOW,
            ),
        )
        val after = listOf(
            HomeTopicVisibleHeap(
                heapId = "new-id",
                title = "同一议题",
                articles = listOf(HomeTopicHeapArticle(a, "NOW", InboxTriageHeapBucketRank.NOW)),
                hero = null,
                bestRank = InboxTriageHeapBucketRank.NOW,
            ),
        )
        assertEquals("new-id", heapScrollAnchorAfterRerun(before, after, "old-id"))
    }

    @Test
    fun heapScrollAnchor_staysPutWhenNoMatch() {
        val a = item("https://a")
        val b = item("https://b")
        val before = listOf(
            HomeTopicVisibleHeap(
                heapId = "gone",
                title = "旧",
                articles = listOf(HomeTopicHeapArticle(a, "NOW", InboxTriageHeapBucketRank.NOW)),
                hero = null,
                bestRank = InboxTriageHeapBucketRank.NOW,
            ),
        )
        val after = listOf(
            HomeTopicVisibleHeap(
                heapId = "other",
                title = "新",
                articles = listOf(HomeTopicHeapArticle(b, "NOW", InboxTriageHeapBucketRank.NOW)),
                hero = null,
                bestRank = InboxTriageHeapBucketRank.NOW,
            ),
        )
        assertEquals("gone", heapScrollAnchorAfterRerun(before, after, "gone"))
    }

    @Test
    fun homeAiHeapHeaderLazyIndex_skipsTipSummaryAndSpacers() {
        val a = item("https://a")
        val b = item("https://b")
        val first = HomeTopicVisibleHeap(
            heapId = "h1",
            title = "一",
            articles = listOf(HomeTopicHeapArticle(a, "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        val second = HomeTopicVisibleHeap(
            heapId = "h2",
            title = "二",
            articles = listOf(HomeTopicHeapArticle(b, "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        assertEquals(
            4,
            homeAiHeapHeaderLazyIndex(
                heaps = listOf(first, second),
                heapId = "h2",
            ),
        )
    }

    @Test
    fun homeAiHeapHeaderLazyIndex_countsPreviewAndMoreCard() {
        val articles = (1..5).map { i ->
            HomeTopicHeapArticle(
                item("https://a/$i"),
                "NOW",
                InboxTriageHeapBucketRank.NOW,
            )
        }
        val first = HomeTopicVisibleHeap(
            heapId = "h1",
            title = "一",
            articles = articles,
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        val second = HomeTopicVisibleHeap(
            heapId = "h2",
            title = "二",
            articles = listOf(HomeTopicHeapArticle(item("https://b"), "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        assertEquals(3, first.previewArticles().size)
        assertTrue(first.shouldShowMoreCard())
        assertEquals(
            7,
            homeAiHeapHeaderLazyIndex(
                heaps = listOf(first, second),
                heapId = "h2",
            ),
        )
    }

    @Test
    fun prependAnomalyHeaps_timelineUrlHitsLocalArticle() {
        val local = item(
            link = "https://www.news.example/story",
            title = "本地标题",
            source = "示例来源",
            pubDate = epochMillisToRfc822PubDate(fixedNowMs - 2 * 3_600_000L),
        )
        val alert = AnomalyAlert(
            text = "「芯片出口管制」话题骤增",
            kind = AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf(local.link),
            signature = "sig-local",
            evidenceSources = listOf(
                AnomalyAlert.EvidenceSource(
                    host = "news.example",
                    title = "网页标题",
                    url = "https://news.example/story/",
                ),
            ),
            timeline = listOf(
                AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "2026-06-10",
                    summary = "网页摘要",
                    sourceHost = "news.example",
                    url = "https://news.example/story",
                ),
            ),
        )
        val heaps = prependAnomalyHeaps(
            topicHeaps = listOf(ordinaryHeap(item("https://other"))),
            alerts = listOf(alert),
            feedItems = listOf(local),
            nowMs = fixedNowMs,
        )
        val anomaly = heaps.first { it.isAnomaly }
        val point = anomaly.anomalyTimeline.single()
        assertEquals(local.link, point.cachedArticleLink)
        assertEquals("示例来源", point.cachedArticleSource)
        assertEquals(local.pubDate, point.cachedArticlePubDate)
        assertEquals(local.link, anomaly.anomalyEvidence.single().cachedArticleLink)
    }

    @Test
    fun homeAiHeapHeaderLazyIndex_countsAnomalyEvidenceChainItem() {
        val anomaly = HomeTopicVisibleHeap(
            heapId = "h1",
            title = "异常",
            articles = listOf(HomeTopicHeapArticle(item("https://a"), "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
            anomalyEvidence = listOf(
                com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EvidenceSource(
                    host = "news.cn",
                    title = "官方通报",
                    url = "https://news.cn/a",
                ),
            ),
        )
        val second = HomeTopicVisibleHeap(
            heapId = "h2",
            title = "二",
            articles = listOf(HomeTopicHeapArticle(item("https://b"), "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        // summary + 异常组标题 + 证据链（组内资讯在链里，不再另占卡片）+ spacer → 第二组标题在 4
        assertEquals(4, homeAiHeapHeaderLazyIndex(heaps = listOf(anomaly, second), heapId = "h2"))
        val onlyRepeatsTitle = anomaly.copy(
            anomalyEvidence = listOf(
                com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EvidenceSource(
                    host = "news.cn",
                    title = "异常话题骤增",
                    url = "https://news.cn/a",
                ),
            ),
        )
        assertEquals(4, homeAiHeapHeaderLazyIndex(heaps = listOf(onlyRepeatsTitle, second), heapId = "h2"))
        val noArticles = onlyRepeatsTitle.copy(articles = emptyList())
        assertEquals(3, homeAiHeapHeaderLazyIndex(heaps = listOf(noArticles, second), heapId = "h2"))
    }

    @Test
    fun anomalyHeapKeepsTheArticleBucketFromItsTopicGroup() {
        val local = item("https://www.tmtpost.com/8218607.html", title = "索尼收购腾龙反转", pubDate = epochMillisToRfc822PubDate(fixedNowMs - 3_600_000L))
        val topic = HomeTopicVisibleHeap(
            heapId = "topic",
            title = "算力",
            articles = listOf(HomeTopicHeapArticle(local, "LATER", InboxTriageHeapBucketRank.LATER)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.LATER,
        )
        val heaps = prependAnomalyHeaps(
            topicHeaps = listOf(topic),
            alerts = listOf(
                AnomalyAlert(
                    text = "本批出现「索尼收购腾龙」反转",
                    kind = AnomalyAlert.Kind.REVERSAL,
                    evidenceLinks = listOf(local.link),
                    signature = "sig-bucket",
                ),
            ),
            feedItems = listOf(local),
            nowMs = fixedNowMs,
        )
        val article = heaps.first { it.isAnomaly }.articles.single()
        assertEquals("LATER", article.bucket)
        assertEquals(InboxTriageHeapBucketRank.LATER, article.rank)
    }

    @Test
    fun inboxTriageBucketDisplayLabel_mapsNowLaterSkip() {
        assertEquals("现在读", inboxTriageBucketDisplayLabel("NOW"))
        assertEquals("现在读", inboxTriageBucketDisplayLabel("现在读"))
        assertEquals("稍后读", inboxTriageBucketDisplayLabel("LATER"))
        assertEquals("稍后读", inboxTriageBucketDisplayLabel("稍后阅读"))
        assertEquals("可跳过", inboxTriageBucketDisplayLabel("SKIP"))
    }

    @Test
    fun absorb_followedHeapTakesMatchingLeftoverFirst() {
        val leftover = item("https://fold", title = "华为发布三折叠手机今晚开售")
        val previous = listOf(
            InboxTriageHeapRecord(
                heapId = "generic",
                title = "华为发布",
                members = listOf(InboxTriageHeapMember("https://old", "NOW")),
            ),
            InboxTriageHeapRecord(
                heapId = "fold",
                title = "三折叠手机",
                members = emptyList(),
            ),
        )
        val incoming = previous
        val absorbed = absorbUncategorizedIntoIncomingHeaps(
            mergedNamed = previous,
            incomingNamed = incoming,
            leftoverItems = listOf(leftover),
            followedTitles = setOf("三折叠手机"),
        )
        val fold = absorbed.first { it.heapId == "fold" }
        val generic = absorbed.first { it.heapId == "generic" }
        assertTrue(fold.members.any { it.link == leftover.link })
        assertFalse(generic.members.any { it.link == leftover.link })
    }

    @Test
    fun mergeHeaps_sameIdOrTitle_appendsMembers_withoutDroppingOld() {
        val previous = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-a",
                title = "芯片",
                members = listOf(InboxTriageHeapMember("https://old", "NOW")),
            ),
        )
        val incoming = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-new",
                title = "芯片",
                members = listOf(InboxTriageHeapMember("https://fresh", "LATER")),
            ),
            InboxTriageHeapRecord(
                heapId = "evt-b",
                title = "新能源",
                members = listOf(InboxTriageHeapMember("https://ev", "NOW")),
            ),
        )
        val merged = mergeInboxTriageHeapRecords(previous, incoming, replaceAll = false)
        assertEquals(listOf("evt-a", "evt-b"), merged.map { it.heapId })
        assertEquals(listOf("https://old", "https://fresh"), merged[0].members.map { it.link })
        assertEquals(listOf("https://ev"), merged[1].members.map { it.link })
    }

    @Test
    fun mergeHeaps_forceReplace_dropsPrevious() {
        val previous = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-a",
                title = "芯片",
                members = listOf(InboxTriageHeapMember("https://old", "NOW")),
            ),
        )
        val incoming = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-b",
                title = "新能源",
                members = listOf(InboxTriageHeapMember("https://ev", "NOW")),
            ),
        )
        val replaced = mergeInboxTriageHeapRecords(previous, incoming, replaceAll = true)
        assertEquals(listOf("evt-b"), replaced.map { it.heapId })
    }

    @Test
    fun mergeHeaps_forceReplace_emptyIncoming_keepsPrevious() {
        val previous = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-a",
                title = "芯片",
                members = listOf(InboxTriageHeapMember("https://old", "NOW")),
            ),
        )
        val kept = mergeInboxTriageHeapRecords(previous, emptyList(), replaceAll = true)
        assertEquals(listOf("evt-a"), kept.map { it.heapId })
    }

    @Test
    fun namedHeaps_sameBand_followedBeforeUnfollowed() {
        val followed = dated("https://followed", offsetMs = -3_600_000L, title = "关注题")
        val plain = dated("https://plain", offsetMs = -1_800_000L, title = "普通题")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(followed, plain),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "plain-heap",
                    title = "普通题",
                    members = listOf(InboxTriageHeapMember(plain.link, "NOW")),
                ),
                InboxTriageHeapRecord(
                    heapId = "follow-heap",
                    title = "关注题",
                    members = listOf(InboxTriageHeapMember(followed.link, "LATER")),
                ),
            ),
            nowMs = fixedNowMs,
            followedTitles = setOf("关注题"),
        )
        assertEquals(listOf("follow-heap", "plain-heap"), heaps.map { it.heapId })
    }

    @Test
    fun namedHeaps_newerBandBeatsOlderFollowed() {
        val oldFollowed = dated("https://old-follow", offsetMs = -8 * dayMs, title = "旧关注")
        val fresh = dated("https://fresh", offsetMs = -3_600_000L, title = "新未关")
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(oldFollowed, fresh),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "old-follow",
                    title = "旧关注",
                    members = listOf(InboxTriageHeapMember(oldFollowed.link, "NOW")),
                ),
                InboxTriageHeapRecord(
                    heapId = "fresh",
                    title = "新未关",
                    members = listOf(InboxTriageHeapMember(fresh.link, "SKIP")),
                ),
            ),
            nowMs = fixedNowMs,
            followedTitles = setOf("旧关注"),
        )
        assertEquals(listOf("fresh", "old-follow"), heaps.map { it.heapId })
    }

    @Test
    fun namedHeaps_manyFollowedTopics_doNotPromoteFollow() {
        val followed = dated("https://followed", offsetMs = -4 * 60L * 60L * 1000L, title = "关注题")
        val newer = dated("https://newer", offsetMs = -3_600_000L, title = "更新题")
        val many = (1..8).map { "主题$it" }.toSet() + "关注题"
        val heaps = buildVisibleTopicHeaps(
            feedItems = listOf(followed, newer),
            records = listOf(
                InboxTriageHeapRecord(
                    heapId = "follow-heap",
                    title = "关注题",
                    members = listOf(InboxTriageHeapMember(followed.link, "NOW")),
                ),
                InboxTriageHeapRecord(
                    heapId = "new-heap",
                    title = "更新题",
                    members = listOf(InboxTriageHeapMember(newer.link, "LATER")),
                ),
            ),
            nowMs = fixedNowMs,
            followedTitles = many,
        )
        assertEquals(listOf("new-heap", "follow-heap"), heaps.map { it.heapId })
    }

    @Test
    fun absorb_movesMatchingLeftoverIntoIncomingHeap() {
        val leftover = item("https://old-chip", title = "芯片出口新规发布", source = "S")
        val incomingNew = item("https://new-chip", title = "另一篇芯片")
        val other = item("https://weather", title = "今日天气")
        val previous = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-old",
                title = "气候",
                members = listOf(InboxTriageHeapMember(other.link, "NOW")),
            ),
        )
        val incoming = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-chip",
                title = "芯片出口",
                members = listOf(InboxTriageHeapMember(incomingNew.link, "NOW")),
            ),
        )
        val merged = mergeInboxTriageHeapRecords(previous, incoming, replaceAll = false)
        val absorbed = absorbUncategorizedIntoIncomingHeaps(
            mergedNamed = merged,
            incomingNamed = incoming,
            leftoverItems = listOf(leftover, other, incomingNew),
        )
        val chip = absorbed.first { it.heapId == "evt-chip" }
        assertEquals(listOf(incomingNew.link, leftover.link), chip.members.map { it.link })
        assertFalse(absorbed.first { it.heapId == "evt-old" }.members.any { it.link == leftover.link })
    }

    @Test
    fun leftoverMatch_requiresTopicTokenOverlap() {
        val hit = item("https://hit", title = "关注人工智能监管框架")
        val miss = item("https://miss", title = "地方足球联赛赛果")
        assertTrue(leftoverItemMatchesHeapTitle(hit, "人工智能监管"))
        assertFalse(leftoverItemMatchesHeapTitle(miss, "人工智能监管"))
    }

    @Test
    fun leftoverMatch_rejectsCrossBrandAndBrandOnlyAbsorb() {
        val iphone = item("https://iphone", title = "苹果iPhone 18 Pro预售火爆")
        val mateXt = item("https://xt", title = "华为发布Mate XT 2三折叠手机")
        assertFalse(leftoverItemMatchesHeapTitle(iphone, "华为三折叠"))
        assertTrue(leftoverItemMatchesHeapTitle(mateXt, "华为三折叠"))
        assertFalse(leftoverItemMatchesHeapTitle(iphone, "华为"))
    }

    @Test
    fun membershipChange_movesOnlyHeapsWhoseSortKeyChanged() {
        val sourceBefore = namedHeap(
            "src",
            "源组",
            dated("src-new", -hourMs),
            dated("src-old", -10 * dayMs),
        )
        val sourceAfter = namedHeap("src", "源组", dated("src-old", -10 * dayMs))
        val targetBefore = namedHeap("dst", "目标", dated("dst-old", -3 * dayMs))
        val targetAfter = namedHeap(
            "dst",
            "目标",
            dated("dst-old", -3 * dayMs),
            dated("src-new", -hourMs),
        )
        val untouched = namedHeap("mid", "中间", dated("mid", -2 * hourMs))
        val before = listOf(sourceBefore, untouched, targetBefore)
        val seated = listOf(sourceAfter, untouched, targetAfter)
        val aligned = realignNamedHeapsAfterMembershipChange(
            before = before,
            seated = seated,
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("dst", "mid", "src"), aligned.map { it.heapId })
        assertEquals(listOf("src-old"), aligned.first { it.heapId == "src" }.articles.map { it.item.link })
        assertEquals(
            listOf("dst-old", "src-new"),
            aligned.first { it.heapId == "dst" }.articles.map { it.item.link },
        )
    }

    @Test
    fun membershipChange_keepsOrderWhenNewestArticleStays() {
        val sourceBefore = namedHeap(
            "src",
            "源组",
            dated("src-new", -hourMs),
            dated("src-old", -10 * dayMs),
        )
        val sourceAfter = namedHeap("src", "源组", dated("src-new", -hourMs))
        val other = namedHeap("other", "其它", dated("other", -3 * dayMs))
        val before = listOf(sourceBefore, other)
        val seated = listOf(sourceAfter, other)
        val aligned = realignNamedHeapsAfterMembershipChange(before, seated, nowMs = fixedNowMs)
        assertEquals(listOf("src", "other"), aligned.map { it.heapId })
        assertEquals(listOf("src-new"), aligned.first().articles.map { it.item.link })
    }

    @Test
    fun membershipChange_doesNotLiftUntouchedFollowedHeap() {
        val fresh = namedHeap("fresh", "新闻", dated("fresh", -hourMs))
        val followed = namedHeap("chip", "芯片", dated("chip", -2 * hourMs))
        val heaps = listOf(fresh, followed)
        val aligned = realignNamedHeapsAfterMembershipChange(
            before = heaps,
            seated = heaps,
            nowMs = fixedNowMs,
            followedTitles = setOf("芯片"),
            followedTopicCount = 1,
        )
        assertEquals(listOf("fresh", "chip"), aligned.map { it.heapId })
    }

    @Test
    fun membershipChange_keepsAnomalyPrefixAndPutsUncategorizedLast() {
        val anomaly = namedHeap("anomaly", "异常", dated("ev", -hourMs)).copy(
            isAnomaly = true,
            anomalySignature = "sig",
        )
        val named = namedHeap("named", "议题", dated("named", -3 * dayMs))
        val uncategorized = namedHeap("uncategorized", "未分类", dated("loose", -hourMs)).copy(
            isUncategorized = true,
        )
        val aligned = realignNamedHeapsAfterMembershipChange(
            before = listOf(anomaly, named),
            seated = listOf(anomaly, named, uncategorized),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("anomaly", "named", "uncategorized"), aligned.map { it.heapId })
    }

    @Test
    fun orderHeapRecords_followsDisplayedNamedOrder() {
        val records = listOf(
            InboxTriageHeapRecord("g1", "甲", listOf(InboxTriageHeapMember("a", "NOW"))),
            InboxTriageHeapRecord("g2", "乙", listOf(InboxTriageHeapMember("b", "NOW"))),
            InboxTriageHeapRecord("g3", "丙", listOf(InboxTriageHeapMember("c", "NOW"))),
        )
        val heaps = listOf(
            namedHeap("g3", "丙", dated("c", -hourMs)),
            namedHeap("anomaly", "异常", dated("ev", -hourMs)).copy(isAnomaly = true),
            namedHeap("g1", "甲", dated("a", -3 * dayMs)),
            namedHeap("g2", "乙", dated("b", -2 * dayMs)),
        )
        assertEquals(
            listOf("g3", "g1", "g2"),
            orderHeapRecordsToMatchHeaps(records, heaps).map { it.heapId },
        )
        val filtered = listOf(heaps[3], heaps[2])
        assertEquals(
            listOf("g1", "g2"),
            heapsInDisplayedOrder(filtered, heaps).map { it.heapId },
        )
    }

    private val hourMs = 60L * 60L * 1000L

    private fun namedHeap(
        id: String,
        title: String,
        vararg articles: FeedItem,
    ) = HomeTopicVisibleHeap(
        heapId = id,
        title = title,
        articles = articles.map { HomeTopicHeapArticle(it, "NOW", InboxTriageHeapBucketRank.NOW) },
        hero = null,
        bestRank = InboxTriageHeapBucketRank.NOW,
    )

    private fun alert(signature: String, text: String, links: List<String>) = AnomalyAlert(
        text = text,
        kind = AnomalyAlert.Kind.SURGE,
        evidenceLinks = links,
        signature = signature,
    )
}
