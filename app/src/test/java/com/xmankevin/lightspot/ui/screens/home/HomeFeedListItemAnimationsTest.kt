package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterFadeMs
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterOffsetYDp
import com.xmankevin.lightspot.ui.unified.CardListSoftEnterScaleFrom
import com.xmankevin.lightspot.ui.unified.CardListSoftLeaveFadeMs
import com.xmankevin.lightspot.ui.unified.CardListSoftLeaveScale
import com.xmankevin.lightspot.ui.unified.CardListSoftMotionScene
import com.xmankevin.lightspot.ui.unified.cardListSoftEnterSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftFrozenSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftLeaveSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftNewEnterRankByKey
import com.xmankevin.lightspot.ui.unified.cardListSoftOffscreenStayEnterSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftSettledSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftSpecsForKey
import com.xmankevin.lightspot.ui.unified.cardListSoftStaggerDelayMs
import com.xmankevin.lightspot.ui.unified.cardListSoftStaggerVisualEnterKeys
import com.xmankevin.lightspot.ui.unified.cardListSoftStaySpecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedListItemAnimationsTest {

    @Test
    fun groupMovePlacement_frozenAndSettled_haveNoPlacement() {
        assertNull(cardListSoftFrozenSpecs().placementSpec)
        assertNull(cardListSoftSettledSpecs().placementSpec)
    }

    @Test
    fun groupMovePlacement_stay_usesMediumBouncySpring() {
        val spec = cardListSoftStaySpecs().placementSpec
        assertNotNull(spec)
        assertTrue(spec is SpringSpec<*>)
    }

    @Test
    fun listTransform_stayDoesNotDelayLikeStaggerEnter() {
        val stay = cardListSoftStaySpecs()
        assertTrue(stay.placementSpec is SpringSpec<*>)
        val enter = cardListSoftEnterSpecs(cardListSoftStaggerDelayMs(4))
        assertFalse(enter.placementSpec is SpringSpec<*>)
        assertTrue(CardListSoftLeaveFadeMs < CardListSoftEnterFadeMs)
        assertEquals(450, CardListSoftEnterFadeMs)
        assertEquals(300, CardListSoftLeaveFadeMs)
        assertEquals(0.94f, CardListSoftLeaveScale)
        assertEquals(CardListSoftLeaveScale, cardListSoftLeaveSpecs().exitScale)
        assertEquals(1f, stay.exitScale)
        assertEquals(1f, enter.exitScale)
        assertEquals(CardListSoftEnterOffsetYDp, enter.enterOffsetYDp)
        assertEquals(CardListSoftEnterScaleFrom, enter.enterScaleFrom)
        assertEquals(0f, stay.enterOffsetYDp)
        val enterFade = enter.fadeInSpec as TweenSpec<Float>
        assertEquals(LinearOutSlowInEasing, enterFade.easing)
        val leaveFade = cardListSoftLeaveSpecs().fadeOutSpec as TweenSpec<Float>
        assertEquals(LinearOutSlowInEasing, leaveFade.easing)
        val idleFadeOut = cardListSoftSettledSpecs().fadeOutSpec as TweenSpec<Float>
        assertEquals(CardListSoftLeaveFadeMs, idleFadeOut.durationMillis)
        assertEquals(LinearOutSlowInEasing, idleFadeOut.easing)
        assertTrue(cardListSoftSettledSpecs().fadeInSpec is SnapSpec<*>)
        assertTrue(cardListSoftFrozenSpecs().fadeInSpec is SnapSpec<*>)
        assertTrue(cardListSoftFrozenSpecs().fadeOutSpec is SnapSpec<*>)
    }

    @Test
    fun idleAppend_newKeysKeepSoftEnter_stayKeepsSettledFadeOut() {
        val enter = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.Idle,
            lazyKey = "feed_new",
            newEnterKeys = setOf("feed_new"),
            leavingKeys = emptySet(),
            stayKeys = setOf("feed_stay"),
            followContentHeight = false,
            enterRankByKey = mapOf("feed_new" to 0),
            frozen = false,
        )
        assertEquals(CardListSoftEnterFadeMs, (enter.fadeInSpec as TweenSpec<Float>).durationMillis)
        assertEquals(CardListSoftEnterOffsetYDp, enter.enterOffsetYDp)
        val stay = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.Idle,
            lazyKey = "feed_stay",
            newEnterKeys = setOf("feed_new"),
            leavingKeys = emptySet(),
            stayKeys = setOf("feed_stay"),
            followContentHeight = false,
            enterRankByKey = mapOf("feed_new" to 0),
            frozen = false,
        )
        assertTrue(stay.fadeInSpec is SnapSpec<*>)
        assertEquals(CardListSoftLeaveFadeMs, (stay.fadeOutSpec as TweenSpec<Float>).durationMillis)
        assertNull(stay.placementSpec)
        val frozen = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "feed_new",
            newEnterKeys = setOf("feed_new"),
            leavingKeys = emptySet(),
            stayKeys = emptySet(),
            followContentHeight = false,
            enterRankByKey = mapOf("feed_new" to 0),
            frozen = true,
        )
        assertTrue(frozen.fadeInSpec is SnapSpec<*>)
        assertTrue(frozen.fadeOutSpec is SnapSpec<*>)
        assertEquals(0f, frozen.enterOffsetYDp)
    }

    @Test
    fun leaveUsesSettledFadeOut_notIdleSnap() {
        val leave = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "feed_gone",
            newEnterKeys = emptySet(),
            leavingKeys = setOf("feed_gone"),
            stayKeys = setOf("feed_stay"),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertEquals(CardListSoftLeaveScale, leave.exitScale)
        assertEquals(CardListSoftLeaveFadeMs, (leave.fadeOutSpec as TweenSpec<Float>).durationMillis)
    }

    @Test
    fun offscreenStayEnter_snapsPlacementAndSoftFades() {
        val spec = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "feed_https://old-a",
            newEnterKeys = setOf("feed_https://old-a"),
            leavingKeys = setOf("feed_https://today-a"),
            stayKeys = setOf("summary_section"),
            followContentHeight = false,
            enterRankByKey = mapOf("feed_https://old-a" to 0),
            frozen = false,
            snapEnterKeys = setOf("feed_https://old-a"),
        )
        assertNull(spec.placementSpec)
        assertEquals(0f, spec.enterAlphaFrom)
        assertEquals(CardListSoftEnterOffsetYDp, spec.enterOffsetYDp)
        assertEquals(CardListSoftEnterScaleFrom, spec.enterScaleFrom)
        assertEquals(CardListSoftEnterFadeMs, (spec.fadeInSpec as TweenSpec<Float>).durationMillis)
        val onScreenStay = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.SpringReflow,
            lazyKey = "feed_https://today-keep",
            newEnterKeys = emptySet(),
            leavingKeys = setOf("feed_https://today-a"),
            stayKeys = setOf("feed_https://today-keep"),
            followContentHeight = false,
            enterRankByKey = emptyMap(),
            frozen = false,
        )
        assertTrue(onScreenStay.placementSpec is SpringSpec<*>)
        assertEquals(0f, onScreenStay.enterOffsetYDp)
        assertEquals(1f, onScreenStay.enterAlphaFrom)
        val dedicated = cardListSoftOffscreenStayEnterSpecs(0)
        assertNull(dedicated.placementSpec)
        assertEquals(0f, dedicated.enterAlphaFrom)
    }

    @Test
    fun modeSwitch_stayPreviewCardsUseSoftLayerEnter() {
        val stayFeed = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.StaggerTransform,
            lazyKey = "feed_https://a",
            newEnterKeys = setOf("header_今天"),
            leavingKeys = setOf("header_heap_chip"),
            stayKeys = setOf("summary_section", "feed_https://a"),
            followContentHeight = false,
            enterRankByKey = mapOf("header_今天" to 0, "feed_https://a" to 1),
            frozen = false,
        )
        assertEquals(CardListSoftEnterOffsetYDp, stayFeed.enterOffsetYDp)
        assertEquals(0f, stayFeed.enterAlphaFrom)
        assertTrue(stayFeed.placementSpec is SpringSpec<*>)
        assertEquals(
            CardListSoftEnterFadeMs,
            (stayFeed.fadeInSpec as TweenSpec<Float>).durationMillis,
        )
        val summary = cardListSoftSpecsForKey(
            scene = CardListSoftMotionScene.StaggerTransform,
            lazyKey = "summary_section",
            newEnterKeys = setOf("header_今天"),
            leavingKeys = setOf("header_heap_chip"),
            stayKeys = setOf("summary_section", "feed_https://a"),
            followContentHeight = false,
            enterRankByKey = mapOf("header_今天" to 0, "feed_https://a" to 1),
            frozen = false,
        )
        assertEquals(0f, summary.enterOffsetYDp)
        assertEquals(1f, summary.enterAlphaFrom)
        assertTrue(summary.fadeInSpec is SnapSpec<*>)
        val visual = cardListSoftStaggerVisualEnterKeys(
            scene = CardListSoftMotionScene.StaggerTransform,
            newEnterKeys = setOf("header_今天"),
            stayKeys = setOf("summary_section", "feed_https://a", "feed_https://b", "feed_https://c"),
        )
        assertTrue(visual.contains("feed_https://a"))
        assertTrue(visual.contains("feed_https://b"))
        assertTrue(visual.contains("feed_https://c"))
        assertFalse(visual.contains("summary_section"))
        val ranks = cardListSoftNewEnterRankByKey(
            lazyKeys = listOf(
                "summary_section",
                "header_今天",
                "feed_https://a",
                "feed_https://b",
                "feed_https://c",
            ),
            newEnterKeys = visual,
        )
        assertEquals(0, ranks.getValue("header_今天"))
        assertEquals(1, ranks.getValue("feed_https://a"))
        assertEquals(2, ranks.getValue("feed_https://b"))
        assertEquals(3, ranks.getValue("feed_https://c"))
    }

    @Test
    fun coverResolve_deferredDuringUserScrollOrLite_notDuringMotionSuppressAlone() {
        assertTrue(shouldDeferFeedCoverResolve(litePresentation = true, listScrollInProgress = false))
        assertTrue(shouldDeferFeedCoverResolve(litePresentation = false, listScrollInProgress = true))
        assertFalse(shouldDeferFeedCoverResolve(litePresentation = false, listScrollInProgress = false))
    }

    @Test
    fun homeScreen_decouplesLitePresentationFromMotionSuppress() {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
        )
        val extrasCandidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenTopBarExtras.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenTopBarExtras.kt"),
        )
        val source = candidates.first { it.isFile }.readCode() + "\n" + extrasCandidates.first { it.isFile }.readCode()
        assertTrue(
            source.hasCode(
                "ProvideNewsFeedListScroll(listState = listState, session = newsFeedScroll, " +
                    "coverPrefetchEntries = feedCoverPrefetchEntries",
            ),
        )
        assertTrue(source.hasCode("rememberNewsFeedBackToTopSession()"))
        assertTrue(source.hasCode("newsFeedScroll.onBackToTopProgress"))
        assertTrue(source.hasCode("topFeedCoverUrlsForPrefetch(effectiveSections)"))
    }

    @Test
    fun feedCardAndSwipe_switchToLiteDuringBackToTop() {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCard.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCard.kt"),
        )
        val swipeCandidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/business/feed/SwipeActionCard.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/business/feed/SwipeActionCard.kt"),
        )
        val source = candidates.first { it.isFile }.readCode() + "\n" +
            swipeCandidates.first { it.isFile }.readCode()
        assertTrue(source.hasCode("if (LocalFeedBackToTopLitePresentation.current)"))
        assertTrue(source.hasCode("FeedCardScrollLite("))
        assertTrue(
            source.indexOf("internal fun FeedCard(") <
                source.indexOf("if (LocalFeedBackToTopLitePresentation.current)"),
        )
        assertTrue(
            source.indexOf("internal fun SwipeActionCard(") <
                source.lastIndexOf("if (LocalFeedBackToTopLitePresentation.current)"),
        )
    }

    @Test
    fun newsFeedListScreens_wireSharedScrollSession() {
        val cwd = SourceGuard.repoFile("app")
        val screens = listOf(
            "ReadLaterScreen.kt",
            "NotInterestedScreen.kt",
            "TopicClassificationScreen.kt",
            "AiSearchResultScreen.kt",
            "MyAiProfileScreen.kt",
        )
        screens.forEach { name ->
            val candidates = listOf(
                java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
                java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
            )
            val source = candidates.first { it.isFile }.readCode()
            assertTrue("$name should wrap ProvideNewsFeedListScroll", source.hasCode("ProvideNewsFeedListScroll"))
            assertTrue("$name should remember news feed back-to-top session", source.hasCode("rememberNewsFeedBackToTopSession"))
            assertTrue("$name should prefetch covers on back-to-top", source.hasCode("onBackToTopProgress"))
            assertTrue("$name should collect top cover URLs", source.hasCode("topFeedCoverUrlsForPrefetchItems"))
        }
    }

    @Test
    fun aiSearchAndTopicHeap_wireCardListSoftAnimateItemModifier() {
        val ai = SourceGuard.read("ui/screens/AiSearchResultScreen.kt")
        val topic = SourceGuard.read("ui/screens/TopicHeapArticlesScreen.kt")
        val modifierSrc = SourceGuard.read("ui/unified/CardListSoftMotion.kt")
        assertTrue(ai.hasCode("cardListSoftAnimateItemModifier"))
        assertTrue(ai.hasCode("rememberCardListSoftMotionPolicy"))
        assertTrue(topic.hasCode("cardListSoftAnimateItemModifier"))
        assertTrue(topic.hasCode("rememberCardListSoftMotionPolicy"))
        assertFalse(ai.hasCode("SoftEnterCard"))
        assertFalse(topic.hasCode("SoftEnterCard"))
        assertFalse(topic.hasCode("enableFarPreJump"))
        assertFalse(topic.hasCode("BackToTopNearTopLiteWarmup("))
        assertTrue(modifierSrc.hasCode("graphicsLayer"))
        assertTrue(modifierSrc.hasCode("enterAlphaFrom"))
        assertTrue(modifierSrc.hasCode("translationY"))
        assertTrue(modifierSrc.hasCode("enterOffsetYDp"))
        assertFalse(modifierSrc.hasCode("SoftEnterCard"))
        assertTrue(ai.hasCode("firstAppearanceIsEnter = true"))
        assertTrue(topic.hasCode("firstAppearanceIsEnter = true"))
        assertTrue(ai.hasCode("listState = searchListState"))
        assertTrue(topic.hasCode("listState = listState"))
    }

    @Test
    fun topCoverPrefetch_flatList_takesFirstHttpCovers() {
        val items = listOf(
            feed("a", "https://a.example/cover.jpg"),
            feed("b", null),
            feed("c", "https://c.example/cover.jpg"),
        )
        assertEquals(
            listOf("https://a.example/cover.jpg", "https://c.example/cover.jpg"),
            topFeedCoverUrlsForPrefetchItems(items, limit = 2),
        )
    }

    @Test
    fun topCoverPrefetch_takesFirstHttpCoversInSectionOrder() {
        val sections = listOf(
            "今天" to listOf(
                feed("a", "https://a.example/cover.jpg"),
                feed("b", null),
                feed("c", "https://c.example/cover.jpg"),
            ),
            "昨天" to listOf(
                feed("d", "https://d.example/cover.jpg"),
            ),
        )
        assertEquals(
            listOf(
                "https://a.example/cover.jpg",
                "https://c.example/cover.jpg",
            ),
            topFeedCoverUrlsForPrefetch(sections, limit = 2),
        )
    }

    @Test
    fun heapCoverPrefetch_startsFromTargetHeap() {
        val first = heap("h1", feed("a", "https://a.example/cover.jpg"))
        val second = heap("h2", feed("b", "https://b.example/cover.jpg"))
        assertEquals(
            listOf("https://b.example/cover.jpg"),
            topFeedCoverUrlsForHeaps(listOf(first, second), startHeapId = "h2", limit = 2),
        )
    }


    @Test
    fun topicReadLaterInferencePodcast_reuseCardListSoftNotHomeFeedNames() {
        val topic = SourceGuard.read("ui/screens/TopicClassificationScreen.kt")
        val readLater = SourceGuard.read("ui/screens/ReadLaterScreen.kt")
        val inferenceAnim = SourceGuard.read("ui/screens/InferenceTaskListItemAnimations.kt")
        val inferenceScreen = SourceGuard.read("ui/screens/InferenceTaskListScreen.kt")
        val podcastScroll = SourceGuard.read("ui/screens/PodcastListScroll.kt")
        val podcastScreen = SourceGuard.read("ui/screens/PodcastScreen.kt")
        val shared = SourceGuard.read("ui/unified/CardListSoftMotion.kt")
        listOf(topic, readLater, inferenceAnim, podcastScroll).forEach { src ->
            assertTrue(src.hasCode("rememberCardListSoftMotionPolicy"))
            assertTrue(src.hasCode("cardListSoftAnimateItemModifier"))
            assertTrue(src.hasCode("listState = listState"))
            assertFalse(src.hasCode("rememberHomeFeedListMotionPolicy"))
            assertFalse(src.hasCode("newsFeedAnimateItemModifier"))
        }
        assertTrue(topic.hasCode("listState = listState"))
        assertTrue(readLater.hasCode("listState = listState"))
        assertTrue(inferenceAnim.hasCode("listState = listState"))
        assertTrue(podcastScroll.hasCode("listState = listState"))
        assertTrue(inferenceScreen.hasCode("listState = taskListState"))
        assertTrue(podcastScreen.hasCode("listState = resolvedListState"))
        val rss = SourceGuard.read("ui/screens/RssSettingsScreen.kt")
        val heapMore = SourceGuard.read("ui/screens/TopicHeapArticlesScreen.kt")
        val aiSearch = SourceGuard.read("ui/screens/AiSearchResultScreen.kt")
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        assertTrue(rss.hasCode("rememberCardListSoftMotionPolicy"))
        assertTrue(rss.hasCode("cardListSoftAnimateItemModifier"))
        assertTrue(rss.hasCode("listState = resolvedListState"))
        assertTrue(heapMore.hasCode("listState = listState"))
        assertTrue(aiSearch.hasCode("listState = searchListState"))
        assertTrue(home.hasCode("listState = listState"))
        assertFalse(rss.hasCode("rememberListItemMotionSpecs"))
        assertFalse(rss.hasCode("rememberHomeFeedListMotionPolicy"))
        assertTrue(inferenceScreen.hasCode("motionForKey(row.lazyKey)"))
        assertFalse(inferenceScreen.hasCode("structuralMotion"))
        assertTrue(podcastScreen.hasCode("rememberPodcastListMotionPolicy(sectionsByDate, listState = resolvedListState)"))
        assertTrue(podcastScreen.hasCode("visible = uiState.podcasts.isEmpty()"))
        assertFalse(podcastScreen.hasCode("if (uiState.podcasts.isEmpty())"))
        assertTrue(inferenceScreen.hasCode("visible = !hasAnyContent || !hasFilteredContent"))
        assertFalse(inferenceScreen.hasCode("if (!hasAnyContent || !hasFilteredContent)"))
        assertTrue(readLater.hasCode("previousReadLaterCategory != selectedReadLaterCategory"))
        assertTrue(readLater.hasCode("shouldRebindLazyListStartToIndexZero("))
        assertTrue(readLater.hasCode("requestScrollToItem(0)"))
        assertFalse(shared.hasCode("HomeFeed"))
        assertFalse(shared.hasCode("newsFeed"))
        assertTrue(shared.hasCode("CardListSoftMotionScene"))
        assertFalse(readLater.hasCode("tween(200"))
        assertFalse(topic.hasCode("rememberListItemMotionSpecs"))
    }

    @Test
    fun coverPrefetchEntries_matchCardLazyKeysInOrder_allModes() {
        val a = feed("a", "https://img/a.jpg")
        val b = feed("b", null)
        val c = feed("c", "https://img/c.jpg")
        val sections = listOf("今天" to listOf(a, b), "昨天" to listOf(c))
        val heaps = listOf(heap("h1", a), heap("h2", a), heap("h3", c))
        for ((searchMode, aiListActive) in listOf(false to false, true to false, false to true)) {
            val cardKeys = homeFeedLazyKeysForMotion(
                searchMode = searchMode,
                aiListActive = aiListActive,
                showHeapEmpty = false,
                ordinarySections = sections,
                heaps = heaps,
            ).filter { it.startsWith("feed_") }
            val entries = homeFeedCoverPrefetchEntries(searchMode, aiListActive, sections, heaps)
            assertEquals("search=$searchMode ai=$aiListActive", cardKeys, entries.map { it.lazyKey })
        }
        val aiEntries = homeFeedCoverPrefetchEntries(false, true, sections, heaps)
        assertEquals(listOf("feed_${a.link}", "feed_dup_${a.link}", "feed_${c.link}"), aiEntries.map { it.lazyKey })
        assertEquals(listOf("https://img/a.jpg", "https://img/a.jpg", "https://img/c.jpg"), aiEntries.map { it.coverUrl })
    }

    @Test
    fun evidenceChainUsesTheSharedListMotion() {
        val rail = SourceGuard.read("ui/unified/EvidenceChainRail.kt")
        val block = SourceGuard.read("ui/business/AnomalyWebEvidenceBlock.kt")
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        assertTrue(block.hasCode("EvidenceChainListCard"))
        assertTrue(block.hasCode("cardListSoftAnimateItemModifier"))
        assertTrue(block.hasText("anomaly_card"))
        assertTrue(rail.hasCode("EvidenceChainLineDriver"))
        assertTrue(rail.hasCode("spanToRegisteredLast"))
        assertTrue(rail.hasCode("collectLatest"))
        assertTrue(home.hasCode("evidenceLineChains"))
        assertFalse(block.hasCode("EvidenceChainBlock"))
        assertFalse(rail.hasCode("notePitch"))
        assertFalse(rail.hasCode("evidenceStationMotion"))
        assertFalse(rail.hasCode("evidenceDepartureSlot"))
        assertFalse(rail.hasCode("rememberEvidenceSpineTip"))
    }

    private fun heap(id: String, item: FeedItem) = HomeTopicVisibleHeap(
        heapId = id,
        title = id,
        articles = listOf(
            HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW),
        ),
        hero = item,
        bestRank = InboxTriageHeapBucketRank.NOW,
    )

    private fun feed(id: String, cover: String?) = FeedItem(
        title = id,
        link = "https://example.com/$id",
        description = "",
        pubDate = "",
        source = "src",
        imageUrl = cover,
    )
}
