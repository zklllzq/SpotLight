package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterFadeMs
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterOffsetYDp
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterScaleFrom
import com.xmankevin.lightspot.ui.unified.CardListSoftLeaveScale
import com.xmankevin.lightspot.ui.unified.CardListSoftHoldMs
import com.xmankevin.lightspot.ui.unified.CardListSoftMotionScene
import com.xmankevin.lightspot.ui.unified.CardListSoftStaggerMaxMs
import com.xmankevin.lightspot.ui.unified.CardListSoftStaggerMaxNewKeys
import com.xmankevin.lightspot.ui.unified.CardListSoftStaggerStepMs
import com.xmankevin.lightspot.ui.unified.CardListSoftSpringPlacement
import com.xmankevin.lightspot.ui.unified.evidenceChainCardMotionKey
import com.xmankevin.lightspot.ui.unified.cardListSoftContentKey
import com.xmankevin.lightspot.ui.unified.cardListSoftIncomingStayKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftSpecsForKey
import com.xmankevin.lightspot.ui.unified.cardListSoftEffectiveFreezeToIdle
import com.xmankevin.lightspot.ui.unified.cardListSoftEnterKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftHasContentKey
import com.xmankevin.lightspot.ui.unified.cardListSoftHeldKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftHoldActive
import com.xmankevin.lightspot.ui.unified.cardListSoftKeysAreAppendOnly
import com.xmankevin.lightspot.ui.unified.cardListSoftKeysIndicateHeaderKindSwap
import com.xmankevin.lightspot.ui.unified.cardListSoftKeysIndicateOrderReflow
import com.xmankevin.lightspot.ui.unified.cardListSoftLeaveKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftNewEnterRankByKey
import com.xmankevin.lightspot.ui.unified.cardListSoftOffscreenStayEnterKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftShouldCaptureHold
import com.xmankevin.lightspot.ui.unified.cardListSoftShouldReplaceHold
import com.xmankevin.lightspot.ui.unified.cardListSoftStaggerDelayMs
import com.xmankevin.lightspot.ui.unified.cardListSoftStayKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftVisibleStayKeys
import com.xmankevin.lightspot.ui.unified.resolveCardListSoftHeldScene
import com.xmankevin.lightspot.ui.unified.resolveCardListSoftMotionScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedListMotionPolicyTest {

    @Test
    fun cardKey_homeModeIsStableAcrossOrdinaryAndAi() {
        assertEquals("feed_https://a", homeFeedCardLazyKey("https://a", searchMode = false))
        assertEquals(
            "feed_https://a",
            homeFeedCardLazyKey("https://a", searchMode = false, sectionLabel = "今天"),
        )
        assertEquals(
            "feed_https://a",
            homeFeedCardLazyKey("https://a", searchMode = false),
        )
    }

    @Test
    fun cardKey_searchAndDuplicateStayUnique() {
        assertEquals(
            "feed_https://a",
            homeFeedCardLazyKey("https://a", searchMode = true, sectionLabel = "默认搜索结果"),
        )
        assertEquals(
            "feed_https://a",
            homeFeedCardLazyKey("https://a", searchMode = true, sectionLabel = "今天"),
        )
        assertEquals(
            "feed_端侧语义搜索结果_https://a",
            homeFeedCardLazyKey("https://a", searchMode = true, sectionLabel = "端侧语义搜索结果"),
        )
        assertEquals(
            "feed_dup_https://a",
            homeFeedCardLazyKey("https://a", searchMode = false, duplicateOccurrence = true),
        )
    }

    @Test
    fun searchEnter_sameLinkStaysForSpringReflow() {
        val item = FeedItem(
            title = "t",
            link = "https://a",
            description = "d",
            pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
            source = "s",
        )
        val ordinary = homeFeedLazyKeysForMotion(
            searchMode = false,
            aiListActive = false,
            showHeapEmpty = false,
            ordinarySections = listOf("今天" to listOf(item)),
            heaps = emptyList(),
        ).toSet()
        val search = homeFeedLazyKeysForMotion(
            searchMode = true,
            aiListActive = false,
            showHeapEmpty = false,
            ordinarySections = listOf(
                "默认搜索结果" to listOf(item),
                "端侧语义搜索结果" to listOf(item),
            ),
            heaps = emptyList(),
            showSearchAiSlot = true,
        ).toSet()
        val enter = cardListSoftEnterKeys(ordinary, search)
        val leave = cardListSoftLeaveKeys(ordinary, search)
        val stay = cardListSoftStayKeys(ordinary, search, enter, leave)
        assertTrue(stay.contains("feed_https://a"))
        assertTrue(leave.contains("summary_section"))
        assertTrue(leave.contains("header_今天"))
        assertTrue(enter.contains("header_默认搜索结果"))
        assertTrue(enter.contains("search_ai_slot"))
        assertFalse(search.any { it.startsWith("header_端侧") || it.startsWith("feed_端侧") })
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = enter,
                leavingKeys = leave,
            ),
        )
    }

    @Test
    fun modeSwitch_enterLeaveAndStayKeys() {
        val ordinary = setOf("summary_section", "header_今天", "feed_https://a", "feed_https://b")
        val ai = setOf("summary_section", "header_heap_chip", "feed_https://a", "feed_https://c")
        val enter = cardListSoftEnterKeys(ordinary, ai)
        val leave = cardListSoftLeaveKeys(ordinary, ai)
        val stay = cardListSoftStayKeys(ordinary, ai, enter, leave)
        assertEquals(setOf("header_heap_chip", "feed_https://c"), enter)
        assertEquals(setOf("header_今天", "feed_https://b"), leave)
        assertTrue(stay.contains("summary_section"))
        assertTrue(stay.contains("feed_https://a"))
    }

    @Test
    fun firstComposition_doesNotTreatAllKeysAsEnter() {
        val current = setOf("summary_section", "feed_https://a")
        assertTrue(cardListSoftEnterKeys(null, current).isEmpty())
        assertTrue(cardListSoftLeaveKeys(null, current).isEmpty())
        assertTrue(cardListSoftStayKeys(null, current, emptySet(), emptySet()).isEmpty())
    }

    @Test
    fun staggerDelay_stepsThenCaps() {
        assertEquals(45, CardListSoftStaggerStepMs)
        assertEquals(8, CardListSoftStaggerMaxNewKeys)
        assertEquals(315, CardListSoftStaggerMaxMs)
        assertEquals(0, cardListSoftStaggerDelayMs(0))
        assertEquals(CardListSoftStaggerStepMs, cardListSoftStaggerDelayMs(1))
        assertEquals(CardListSoftStaggerMaxMs, cardListSoftStaggerDelayMs(7))
        assertEquals(CardListSoftStaggerMaxMs, cardListSoftStaggerDelayMs(8))
        assertEquals(CardListSoftStaggerMaxMs, cardListSoftStaggerDelayMs(100))
        val ranks = cardListSoftNewEnterRankByKey(
            lazyKeys = listOf("stay_a", "enter_0", "stay_b", "enter_1"),
            newEnterKeys = setOf("enter_0", "enter_1"),
        )
        assertEquals(0, ranks.getValue("enter_0"))
        assertEquals(1, ranks.getValue("enter_1"))
        assertFalse(ranks.containsKey("stay_a"))
        assertEquals(0, cardListSoftStaggerDelayMs(ranks.getValue("enter_0")))
        assertEquals(CardListSoftStaggerStepMs, cardListSoftStaggerDelayMs(ranks.getValue("enter_1")))
    }

    @Test
    fun motionScene_modeSwitchBeatsSpring() {
        assertEquals(
            CardListSoftMotionScene.StaggerTransform,
            resolveCardListSoftMotionScene(
                staggerTransform = true,
                followContentHeight = true,
                enterKeys = setOf("a"),
                leavingKeys = setOf("b"),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = setOf("inbox_refresh_tip"),
                leavingKeys = emptySet(),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.Idle,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = emptySet(),
                leavingKeys = emptySet(),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.Idle,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = setOf("header_heap_new"),
                leavingKeys = emptySet(),
                appendOnly = true,
            ),
        )
        assertTrue(
            cardListSoftKeysIndicateHeaderKindSwap(
                enterKeys = setOf("header_今天", "feed_https://b"),
                leavingKeys = setOf("header_heap_chip", "feed_https://c"),
            ),
        )
        assertTrue(
            cardListSoftKeysIndicateHeaderKindSwap(
                enterKeys = setOf("header_heap_chip", "feed_https://c"),
                leavingKeys = setOf("header_今天", "feed_https://b"),
            ),
        )
        assertFalse(
            cardListSoftKeysIndicateHeaderKindSwap(
                enterKeys = setOf("header_heap_new"),
                leavingKeys = emptySet(),
            ),
        )
        assertFalse(
            cardListSoftKeysIndicateHeaderKindSwap(
                enterKeys = setOf("search_ai_slot", "header_默认搜索结果"),
                leavingKeys = setOf("header_heap_chip"),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.StaggerTransform,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = setOf("header_今天"),
                leavingKeys = setOf("header_heap_chip"),
            ),
        )
        assertTrue(
            cardListSoftKeysAreAppendOnly(
                listOf("summary_section", "header_heap_a"),
                listOf("summary_section", "header_heap_a", "header_heap_b"),
            ),
        )
        assertFalse(
            cardListSoftKeysAreAppendOnly(
                listOf("summary_section", "header_heap_a"),
                listOf("inbox_refresh_tip", "summary_section", "header_heap_a"),
            ),
        )
    }

    @Test
    fun lazyKeys_anomalyEvidenceFollowsChainRule() {
        val heap = HomeTopicVisibleHeap(
            heapId = "a",
            title = "异常",
            articles = emptyList(),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
            anomalyEvidence = listOf(
                com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EvidenceSource(
                    host = "news.cn",
                    title = "异常话题骤增",
                    url = "https://news.cn/a",
                ),
            ),
        )
        fun keys(h: HomeTopicVisibleHeap) = homeFeedLazyKeysForMotion(
            searchMode = false,
            aiListActive = true,
            showHeapEmpty = false,
            ordinarySections = emptyList(),
            heaps = listOf(h),
        )
        assertEquals(listOf("summary_section", "header_heap_a"), keys(heap))
        val withChain = heap.copy(
            anomalyTimeline = listOf(
                com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.TimelinePoint(
                    dateOrRelTime = "昨天",
                    summary = "官方通报",
                    sourceHost = "news.cn",
                ),
            ),
        )
        assertEquals(
            listOf(
                "summary_section",
                "header_heap_a",
                "anomaly_card.a.https://news.cn/a",
            ),
            keys(withChain),
        )
    }

    @Test
    fun evidenceCardRefresh_usesTheSameEnterLeaveAndSpringAsFeedCards() {
        val item = FeedItem(
            title = "t",
            link = "https://a",
            description = "d",
            pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
            source = "s",
        )
        val anomaly = HomeTopicVisibleHeap(
            heapId = "anomaly_sig",
            title = "异常",
            articles = listOf(
                HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
        )
        assertEquals(
            listOf(evidenceChainCardMotionKey("anomaly_sig", "https://a")),
            anomaly.evidenceChainCardMotionKeys(0L),
        )
        val before = listOf(
            "summary_section",
            "header_heap_a",
            "header_heap_b",
            "feed_https://b",
        )
        val after = listOf(
            "summary_section",
            "header_heap_a",
            evidenceChainCardMotionKey("anomaly_sig", "https://a"),
            "header_heap_b",
            "feed_https://b",
        )
        assertFalse(cardListSoftKeysAreAppendOnly(before, after))
        val enter = cardListSoftEnterKeys(before.toSet(), after.toSet())
        val leave = cardListSoftLeaveKeys(before.toSet(), after.toSet())
        val scene = resolveCardListSoftMotionScene(
            staggerTransform = false,
            followContentHeight = false,
            enterKeys = enter,
            leavingKeys = leave,
            appendOnly = false,
        )
        assertEquals(CardListSoftMotionScene.SpringReflow, scene)
        val entered = cardListSoftSpecsForKey(
            scene = scene,
            lazyKey = evidenceChainCardMotionKey("anomaly_sig", "https://a"),
            newEnterKeys = enter,
            leavingKeys = leave,
            stayKeys = emptySet(),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertEquals(CardListSoftEnterOffsetYDp, entered.enterOffsetYDp)
        assertEquals(CardListSoftEnterScaleFrom, entered.enterScaleFrom)
        val stayed = cardListSoftSpecsForKey(
            scene = scene,
            lazyKey = "feed_https://b",
            newEnterKeys = enter,
            leavingKeys = leave,
            stayKeys = setOf("feed_https://b"),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertEquals(CardListSoftSpringPlacement, stayed.placementSpec)
        val reordered = listOf(
            evidenceChainCardMotionKey("anomaly_sig", "https://b"),
            evidenceChainCardMotionKey("anomaly_sig", "https://a"),
        )
        val reorderedFrom = listOf(
            evidenceChainCardMotionKey("anomaly_sig", "https://a"),
            evidenceChainCardMotionKey("anomaly_sig", "https://b"),
        )
        assertTrue(cardListSoftKeysIndicateOrderReflow(reorderedFrom, reordered))
        val reorderScene = resolveCardListSoftMotionScene(
            staggerTransform = false,
            followContentHeight = false,
            enterKeys = emptySet(),
            leavingKeys = emptySet(),
            orderOnlyReflow = true,
        )
        val shifted = cardListSoftSpecsForKey(
            scene = reorderScene,
            lazyKey = evidenceChainCardMotionKey("anomaly_sig", "https://a"),
            newEnterKeys = emptySet(),
            leavingKeys = emptySet(),
            stayKeys = reordered.toSet(),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertEquals(CardListSoftSpringPlacement, shifted.placementSpec)
        val removed = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = evidenceChainCardMotionKey("anomaly_sig", "https://a"),
            newEnterKeys = emptySet(),
            leavingKeys = setOf(evidenceChainCardMotionKey("anomaly_sig", "https://a")),
            stayKeys = emptySet(),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertEquals(CardListSoftLeaveScale, removed.exitScale)
        assertTrue(cardListSoftContentKey(evidenceChainCardMotionKey("anomaly_sig", "https://a")))
        val offscreen = cardListSoftOffscreenStayEnterKeys(
            stayKeys = setOf("feed_https://b", evidenceChainCardMotionKey("anomaly_sig", "https://a")),
            onScreenKeys = setOf("feed_https://b"),
        )
        assertEquals(setOf(evidenceChainCardMotionKey("anomaly_sig", "https://a")), offscreen)
    }

    @Test
    fun searchEnter_fromAnomalyHeap_sameLinkStaysForSpringReflow() {
        val item = FeedItem(
            title = "t",
            link = "https://a",
            description = "d",
            pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
            source = "s",
        )
        val anomaly = HomeTopicVisibleHeap(
            heapId = "anomaly_sig",
            title = "异常",
            articles = listOf(
                HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
        )
        val ai = homeFeedLazyKeysForMotion(
            searchMode = false,
            aiListActive = true,
            showHeapEmpty = false,
            ordinarySections = emptyList(),
            heaps = listOf(anomaly),
        ).toSet()
        assertFalse(ai.contains("anomaly_web_anomaly_sig"))
        assertTrue(ai.contains(evidenceChainCardMotionKey("anomaly_sig", "https://a")))
        assertFalse(ai.contains("feed_https://a"))
        assertFalse(ai.any { it.startsWith("feed_anomaly_") })
        val search = homeFeedLazyKeysForMotion(
            searchMode = true,
            aiListActive = true,
            showHeapEmpty = false,
            ordinarySections = listOf("默认搜索结果" to listOf(item)),
            heaps = listOf(anomaly),
            showSearchAiSlot = true,
        ).toSet()
        val enter = cardListSoftEnterKeys(ai, search)
        val leave = cardListSoftLeaveKeys(ai, search)
        val stay = cardListSoftStayKeys(ai, search, enter, leave)
        assertFalse(stay.contains("feed_https://a"))
        assertTrue(enter.contains("feed_https://a"))
        assertTrue(leave.contains("header_heap_anomaly_sig"))
        assertTrue(enter.contains("header_默认搜索结果"))
    }

    @Test
    fun laterHeapDuplicateLink_usesDupKey() {
        val item = FeedItem(
            title = "t",
            link = "https://a",
            description = "d",
            pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
            source = "s",
        )
        val article = HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW)
        val anomaly = HomeTopicVisibleHeap(
            heapId = "anomaly_sig",
            title = "异常",
            articles = listOf(article),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
        )
        val topic = HomeTopicVisibleHeap(
            heapId = "chip",
            title = "芯片",
            articles = listOf(article),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        val keys = homeFeedLazyKeysForMotion(
            searchMode = false,
            aiListActive = true,
            showHeapEmpty = false,
            ordinarySections = emptyList(),
            heaps = listOf(anomaly, topic),
        )
        assertFalse(keys.contains("anomaly_web_anomaly_sig"))
        assertTrue(keys.contains(evidenceChainCardMotionKey("anomaly_sig", "https://a")))
        assertTrue(keys.contains("feed_https://a"))
        assertFalse(keys.contains("feed_dup_https://a"))
        assertTrue(keys.contains("spacer_heap_chip"))
        assertEquals(1, keys.count { it == "feed_https://a" })
    }

    @Test
    fun springReflow_holdsUntilSettleWindow() {
        assertEquals(765, CardListSoftHoldMs)
        assertEquals(CardListSoftStaggerMaxMs + CardListSoftEnterFadeMs, CardListSoftHoldMs)
        assertTrue(
            cardListSoftHoldActive(
                holdScene = CardListSoftMotionScene.Idle,
                heldEnterKeys = setOf("feed_new"),
                heldLeaveKeys = emptySet(),
            ),
        )
        assertFalse(
            cardListSoftHoldActive(
                holdScene = CardListSoftMotionScene.Idle,
                heldEnterKeys = emptySet(),
                heldLeaveKeys = emptySet(),
            ),
        )
        assertTrue(cardListSoftShouldCaptureHold(setOf("header_默认搜索结果"), setOf("summary_section")))
        assertFalse(cardListSoftShouldCaptureHold(emptySet(), emptySet()))
        assertEquals(
            setOf("feed_https://a"),
            cardListSoftHeldKeys(
                holdActive = true,
                held = setOf("feed_https://a"),
                incoming = emptySet(),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftHeldScene(
                staggerTransform = false,
                holdScene = CardListSoftMotionScene.SpringReflow,
                incomingScene = CardListSoftMotionScene.Idle,
            ),
        )
        assertFalse(
            cardListSoftEffectiveFreezeToIdle(
                freezeRequested = true,
                firstContentPaintDone = true,
                staggerTransform = false,
            ),
        )
        assertFalse(
            cardListSoftEffectiveFreezeToIdle(
                freezeRequested = true,
                firstContentPaintDone = false,
                staggerTransform = true,
            ),
        )
        assertTrue(
            cardListSoftEffectiveFreezeToIdle(
                freezeRequested = true,
                firstContentPaintDone = false,
                staggerTransform = false,
            ),
        )
        assertTrue(cardListSoftHasContentKey(setOf("summary_section", "feed_https://a")))
        assertFalse(cardListSoftHasContentKey(setOf("summary_section", "header_今天")))
        assertTrue(
            homeFeedListFirstPaintReady(
                searchMode = false,
                aiListActive = false,
                restoreFinished = true,
                heapsNonEmpty = false,
                ordinaryNonEmpty = true,
                ordinaryIdleEmpty = false,
            ),
        )
        assertFalse(
            homeFeedListFirstPaintReady(
                searchMode = false,
                aiListActive = false,
                restoreFinished = true,
                heapsNonEmpty = false,
                ordinaryNonEmpty = false,
                ordinaryIdleEmpty = false,
            ),
        )
        assertTrue(
            homeFeedListFirstPaintReady(
                searchMode = false,
                aiListActive = false,
                restoreFinished = true,
                heapsNonEmpty = false,
                ordinaryNonEmpty = false,
                ordinaryIdleEmpty = true,
            ),
        )
        assertFalse(cardListSoftContentKey("filter_empty"))
        assertFalse(cardListSoftContentKey("heap_empty"))
        val ordinaryFilterEmptyKeys = homeFeedLazyKeysForMotion(
            searchMode = false,
            aiListActive = false,
            showHeapEmpty = false,
            ordinarySections = emptyList(),
            heaps = emptyList(),
        )
        assertEquals(listOf("summary_section", "filter_empty"), ordinaryFilterEmptyKeys)
        assertTrue(
            homeFeedListFirstPaintReady(
                searchMode = false,
                aiListActive = true,
                restoreFinished = false,
                heapsNonEmpty = false,
                ordinaryNonEmpty = true,
                ordinaryIdleEmpty = false,
            ),
        )
        assertFalse(
            homeFeedListFirstPaintReady(
                searchMode = false,
                aiListActive = true,
                restoreFinished = false,
                heapsNonEmpty = false,
                ordinaryNonEmpty = false,
                ordinaryIdleEmpty = false,
            ),
        )
        assertFalse(
            homeFeedShouldFreezeMotionToIdle(
                appearAnimationsReady = false,
                searchMode = true,
            ),
        )
        assertTrue(
            homeFeedShouldFreezeMotionToIdle(
                appearAnimationsReady = false,
                searchMode = false,
            ),
        )
        assertFalse(
            homeFeedShouldFreezeMotionToIdle(
                appearAnimationsReady = true,
                searchMode = false,
            ),
        )
    }

    @Test
    fun heldMotionKeys_incomingGenerationReplacesHold() {
        assertTrue(
            cardListSoftShouldReplaceHold(
                heldEnter = setOf("old_a"),
                heldLeave = setOf("old_b"),
                incomingEnter = setOf("new_a"),
                incomingLeave = setOf("new_b"),
            ),
        )
        assertFalse(
            cardListSoftShouldReplaceHold(
                heldEnter = setOf("old_a"),
                heldLeave = setOf("old_b"),
                incomingEnter = emptySet(),
                incomingLeave = emptySet(),
            ),
        )
        assertEquals(
            setOf("new_a"),
            cardListSoftHeldKeys(
                holdActive = true,
                held = setOf("old_a"),
                incoming = setOf("new_a"),
                replaceHold = true,
            ),
        )
        assertEquals(
            setOf("old_a"),
            cardListSoftHeldKeys(
                holdActive = true,
                held = setOf("old_a"),
                incoming = emptySet(),
                replaceHold = false,
            ),
        )
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = setOf("new_a"),
                leavingKeys = setOf("old_a"),
            ),
        )
    }

    @Test
    fun orderOnlyReflow_sameSetNewOrder_isSpringReflow() {
        assertTrue(
            cardListSoftKeysIndicateOrderReflow(
                listOf("inf_fg_a", "inf_fg_b"),
                listOf("inf_fg_b", "inf_fg_a"),
            ),
        )
        assertFalse(
            cardListSoftKeysIndicateOrderReflow(
                listOf("inf_fg_a", "inf_fg_b"),
                listOf("inf_fg_a", "inf_fg_b"),
            ),
        )
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = emptySet(),
                leavingKeys = emptySet(),
                orderOnlyReflow = true,
            ),
        )
        assertTrue(cardListSoftContentKey("inf_fg_task-1"))
        assertTrue(cardListSoftContentKey("pod-entry-1"))
        assertTrue(cardListSoftContentKey("rss_https://a.example/rss_A_0"))
        assertFalse(cardListSoftContentKey("rss_source_count"))
        assertFalse(cardListSoftContentKey("inf_hdr_run"))
        assertFalse(cardListSoftContentKey("inf_spc_run"))
        assertFalse(cardListSoftContentKey("header_今天"))
        assertFalse(cardListSoftContentKey("spacer_昨天"))
    }

    @Test
    fun ordinaryDateFilter_offscreenStayCardsPromoteToEnter() {
        val previous = setOf(
            "summary_section",
            "header_今天",
            "feed_https://today-a",
            "feed_https://today-b",
            "header_前天",
            "feed_https://old-a",
        )
        val current = setOf(
            "summary_section",
            "header_前天",
            "feed_https://old-a",
        )
        val enter = cardListSoftEnterKeys(previous, current)
        val leave = cardListSoftLeaveKeys(previous, current)
        val stay = cardListSoftStayKeys(previous, current, enter, leave)
        val onScreen = setOf("summary_section", "header_今天", "feed_https://today-a")
        val offscreenEnter = cardListSoftOffscreenStayEnterKeys(stay, onScreen)
        val visibleStay = cardListSoftVisibleStayKeys(stay, onScreen)
        assertTrue(enter.isEmpty())
        assertEquals(setOf("header_今天", "feed_https://today-a", "feed_https://today-b"), leave)
        assertEquals(setOf("feed_https://old-a"), offscreenEnter)
        assertEquals(setOf("summary_section"), visibleStay)
        assertFalse(visibleStay.contains("feed_https://old-a"))
        assertFalse(visibleStay.contains("header_前天"))
        assertEquals(
            CardListSoftMotionScene.SpringReflow,
            resolveCardListSoftMotionScene(
                staggerTransform = false,
                followContentHeight = false,
                enterKeys = enter + offscreenEnter,
                leavingKeys = leave,
            ),
        )
    }

    @Test
    fun aiFilter_onScreenStayCardsKeepSpring() {
        val previous = setOf(
            "summary_section",
            "header_heap_chip",
            "feed_https://a",
            "feed_https://b",
            "header_heap_other",
            "feed_https://c",
        )
        val current = setOf(
            "summary_section",
            "header_heap_chip",
            "feed_https://a",
            "header_heap_other",
            "feed_https://c",
        )
        val enter = cardListSoftEnterKeys(previous, current)
        val leave = cardListSoftLeaveKeys(previous, current)
        val stay = cardListSoftStayKeys(previous, current, enter, leave)
        val onScreen = setOf("summary_section", "header_heap_chip", "feed_https://a")
        val offscreenEnter = cardListSoftOffscreenStayEnterKeys(stay, onScreen)
        val visibleStay = cardListSoftVisibleStayKeys(stay, onScreen)
        assertTrue(enter.isEmpty())
        assertEquals(setOf("feed_https://b"), leave)
        assertFalse(offscreenEnter.contains("feed_https://a"))
        assertTrue(visibleStay.contains("feed_https://a"))
        assertEquals(setOf("feed_https://c"), offscreenEnter)
        assertTrue(cardListSoftOffscreenStayEnterKeys(stay, emptySet()).isEmpty())
        assertEquals(stay, cardListSoftVisibleStayKeys(stay, emptySet()))
    }

    @Test
    fun orderOnlyReflow_keepsSpringOnGroupsThatOnlyChangeOrder() {
        val keys = setOf("header_heap_a", "feed_a", "header_heap_b", "feed_b")
        assertEquals(keys, cardListSoftIncomingStayKeys(orderOnlyReflow = true, currentKeys = keys, structuralStay = emptySet()))
        assertEquals(
            emptySet<String>(),
            cardListSoftIncomingStayKeys(orderOnlyReflow = false, currentKeys = keys, structuralStay = emptySet()),
        )
        assertTrue(cardListSoftShouldCaptureHold(emptySet(), emptySet(), orderOnlyReflow = true))
        assertFalse(cardListSoftShouldCaptureHold(emptySet(), emptySet()))
        val header = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "header_heap_a",
            newEnterKeys = emptySet(),
            leavingKeys = emptySet(),
            stayKeys = keys,
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertTrue(header.placementSpec === CardListSoftSpringPlacement)
        val settled = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "header_heap_a",
            newEnterKeys = emptySet(),
            leavingKeys = emptySet(),
            stayKeys = emptySet(),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertTrue(settled.placementSpec == null)
    }
}
