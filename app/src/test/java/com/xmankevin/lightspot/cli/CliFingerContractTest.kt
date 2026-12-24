package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CliFingerContractTest {

    @Test
    fun arriveSkipsCurrentTabAndTargetSettingsPage() {
        assertTrue(CliArrivePolicy.alreadyOnTab("tab=0;sub=null", CliTabIndex.HOME))
        assertFalse(CliArrivePolicy.alreadyOnTab("tab=0;sub=null", CliTabIndex.SETTINGS))
        assertFalse(CliArrivePolicy.settingsNeedsTabTap("tab=2;sub=null"))
        assertTrue(CliArrivePolicy.settingsNeedsTabTap("tab=0;sub=null"))
        assertTrue(CliArrivePolicy.alreadyOnSettingsPage("tab=2;sub=read_later", "read_later"))
        assertTrue(CliArrivePolicy.alreadyOnSettingsPage("tab=0;sub=read_later", "read_later"))
        assertFalse(CliArrivePolicy.alreadyOnSettingsPage("tab=0;sub=ai_search_result", "read_later"))
        assertFalse(CliArrivePolicy.alreadyOnSettingsPage("tab=2;sub=null", "read_later"))
        assertTrue(CliArrivePolicy.settingsNeedsBackToList("tab=2;sub=data_cleanup", "read_later"))
        assertFalse(CliArrivePolicy.settingsNeedsBackToList("tab=2;sub=read_later", "read_later"))
        assertFalse(CliArrivePolicy.settingsNeedsBackToList("tab=2;sub=null", "read_later"))
        assertTrue(CliArrivePolicy.alreadyOnAiSearchResult("tab=0;sub=ai_search_result"))
        assertFalse(CliArrivePolicy.alreadyOnAiSearchResult("tab=0;sub=null"))
        CliHitTargets.clear()
        assertFalse(CliArrivePolicy.alreadyOnListViewport("ai_search_result"))
        CliHitTargets.putViewport("ai_search_result", 0f, 0f, 800f, 1600f)
        assertTrue(CliArrivePolicy.alreadyOnListViewport("ai_search_result"))
        CliHitTargets.clear()
        val home = CliListScrollSurfaces.byId.getValue("list.scroll.home")
        val podcast = CliListScrollSurfaces.byId.getValue("list.scroll.podcast")
        val settings = CliListScrollSurfaces.byId.getValue("list.scroll.settings")
        val readLater = CliListScrollSurfaces.byId.getValue("list.scroll.read_later")
        val search = CliListScrollSurfaces.byId.getValue("list.scroll.ai_search_result")
        val topicHeap = CliListScrollSurfaces.byId.getValue("list.scroll.topic_heap")
        val article = CliListScrollSurfaces.byId.getValue("list.scroll.article")
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", home, true))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=null", home, true))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=1;sub=null", podcast, true))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=null", settings, true))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=read_later", settings, true))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=read_later", readLater, true))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=null", readLater, false))
        assertTrue(CliArrivePolicy.settingsNeedsBackToMain("tab=2;sub=read_later"))
        assertFalse(CliArrivePolicy.settingsNeedsBackToMain("tab=2;sub=null"))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", search, false))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", search, true))
        assertTrue(CliArrivePolicy.alreadyOnTopicHeap("tab=0;sub=topic_heap"))
        assertFalse(CliArrivePolicy.alreadyOnTopicHeap("tab=0;sub=null"))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", topicHeap, false))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=topic_heap", topicHeap, false))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", article, true))
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=0;sub=null", article, false))
    }

    @Test
    fun pressHoldIsVisibleAndSettleHasFloor() {
        assertTrue(CliFinger.PressHoldMs >= 280L)
        assertTrue(CliFinger.PressHoldMs <= 400L)
        assertTrue(CliFinger.LongPressHoldMs > 400L)
        assertEquals(
            com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs.toLong(),
            CliFinger.MinSettleMs,
        )
        assertEquals(CliFinger.MinSettleMs, CliSettingsArrive.MinStepMs)
        assertTrue(CliListFling.GestureMs >= 280L)
        assertTrue(CliListFling.FastMs < CliListFling.GestureMs)
        assertTrue(CliListFling.SlowMs > CliListFling.GestureMs)
        assertTrue(CliListFling.AfterCoastLookMs >= 280L)
        assertTrue(CliListFling.parseTowardEnd(mapOf("dir" to "up")).not())
        assertTrue(CliListFling.parseTowardEnd(mapOf("dir" to "down")))
        assertEquals(CliListFling.FastMs, CliListFling.parseGestureMs(mapOf("speed" to "fast")))
        assertEquals(CliListFling.SlowMs, CliListFling.parseGestureMs(mapOf("speed" to "slow")))
        assertEquals(CliListFling.GestureMs, CliListFling.parseGestureMs(emptyMap()))
    }

    @Test
    fun articleOpenDoesNotHuntOtherLists() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli/CliFinger.kt").let { file ->
            if (file.isFile) file.readCode()
            else java.io.File("../app/src/main/java/com/xmankevin/lightspot/cli/CliFinger.kt").readCode()
        }.substringAfter("object CliArticleOpen")
        assertTrue(src.hasCode("searchSurfacesForArticle"))
        assertTrue(src.hasCode("verifyOpened"))
        assertTrue(src.hasCode("DialogBlocking"))
        assertFalse(src.hasCode("not_interested"))
        assertFalse(src.hasCode("read_later"))
    }

    @Test
    fun articleOpenLooksDoneRequiresChromeAndNoDialog() {
        assertFalse(CliArrivePolicy.dialogIsBlocking(listOf("article.card.https://a")))
        assertTrue(CliArrivePolicy.dialogIsBlocking(listOf("dialog.dismiss", "article.card.https://a")))
        assertTrue(CliArrivePolicy.dialogIsBlocking(listOf("dialog.confirm")))
        assertFalse(
            CliArrivePolicy.articleOpenLooksDone(
                wantedLink = "https://a",
                currentLink = "https://a",
                hitIds = listOf("article.card.https://a", "dialog.dismiss"),
            ),
        )
        assertFalse(
            CliArrivePolicy.articleOpenLooksDone(
                wantedLink = "https://a",
                currentLink = "https://a",
                hitIds = listOf("article.card.https://a"),
            ),
        )
        assertFalse(
            CliArrivePolicy.articleOpenLooksDone(
                wantedLink = "https://a",
                currentLink = "https://b",
                hitIds = listOf("article.close"),
            ),
        )
        assertTrue(
            CliArrivePolicy.articleOpenLooksDone(
                wantedLink = "https://a",
                currentLink = "https://a",
                hitIds = listOf("article.close", "article.menu"),
            ),
        )
        assertTrue(
            CliArrivePolicy.articleOpenLooksDone(
                wantedLink = "",
                currentLink = "https://a",
                hitIds = listOf("article.close"),
            ),
        )
        assertEquals("有弹窗挡着，先 dialog.dismiss", CliFinger.DialogBlocking)
    }

    @Test
    fun missingHitIsMissingContent() {
        CliHitTargets.clear()
        assertEquals("缺少真实内容", CliFinger.missingReason())
    }

    @Test
    fun hitRegistryRoundTrip() {
        CliHitTargets.clear()
        CliHitTargets.put("nav.tab.settings", 10f, 20f, 80f, 90f)
        val box = CliHitTargets.get("nav.tab.settings")
        assertEquals(45f, box?.centerX())
        assertEquals(55f, box?.centerY())
        CliHitTargets.remove("nav.tab.settings")
        assertEquals(null, CliHitTargets.get("nav.tab.settings"))
    }

    @Test
    fun prefersVisibleTabLayer() {
        CliHitTargets.clear()
        CliHost.preferredHitLayer = "rail"
        CliHitTargets.put("nav.tab.settings", 0f, 1800f, 200f, 1900f, layer = "bar")
        CliHitTargets.put("nav.tab.settings", 40f, 400f, 120f, 520f, layer = "rail")
        val box = CliHitTargets.get("nav.tab.settings")
        assertEquals(80f, box?.centerX())
        assertEquals(460f, box?.centerY())
        CliHost.preferredHitLayer = null
        CliHitTargets.clear()
    }

    @Test
    fun tapTargetUnderTopBarIsNotTappableUntilFullyRevealed() {
        val topBar = CliHitTargets.Box(0f, 0f, 1080f, 420f)
        val newsViewport = listOf(CliHitTargets.Box(0f, 0f, 1080f, 2400f))
        val card = CliHitTargets.Box(0f, 300f, 1080f, 700f)
        val clipped = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://a",
            box = card,
            occlusions = listOf(topBar),
            chromeHits = emptyList(),
            listViewports = newsViewport,
        )
        assertTrue("上沿被顶栏压住时须裁到顶栏下沿", clipped != null && clipped.top >= 420f)
        assertTrue(clipped!!.bottom == 700f)

        val buried = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://b",
            box = CliHitTargets.Box(0f, 380f, 1080f, 430f),
            occlusions = listOf(topBar),
            chromeHits = emptyList(),
            listViewports = newsViewport,
        )
        assertTrue("只剩不足 MinTapHeight 的一条时视为点不到", buried == null)

        // chrome 自身不得被自己的遮挡框判成不可点
        assertTrue(
            CliHitGeometry.clipAgainstChrome(
                targetId = "home.search",
                box = CliHitTargets.Box(40f, 120f, 900f, 240f),
                occlusions = listOf(topBar),
                chromeHits = emptyList(),
                listViewports = newsViewport,
            ) != null,
        )
        // 整块落在遮挡内的子元素同样不裁
        assertTrue(
            CliHitGeometry.clipAgainstChrome(
                targetId = "home.filter.source",
                box = CliHitTargets.Box(16f, 340f, 220f, 400f),
                occlusions = listOf(topBar),
                chromeHits = emptyList(),
                listViewports = newsViewport,
            ) != null,
        )
        // 底栏压住下沿时裁下沿
        val overBottomBar = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://c",
            box = CliHitTargets.Box(0f, 1800f, 1080f, 2300f),
            occlusions = emptyList(),
            chromeHits = listOf("nav.tab.home" to CliHitTargets.Box(0f, 2200f, 1080f, 2400f)),
            listViewports = newsViewport,
        )
        assertTrue(overBottomBar != null && overBottomBar.bottom <= 2200f)

        val listBelowTopBar = listOf(CliHitTargets.Box(0f, 400f, 1080f, 2400f))
        val slippedUnderTopBar = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://d",
            box = CliHitTargets.Box(0f, -400f, 1080f, 409f),
            occlusions = listOf(topBar),
            chromeHits = emptyList(),
            listViewports = listBelowTopBar,
        )
        assertTrue("中心已经滑进顶栏时不能拿这条去点", slippedUnderTopBar == null)

        val hanging = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://hang",
            box = CliHitTargets.Box(-400f, 0f, 1080f, 500f),
            occlusions = listOf(topBar),
            chromeHits = emptyList(),
            listViewports = listOf(CliHitTargets.Box(0f, 0f, 1080f, 2400f)),
        )
        assertTrue(
            "中心在屏幕顶上时要点遮挡下面的那段",
            hanging != null && hanging.top >= 420f && hanging.centerY() > 420f,
        )
    }

    @Test
    fun cardCenterInBottomBarTapsThePartAboveIt() {
        val bar = CliHitTargets.Box(0f, 2900f, 1080f, 3168f)
        val clipped = CliHitGeometry.clipAgainstChrome(
            targetId = "article.card.https://low",
            box = CliHitTargets.Box(0f, 2800f, 1080f, 3487f),
            occlusions = listOf(bar),
            chromeHits = emptyList(),
            listViewports = listOf(CliHitTargets.Box(0f, 0f, 1080f, 3200f)),
        )
        assertTrue(
            "中心在底栏里时要点底栏上面的那段",
            clipped != null && clipped.bottom <= 2900f && clipped.centerY() < 2900f,
        )
    }

    @Test
    fun overlayCloseButtonIsChromeAndNotClippedByTopBar() {
        // 文章列表视口是 fillMaxSize，close 中心落在视口里；顶栏遮挡又往往只盖住按钮上半。
        // 必须把 article.close 算 chrome，否则裁剩 < MinTapHeight 会连 tap 都不发。
        val topBar = CliHitTargets.Box(0f, 0f, 1080f, 140f)
        val fullBleedViewport = listOf(CliHitTargets.Box(0f, 0f, 1080f, 2400f))
        val closeButton = CliHitTargets.Box(980f, 80f, 1060f, 160f)
        assertTrue(CliListFlingLane.isChromeHitId("article.close"))
        assertTrue(
            CliHitGeometry.clipAgainstChrome(
                targetId = "article.close",
                box = closeButton,
                occlusions = listOf(topBar),
                chromeHits = emptyList(),
                listViewports = fullBleedViewport,
            ) == closeButton,
        )
    }

    @Test
    fun firstLivePrefixSkipsCardBuriedUnderTopBar() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 0f, 0f, 1080f, 2400f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 420f)
        CliHitTargets.put("article.card.https://buried", 0f, 380f, 1080f, 430f)
        CliHitTargets.put("article.card.https://clear", 0f, 600f, 1080f, 900f)
        assertEquals(
            "article.card.https://clear",
            CliHitTargets.firstLivePrefix("article.card."),
        )
        CliHitTargets.clear()
    }

    @Test
    fun firstLivePrefixKeepsTopmostWhenNoneAreTappable() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("podcast", 0f, 0f, 1080f, 2400f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 420f)
        CliHitTargets.put("podcast.transport.play.zzz", 0f, 5000f, 200f, 5010f)
        CliHitTargets.put("podcast.transport.play.aaa", 0f, 380f, 200f, 430f)
        assertEquals(
            "podcast.transport.play.aaa",
            CliHitTargets.firstLivePrefix("podcast.transport.play."),
        )
        CliHitTargets.clear()
    }

    @Test
    fun playButtonFollowsTheVisibleCardNotTheOneUnderTheTopBar() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("podcast", 0f, 0f, 1080f, 2400f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 400f)
        CliHitTargets.put("podcast.select.buried", 40f, 40f, 900f, 420f)
        CliHitTargets.put("podcast.transport.play.buried", 200f, 300f, 360f, 470f)
        CliHitTargets.put("podcast.select.visible", 40f, 1200f, 900f, 1800f)
        CliHitTargets.put("podcast.transport.play.visible", 200f, 1600f, 360f, 1760f)
        assertEquals(
            "podcast.transport.play.visible",
            CliHitTargets.firstLivePrefix("podcast.transport.play."),
        )
        assertEquals(
            1680f,
            CliHitTargets.playButtonOnCard("podcast.transport.play.visible")?.centerY(),
        )
        CliHitTargets.clear()
    }

    @Test
    fun playButtonStaysOnTheCardThatWasSelected() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.first", 40f, -14f, 900f, 534f)
        CliHitTargets.put("podcast.transport.play.first", 200f, 362f, 320f, 485f)
        CliHitTargets.put("podcast.select.second", 40f, 577f, 900f, 1125f)
        CliHitTargets.put("podcast.transport.play.second", 200f, 953f, 320f, 1076f)
        CliHitTargets.pinPodcastSelect("podcast.select.second")
        assertEquals(
            "podcast.transport.play.second",
            CliHitTargets.firstLivePrefix("podcast.transport.play."),
        )
        CliHitTargets.clear()
    }

    @Test
    fun leftoverSettingsRowDoesNotCoverThePodcastPlayButton() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("podcast", 0f, 400f, 1440f, 3000f)
        CliHitTargets.put("podcast.select.ep", 55f, 633f, 1385f, 1181f)
        CliHitTargets.put("podcast.transport.play.ep", 400f, 1009f, 523f, 1132f)
        CliHitTargets.put("nav.settings.read_later", 261f, 961f, 1522f, 1124f)
        val press = CliHitTargets.podcastPlayPress("podcast.transport.play.ep", null)
        check(press != null)
        assertEquals(1070.5f, press.centerY(), 0.5f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1440f, 1200f)
        assertEquals(null, CliHitTargets.podcastPlayPress("podcast.transport.play.ep", null))
        CliHitTargets.clear()
    }

    @Test
    fun offscreenPaneDoesNotEraseTheVisiblePageHit() {
        CliHitTargets.clear()
        CliHitTargets.put("article.card.https://visible", 40f, 800f, 1000f, 1200f)
        val erased = CliHitTargets.unpublishOwnedHit(
            id = "article.card.https://visible",
            layer = "default",
            left = 40f,
            top = 200f,
            right = 1000f,
            bottom = 600f,
            valid = true,
        )
        assertEquals(false, erased)
        assertEquals(800f, CliHitTargets.get("article.card.https://visible")?.top)
        val removed = CliHitTargets.unpublishOwnedHit(
            id = "article.card.https://visible",
            layer = "default",
            left = 40f,
            top = 800f,
            right = 1000f,
            bottom = 1200f,
            valid = true,
        )
        assertEquals(true, removed)
        assertEquals(null, CliHitTargets.get("article.card.https://visible"))
        CliHitTargets.clear()
    }

    @Test
    fun windowPointUsesViewLocal() {
        assertTrue(CliHitGeometry.windowPointInView(80f, 460f, 0, 80, 1600, 900))
        assertFalse(CliHitGeometry.windowPointInView(80f, 40f, 0, 80, 1600, 900))
    }

    @Test
    fun switchDoesNotFlipOppositeFirst() {
        assertFalse(CliSwitchTap.needsOppositeFirst(current = true, desired = true))
        assertFalse(CliSwitchTap.needsOppositeFirst(current = false, desired = true))
        assertFalse(CliSwitchTap.needsOppositeFirst(current = true, desired = false))
    }

    @Test
    fun flingLaneStaysBelowTopBarAndFilterChips() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 0f, 0f, 1080f, 2400f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 420f)
        CliHitTargets.put("home.filter.source", 16f, 340f, 220f, 400f)
        CliHitTargets.put("nav.tab.home", 200f, 2200f, 400f, 2360f)
        val raw = CliHitTargets.viewport("news")
        check(raw != null)
        val lane = CliListFlingLane.open(raw)
        assertTrue(lane.top >= 420f)
        assertTrue(lane.bottom <= 2200f)
        val upStart = CliListFlingLane.startY(lane, towardEnd = false)
        val upEnd = CliListFlingLane.endY(lane, towardEnd = false)
        assertTrue(upStart > 420f)
        assertTrue(upEnd < 2200f)
        assertFalse(lane.contains(540f, 370f))
        CliHitTargets.clear()
    }

    @Test
    fun pullRefreshSurfaceDoesNotCollapseTheListLane() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 0f, 0f, 1080f, 3168f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 420f)
        CliHitTargets.put("home.refresh", 0f, 0f, 1080f, 3168f)
        CliHitTargets.put("home.refresh.cancel", 400f, 480f, 680f, 560f)
        CliHitTargets.put("nav.tab.home", 200f, 2960f, 400f, 3120f)
        val raw = CliHitTargets.viewport("news")
        check(raw != null)
        val lane = CliListFlingLane.open(raw)
        assertTrue("lane=$lane", lane.top >= 560f)
        assertTrue("lane=$lane", lane.bottom <= 2960f)
        assertTrue(lane.height() > CliListFlingLane.ShortLaneHeightPx)
        val travel = kotlin.math.abs(
            CliListFlingLane.endY(lane, towardEnd = true) -
                CliListFlingLane.startY(lane, towardEnd = true),
        )
        assertEquals(lane.height() * CliListFlingLane.TravelFraction, travel, 1f)
        CliHitTargets.clear()
    }

    @Test
    fun keptSettingsRowsDoNotShrinkTheHomeListLane() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 0f, 0f, 1080f, 3168f)
        CliHitTargets.putOcclusion("top_bar", 0f, 0f, 1080f, 420f)
        CliHitTargets.put("home.refresh", 0f, 0f, 1080f, 3168f)
        CliHitTargets.put("nav.settings.my_ai_profile", 40f, 900f, 1000f, 1194f)
        CliHitTargets.put("nav.settings.question_box", 40f, 2307f, 1000f, 2500f)
        CliHitTargets.put("nav.tab.home", 200f, 2960f, 400f, 3120f)
        val raw = CliHitTargets.viewport("news")
        check(raw != null)
        val lane = CliListFlingLane.open(raw, "news")
        assertTrue(lane.top < 500f)
        assertTrue(lane.bottom > 2900f)
        assertTrue(lane.height() > CliListFlingLane.ShortLaneHeightPx)
        CliHitTargets.clear()
    }

    @Test
    fun shortLaneFlingUsesTheWholeSafeSpan() {
        val lane = CliHitTargets.Box(80f, 485f, 1600f, 994f)
        val height = lane.height()
        assertTrue(height < CliListFlingLane.ShortLaneHeightPx)
        val travel = kotlin.math.abs(
            CliListFlingLane.endY(lane, towardEnd = true) -
                CliListFlingLane.startY(lane, towardEnd = true),
        )
        assertTrue(travel > height * CliListFlingLane.TravelFraction)
        val end = CliListFlingLane.endY(lane, towardEnd = true)
        assertTrue(end > lane.top)
        assertTrue(end < lane.bottom)
        val tall = CliHitTargets.Box(0f, 400f, 1080f, 2200f)
        val tallTravel = kotlin.math.abs(
            CliListFlingLane.endY(tall, towardEnd = true) -
                CliListFlingLane.startY(tall, towardEnd = true),
        )
        assertEquals(tall.height() * CliListFlingLane.TravelFraction, tallTravel, 1f)
    }

    @Test
    fun shortLaneFractionDoesNotCollapseToATwitch() {
        val lane = CliHitTargets.Box(80f, 666f, 1600f, 1048f)
        val span = kotlin.math.abs(
            CliListFlingLane.endY(lane, towardEnd = true) -
                CliListFlingLane.startY(lane, towardEnd = true),
        )
        val travel = CliListFlingLane.fractionalTravelPx(lane.height(), span, 0.12f)
        assertTrue(travel >= lane.height() * 0.45f - 0.5f)
        assertTrue(travel <= span + 0.5f)
        val tall = CliHitTargets.Box(0f, 400f, 1080f, 2400f)
        val tallSpan = kotlin.math.abs(
            CliListFlingLane.endY(tall, towardEnd = true) -
                CliListFlingLane.startY(tall, towardEnd = true),
        )
        val tallTravel = CliListFlingLane.fractionalTravelPx(tall.height(), tallSpan, 0.12f)
        assertEquals(tallSpan * 0.12f, tallTravel, 0.5f)
    }

    @Test
    fun absentSettingsRowKeepsDirectionUntilTheListStops() {
        assertTrue(CliListFlingLane.initialAbsentRowTowardEnd(0))
        assertFalse(CliListFlingLane.initialAbsentRowTowardEnd(4))
        val window = CliHitTargets.Box(0f, 0f, 3168f, 1440f)
        val band = CliListFlingLane.windowBottomBand(window, 192)
        check(band != null)
        assertNull(
            CliListFlingLane.visibleTapBox(
                CliHitTargets.Box(200f, 1292f, 1500f, 1440f),
                window,
                listOf(band),
            ),
        )
        val higher = CliListFlingLane.visibleTapBox(
            CliHitTargets.Box(200f, 1119f, 1500f, 1293f),
            window,
            listOf(band),
        )
        check(higher != null)
        assertTrue(higher.centerY() < band.top)
        val gesture = CliListFlingLane.windowBottomBand(window, 84)
        check(gesture != null)
        val edgeRow = CliListFlingLane.visibleTapBox(
            CliHitTargets.Box(200f, 1273f, 1500f, 1440f),
            window,
            listOf(gesture),
        )
        check(edgeRow != null)
        assertTrue(edgeRow.centerY() < gesture.top)
        assertTrue(edgeRow.centerY() > 1273f)
        assertNull(
            CliListFlingLane.visibleTapBox(
                CliHitTargets.Box(200f, 1331f, 1500f, 1505f),
                window,
                listOf(gesture),
            ),
        )
    }

    @Test
    fun settingsRowTapUsesTheVisiblePartOfItsOwnBox() {
        val viewport = CliHitTargets.Box(0f, 0f, 1080f, 1440f)
        val row = CliHitTargets.Box(40f, 980f, 1000f, 1220f)
        val chrome = CliHitTargets.Box(0f, 1048f, 1080f, 1440f)
        val visible = CliListFlingLane.visibleTapBox(row, viewport, listOf(chrome))
        check(visible != null)
        assertTrue(visible.centerY() > row.top)
        assertTrue(visible.centerY() < chrome.top)
        assertTrue(visible.centerY() < row.centerY())
        val clear = CliHitTargets.Box(40f, 500f, 1000f, 700f)
        val untouched = CliListFlingLane.visibleTapBox(clear, viewport, listOf(chrome))
        check(untouched != null)
        assertEquals(clear.centerY(), untouched.centerY(), 0.5f)
        val corner = CliHitTargets.Box(900f, 1048f, 1080f, 1440f)
        val ignored = CliListFlingLane.visibleTapBox(clear, viewport, listOf(corner))
        check(ignored != null)
        assertEquals(clear.centerY(), ignored.centerY(), 0.5f)
        val self = CliListFlingLane.visibleTapBox(clear, viewport, listOf(clear))
        assertEquals(null, self)
    }

    @Test
    fun settingsEntryScrollUsesTheParentList() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("settings_main", 0f, 200f, 1000f, 1400f)
        CliHitTargets.putViewport("settings_sub_column", 1000f, 0f, 3168f, 1440f)
        val parent = CliHitTargets.viewport("settings_main")
        check(parent != null)
        assertEquals(0f, parent.left)
        assertEquals(1000f, parent.right)
        val child = CliHitTargets.viewport("settings_sub_column")
        check(child != null)
        assertTrue(child.area() > parent.area())
        CliHitTargets.clear()
        val arrive = java.io.File(
            "src/main/java/com/xmankevin/lightspot/cli/CliSettingsArrive.kt",
        ).let { file ->
            if (file.isFile) file.readCode()
            else java.io.File("../app/src/main/java/com/xmankevin/lightspot/cli/CliSettingsArrive.kt").readCode()
        }
        assertTrue(arrive.hasText("settings_main"))
        val finger = java.io.File(
            "src/main/java/com/xmankevin/lightspot/cli/CliFinger.kt",
        ).let { file ->
            if (file.isFile) file.readCode()
            else java.io.File("../app/src/main/java/com/xmankevin/lightspot/cli/CliFinger.kt").readCode()
        }
        assertTrue(finger.hasText("settings_main"))
    }

    @Test
    fun selectingPodcastCardStaysAboveReadArticle() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 40f, 400f, 1000f, 900f)
        CliHitTargets.put("podcast.open.article.ep1", 40f, 520f, 280f, 580f)
        CliHitTargets.put("podcast.transport.play.ep1", 200f, 700f, 280f, 780f)
        val press = CliHitTargets.exclusivePress("podcast.select.ep1")
        check(press != null)
        val article = CliHitTargets.get("podcast.open.article.ep1")
        val play = CliHitTargets.get("podcast.transport.play.ep1")
        check(article != null && play != null)
        val (x, y) = CliHumanPointer.tapPoint(press, 1)
        assertFalse(article.contains(x, y))
        assertFalse(play.contains(x, y))
        CliHitTargets.clear()
    }

    @Test
    fun favoriteAtTitleTopDoesNotFallBackToCardCenter() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 40f, 1100f, 1400f, 1856f)
        CliHitTargets.put("podcast.favorite.toggle.ep1", 1240f, 1116f, 1360f, 1236f)
        CliHitTargets.put("podcast.open.article.ep1", 80f, 1420f, 420f, 1540f)
        CliHitTargets.put("podcast.transport.play.ep1", 600f, 1600f, 760f, 1760f)
        val press = CliHitTargets.exclusivePress("podcast.select.ep1")
        check(press != null)
        val article = CliHitTargets.get("podcast.open.article.ep1")
        val play = CliHitTargets.get("podcast.transport.play.ep1")
        val favorite = CliHitTargets.get("podcast.favorite.toggle.ep1")
        check(article != null && play != null && favorite != null)
        val (x, y) = CliHumanPointer.tapPoint(press, 1)
        assertFalse(article.contains(x, y))
        assertFalse(play.contains(x, y))
        assertFalse(favorite.contains(x, y))
        val card = CliHitTargets.get("podcast.select.ep1")
        check(card != null)
        assertTrue(card.contains(x, y))
        CliHitTargets.clear()
    }

    @Test
    fun cardCenterCoveredByReadArticleIsNotThePress() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 0f, 0f, 1000f, 800f)
        CliHitTargets.put("podcast.open.article.ep1", 200f, 250f, 800f, 550f)
        val card = CliHitTargets.get("podcast.select.ep1")
        val article = CliHitTargets.get("podcast.open.article.ep1")
        check(card != null && article != null)
        assertTrue(article.contains(card.centerX(), card.centerY()))
        val press = CliHitTargets.exclusivePress("podcast.select.ep1")
        check(press != null)
        val (x, y) = CliHumanPointer.tapPoint(press, 1)
        assertFalse(article.contains(x, y))
        assertTrue(card.contains(x, y))
        CliHitTargets.clear()
    }

    @Test
    fun backgroundPageDoesNotEatTheOverlayButton() {
        CliHitTargets.clear()
        CliHitTargets.put("article.close", 40f, 80f, 200f, 240f)
        CliHitTargets.put("home.refresh", 0f, 0f, 1440f, 3168f)
        CliHitTargets.put("home.search", 240f, 80f, 1000f, 240f)
        val press = CliHitTargets.exclusivePress("article.close")
        check(press != null)
        val close = CliHitTargets.get("article.close")
        check(close != null)
        assertEquals(close.left, press.left, 0.1f)
        assertEquals(close.top, press.top, 0.1f)
        assertEquals(close.right, press.right, 0.1f)
        assertEquals(close.bottom, press.bottom, 0.1f)
        CliHitTargets.clear()
    }

    @Test
    fun podcastSelectPressesTheTitleLeftOfTheStar() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 40f, 700f, 1400f, 1500f)
        CliHitTargets.put("podcast.favorite.toggle.ep1", 1240f, 760f, 1360f, 880f)
        CliHitTargets.put("article.card.https://a", 40f, 644f, 1400f, 1444f)
        CliHitTargets.put("podcast.open.article.ep1", 80f, 900f, 420f, 980f)
        val press = CliHitTargets.podcastTitlePress("podcast.select.ep1", null)
        check(press != null)
        assertEquals(760f, press.top, 0.1f)
        assertEquals(880f, press.bottom, 0.1f)
        assertTrue(press.right <= 1240f)
        val article = CliHitTargets.get("podcast.open.article.ep1")
        check(article != null)
        assertTrue(press.bottom <= article.top)
        CliHitTargets.clear()
    }

    @Test
    fun visibleSliceUsesItsOwnGapNotTheTitleUnderTheBar() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 0f, 0f, 1000f, 800f)
        CliHitTargets.put("podcast.open.article.ep1", 200f, 250f, 800f, 550f)
        val visible = CliHitTargets.Box(0f, 200f, 1000f, 800f)
        val press = CliHitTargets.exclusivePressIn("podcast.select.ep1", visible)
        check(press != null)
        assertTrue(press.top >= 200f)
        val article = CliHitTargets.get("podcast.open.article.ep1")
        check(article != null)
        val (x, y) = CliHumanPointer.tapPoint(press, 1)
        assertFalse(article.contains(x, y))
        assertTrue(visible.contains(x, y))
        CliHitTargets.clear()
    }

    @Test
    fun thinTitleGapAboveReadArticleIsStillAPress() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 0f, 0f, 800f, 200f)
        CliHitTargets.put("podcast.open.article.ep1", 0f, 20f, 800f, 200f)
        val press = CliHitTargets.exclusivePress("podcast.select.ep1")
        check(press != null)
        assertTrue(press.height() >= 8f)
        val article = CliHitTargets.get("podcast.open.article.ep1")
        check(article != null)
        val (x, y) = CliHumanPointer.tapPoint(press, 1)
        assertFalse(article.contains(x, y))
        CliHitTargets.clear()
    }

    @Test
    fun buttonCoveringTheWholeTargetIsNotPressed() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 0f, 0f, 400f, 200f)
        CliHitTargets.put("podcast.open.article.ep1", 0f, 0f, 400f, 200f)
        assertNull(CliHitTargets.exclusivePress("podcast.select.ep1"))
        CliHitTargets.clear()
    }

    @Test
    fun childButtonKeepsItsOwnPressInsideTheParentCard() {
        CliHitTargets.clear()
        CliHitTargets.put("podcast.select.ep1", 40f, 400f, 1000f, 900f)
        CliHitTargets.put("podcast.open.article.ep1", 40f, 520f, 280f, 580f)
        val button = CliHitTargets.exclusivePress("podcast.open.article.ep1")
        check(button != null)
        val registered = CliHitTargets.get("podcast.open.article.ep1")
        check(registered != null)
        assertEquals(registered.left, button.left)
        assertEquals(registered.top, button.top)
        assertEquals(registered.right, button.right)
        assertEquals(registered.bottom, button.bottom)
        CliHitTargets.clear()
    }

    @Test
    fun landscapePullRefreshStaysOnTheNewsList() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 200f, 0f, 1100f, 1440f)
        CliHitTargets.putOcclusion("nav_rail", 0f, 0f, 200f, 1440f)
        CliHitTargets.putOcclusion("top_bar", 200f, 0f, 1100f, 180f)
        CliHitTargets.put("home.refresh", 0f, 0f, 3168f, 1440f)
        CliHitTargets.put("nav.tab.home", 16f, 400f, 160f, 560f)
        val box = CliHitTargets.tappable("home.refresh", null)
        check(box != null)
        assertTrue(box.left >= 200f)
        assertTrue(box.top >= 180f)
        assertTrue(box.right <= 1100f)
        assertTrue(box.height() > 80f)
        CliHitTargets.clear()
    }

    @Test
    fun landscapeRightPaneChromeDoesNotShrinkLeftListLane() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 80f, 0f, 800f, 1600f)
        CliHitTargets.put("article.menu", 820f, 0f, 1280f, 88f)
        CliHitTargets.put("article.close", 1200f, 16f, 1264f, 80f)
        CliHitTargets.put("nav.tab.home", 8f, 400f, 72f, 520f, layer = "rail")
        val raw = CliHitTargets.viewport("news")
        check(raw != null)
        val lane = CliListFlingLane.open(raw)
        assertTrue(lane.top < 200f)
        assertTrue(lane.left >= 80f)
        assertTrue(lane.right <= 800f)
        CliHitTargets.clear()
    }

    @Test
    fun prefixResolvesToOnScreenCardNotLiteralDotId() {
        CliHitTargets.clear()
        CliHitTargets.put("article.card.https://a.example/1", 40f, 500f, 1000f, 760f)
        CliHitTargets.put("home.favorite.add.https://a.example/1", 800f, 500f, 1080f, 760f)
        assertEquals(
            "article.card.https://a.example/1",
            CliHitResolve.liveId("article.card."),
        )
        assertEquals(
            "home.favorite.add.https://a.example/1",
            CliHitResolve.liveId("home.favorite.add."),
        )
        assertEquals(null, CliHitTargets.get("article.card."))
        CliHitTargets.clear()
    }

    @Test
    fun listViewportRoundTrip() {
        CliHitTargets.clear()
        CliHitTargets.putViewport("news", 0f, 200f, 1080f, 1600f)
        val box = CliHitTargets.viewport("news")
        assertEquals(540f, box?.centerX())
        assertEquals(900f, box?.centerY())
        CliHitTargets.clear()
    }

    @Test
    fun humanPointerDoesNotHitDeadCenterAndFlingEndsFaster() {
        val box = CliHitTargets.Box(0f, 0f, 200f, 100f)
        val points = (1..16).map { CliHumanPointer.tapPoint(box, salt = it) }
        assertTrue(points.all { it.first in 20f..180f && it.second in 10f..90f })
        assertTrue(points.any { it.first != 100f || it.second != 50f })
        val path = CliHumanPointer.movePath(100f, 800f, 108f, 400f, 12, salt = 3, fling = true)
        assertTrue(path.size >= 8)
        assertTrue(CliHumanPointer.flingEase(0.4f) < 0.4f)
        assertEquals(1f, CliHumanPointer.flingEase(1f), 0.001f)
        assertTrue(CliHumanPointer.pressure(0.2f, up = false) < CliHumanPointer.PressureHold)
        assertEquals(CliHumanPointer.PressureUp, CliHumanPointer.pressure(1f, up = true), 0.001f)
        val xs = path.map { it.x }.toSet()
        assertTrue(xs.size > 1)
    }

    @Test
    fun longSettingsPagesHaveScrollRails() {
        listOf(
            "list.scroll.deepseek",
            "list.scroll.data_cleanup",
            "list.scroll.more_settings",
            "list.scroll.hdr",
            "list.scroll.live",
        ).forEach { id ->
            assertTrue(id, CliListScrollSurfaces.byId.containsKey(id))
        }
        val hdr = CliListScrollSurfaces.byId.getValue("list.scroll.hdr")
        assertEquals("hdr", hdr.surface)
        CliHitTargets.clear()
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=more_settings", hdr, false))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=more_settings", hdr, true))
        val readingMore = CliListScrollSurfaces.byId.getValue("list.scroll.my_ai_profile_reading")
        assertEquals("settings.profile.reading.more", readingMore.settingsL3Command)
        assertFalse(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=my_ai_profile", readingMore, false))
        assertTrue(CliArrivePolicy.alreadyOnTargetSurface("tab=2;sub=my_ai_profile", readingMore, true))
    }

    @Test
    fun warmSkipsWhenMainAlreadyFocused() {
        assertFalse(CliWarmPolicy.shouldLaunchWarmActivity(mainHasFocus = true))
        assertTrue(CliWarmPolicy.shouldLaunchWarmActivity(mainHasFocus = false))
    }

    @Test
    fun heapMoreBelowTheListLaneIsNotAPress() {
        val topBar = CliHitTargets.Box(0f, 0f, 1440f, 550.94f)
        val bottomBar = CliHitTargets.Box(0f, 2776f, 1440f, 3168f)
        fun row(box: CliHitTargets.Box) = CliHitGeometry.visibleListRow(
            box = box,
            topBar = topBar,
            bottomBar = bottomBar,
            navRail = null,
            viewTop = 0f,
            viewHeight = 3168f,
            minHeight = 48f,
        )
        assertNull(row(CliHitTargets.Box(48f, 3003f, 1392f, 3284f)))
        val press = row(CliHitTargets.Box(48f, 2200f, 1392f, 2520f))
        check(press != null)
        assertTrue(press.bottom <= bottomBar.top)
        assertTrue(press.top >= topBar.bottom)
    }

    @Test
    fun revealTravelOnAShortLaneStaysInsideTheLane() {
        val travel = CliHitGeometry.revealTravelPx(500f, 300f, 400f)
        assertEquals(85f, travel, 0.01f)
    }

    @Test
    fun heapMoreSliverOnTheGestureZoneIsNotAPress() {
        val sliver = CliHitTargets.Box(48f, 3129f, 1392f, 3168f)
        assertNull(
            CliHitGeometry.visibleListRow(
                box = sliver,
                topBar = CliHitTargets.Box(0f, 0f, 1440f, 550f),
                bottomBar = CliHitTargets.Box(0f, 2923f, 1440f, 3168f),
                navRail = null,
                viewTop = 0f,
                viewHeight = 3168f,
                bottomInset = 84f,
                minHeight = 48f,
            ),
        )
    }

    @Test
    fun articlePressStaysInsideTheListLane() {
        val row = CliHitTargets.Box(48f, 897f, 1400f, 1302f)
        val lane = CliHitTargets.Box(0f, 485f, 1440f, 1048f)
        val press = CliHitGeometry.pressInsideListLane(row, lane, minHeight = 80f)
        check(press != null)
        assertTrue(press.centerY() <= lane.bottom)
        assertTrue(press.centerY() < 1092f)
        assertNull(
            CliHitGeometry.pressInsideListLane(
                CliHitTargets.Box(48f, 1000f, 1400f, 1302f),
                lane,
                minHeight = 80f,
            ),
        )
    }

    @Test
    fun articleCardBelowTheBottomBarScrollsTowardTheEnd() {
        assertTrue(CliHitGeometry.scrollTowardEnd(3107f, 485f, 2923f))
        val travel = CliHitGeometry.revealTravelPx(3107f, 485f, 2923f)
        assertTrue(travel > 1200f)
        assertTrue(travel < (2923f - 485f) * 0.85f + 1f)
    }

    @Test
    fun heapMoreUnderTheTopBarScrollsTowardTheStart() {
        assertFalse(CliHitGeometry.scrollTowardEnd(450f, 666f, 1048f))
        assertTrue(CliHitGeometry.scrollTowardEnd(900f, 666f, 1048f))
        val travel = CliHitGeometry.revealTravelPx(450.5f, 666.0788f, 1048f)
        assertTrue(travel > 300f)
        assertTrue(travel < 382f * 0.85f + 1f)
    }

    @Test
    fun landscapeHeapMoreAboveTheGestureZoneStaysTappable() {
        val card = CliHitTargets.Box(200f, 1280f, 1500f, 1420f)
        val rail = CliHitTargets.Box(0f, 0f, 180f, 1440f)
        val topBar = CliHitTargets.Box(0f, 0f, 3168f, 400f)
        val relaxed = CliHitGeometry.visibleListRow(
            box = card,
            topBar = topBar,
            bottomBar = null,
            navRail = rail,
            viewTop = 0f,
            viewHeight = 1440f,
            bottomInset = 84f,
            minHeight = 48f,
        )
        check(relaxed != null)
        assertTrue(relaxed.height() >= 48f)
        assertTrue(relaxed.bottom <= 1440f - 84f)
        assertNull(
            CliHitGeometry.visibleListRow(
                box = card,
                topBar = topBar,
                bottomBar = null,
                navRail = rail,
                viewTop = 0f,
                viewHeight = 1440f,
                bottomInset = 84f,
                minHeight = 80f,
            ),
        )
    }

    @Test
    fun landscapeNavRailDoesNotHideArticleCard() {
        val card = CliHitTargets.Box(0f, 786f, 1500f, 1191f)
        val topBar = CliHitTargets.Box(0f, 0f, 3168f, 485f)
        val rail = CliHitTargets.Box(0f, 0f, 320f, 1440f)
        val visible = CliHitGeometry.visibleListRow(
            box = card,
            topBar = topBar,
            bottomBar = null,
            navRail = rail,
            viewTop = 0f,
            viewHeight = 1440f,
        )
        check(visible != null)
        assertTrue(visible.centerY() > 485f + 48f)
        assertTrue(visible.centerY() < 1440f - 48f)
        assertTrue(visible.left >= 320f)
    }

    @Test
    fun rowSliceBelowTheTopBarStaysTappable() {
        val topBar = CliHitTargets.Box(0f, 0f, 1080f, 420f)
        val stickingOut = CliHitGeometry.visibleListRow(
            box = CliHitTargets.Box(40f, 200f, 1000f, 520f),
            topBar = topBar,
            bottomBar = null,
            navRail = null,
            viewTop = 0f,
            viewHeight = 2400f,
        )
        check(stickingOut != null)
        assertTrue(stickingOut.centerY() > topBar.bottom)
        assertTrue(stickingOut.top >= topBar.bottom)
        assertNull(
            CliHitGeometry.visibleListRow(
                box = CliHitTargets.Box(40f, 380f, 1000f, 460f),
                topBar = topBar,
                bottomBar = null,
                navRail = null,
                viewTop = 0f,
                viewHeight = 2400f,
            ),
        )
    }
}
