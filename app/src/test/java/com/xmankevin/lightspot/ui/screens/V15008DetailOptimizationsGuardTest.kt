package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V15008DetailOptimizationsGuardTest {
    @Test
    fun pullFollowsFingerWithDampingAndLine() {
        assertEquals(0f, dampHomePull(0f, 150f), 0.01f)
        assertTrue(dampHomePull(150f, 150f) < 150f)
        assertTrue(dampHomePull(600f, 150f) > dampHomePull(150f, 150f))
        assertFalse(homePullShouldRefresh(55f, 56f))
        assertTrue(homePullShouldRefresh(56f, 56f))
    }

    @Test
    fun homeRefreshButtonIsGoneAndPullUsesExistingCalls() {
        val row = SourceGuard.read("ui/screens/HomeScreenSearchRow.kt")
        val pull = SourceGuard.read("ui/screens/HomePullRefresh.kt")
        val refresh = SourceGuard.read("ui/screens/HomeFeedRefresh.kt")
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val homePull = SourceGuard.read("ui/screens/HomeScreenPullRefresh.kt")
        assertFalse(row.hasCode("Icons.Default.Refresh"))
        assertFalse(row.hasCode("viewModel.refresh()"))
        assertTrue(homePull.hasCode("onRefresh = { viewModel.refresh() }"))
        assertTrue(home.hasCode("onStop = { viewModel.cancelRefresh() }"))
        assertTrue(pull.hasText("下拉刷新"))
        assertTrue(pull.hasText("松手刷新"))
        assertTrue(pull.hasText("正在刷新"))
        assertTrue(pull.hasText("自动刷新中"))
        assertTrue(pull.hasText("刷新成功"))
        assertTrue(pull.hasText("刷新失败"))
        assertTrue(pull.hasText("部分刷新成功"))
        assertTrue(pull.hasCode("Icons.Default.SyncProblem"))
        assertTrue(pull.hasCode("kind == HomePullCloseKind.PartialSuccess && !successHoldDone"))
        assertTrue(pull.hasCode("state.showPartialSuccess = false"))
        assertTrue("没有胶囊可收时旧结果要丢掉", pull.hasCode("if (!state.holding && !closing)"))
        val label = pull.substringAfter("val label = when {").substringBefore("val scheme")
        assertTrue(label.indexOf("state.awaitingTriage") < label.indexOf("state.showPartialSuccess"))
        assertTrue(pull.hasText("刷新已取消"))
        assertTrue(pull.hasCode("InboxTriageRefreshTipPolicy.CANCELLED"))
        assertTrue(
            SourceGuard.read("data/insight/triage/InboxTriageRefreshTipPolicy.kt").hasText("分流已取消"),
        )
        assertTrue(pull.hasText("已在 1 分钟内刷新"))
        assertFalse(refresh.hasText("已在 1 分钟内刷新"))
        assertTrue(pull.hasCode("Icons.Default.Schedule"))
        assertEquals(HomePullCloseKind.Cooldown, homePullCloseKind(cancelled = false, blocked = true))
        assertEquals(HomePullCloseKind.Success, homePullCloseKind(cancelled = false, blocked = false))
        assertEquals(HomePullCloseKind.Failed, homePullCloseKind(cancelled = false, blocked = false, failed = true))
        assertEquals(
            HomePullCloseKind.PartialSuccess,
            homePullCloseKind(cancelled = false, blocked = false, partial = true),
        )
        assertEquals(HomePullCloseKind.Cancelled, homePullCloseKind(cancelled = true, blocked = true))
        assertFalse(homePullReboundShouldSkip(0, 20, 56f))
        assertTrue(homePullReboundShouldSkip(0, 56, 56f))
        assertTrue(homePullReboundShouldSkip(0, 200, 56f))
        assertTrue(homePullReboundShouldSkip(2, 0, 56f))
        assertFalse(homePullReboundShouldSkip(2, 0, 0f))
        assertTrue(pull.hasCode("UnifiedCapsuleButton("))
        assertTrue(pull.hasCode("LocalUnifiedInteractiveChromeHostAlpha provides glowHostAlpha"))
        assertTrue(pull.hasCode("state.capsuleAlpha"))
        assertFalse(pull.hasText("点一下停止"))
        assertTrue(homePull.hasCode("translationY = state.contentOffsetPx"))
        assertFalse(pull.hasCode("rememberLayerBackdrop"))
    }

    @Test
    fun tabsAndPodcastPageAndSummaryHeight() {
        val tabs = SourceGuard.read("ui/business/BottomToolbarTabRow.kt")
        assertTrue(tabs.hasText("聚光"))
        assertTrue(tabs.hasText("听见"))
        assertTrue(tabs.hasText("书房"))
        assertTrue(tabs.hasText("home"))
        assertTrue(tabs.hasText("podcast"))
        assertTrue(tabs.hasText("settings"))
        val podcast = SourceGuard.read("ui/screens/PodcastFullScreen.kt")
        assertFalse(podcast.hasCode("Icons.Default.MoreVert"))
        assertTrue(podcast.hasText("podcast.player.favorite"))
        val controls = SourceGuard.read("ui/screens/PodcastFullScreenPlaybackControls.kt")
        assertTrue(controls.hasCode("ShareDropdown("))
        assertTrue(controls.hasCode("SpeedDropdown("))
        assertTrue(controls.hasCode("Arrangement.spacedBy(8.dp"))
        val elapsed = SourceGuard.read("ui/business/PodcastPlaybackProgressLabels.kt")
        assertTrue(elapsed.hasCode("onSurfaceVariant"))
        val summary = SourceGuard.read("ui/business/SummaryCard.kt")
        assertTrue(summary.hasCode("SummaryContentCollapsedHeight"))
        assertFalse(summary.hasCode("SummaryContentEmptyHeight"))
    }

    @Test
    fun deferredRefreshStillArmsTriageOnTheCapsule() {
        val refreshFeeds = KotlinAst.function(
            KotlinAst.parseMain("ui/screens/HomeFeedRefreshApply.kt"),
            "refreshFeeds",
        )
        assertEquals(3, KotlinAst.callCount(refreshFeeds, "schedulePullTriageFollowAfterRefresh"))
        val schedule = KotlinAst.function(
            KotlinAst.parseMain("ui/screens/HomeFeedRefresh.kt"),
            "schedulePullTriageFollowAfterRefresh",
        )
        assertTrue(schedule.bodyExpression?.text.orEmpty().hasCode("if (_pullTriageFollowPending.value) return"))
    }

    @Test
    fun backToTopRegistersWhenAnchorAppears() {
        val chrome = SourceGuard.read("ui/unified/chrome/LayerBackdropFloatingChrome.kt")
        val threshold = SourceGuard.read("ui/unified/UnifiedBackToTopScroll.kt")
        assertTrue(chrome.hasCode("LaunchedEffect(active, anchorReady, token)"))
        assertTrue(threshold.hasCode("firstVisibleItemIndex > 0"))
        assertTrue(threshold.hasCode("firstVisibleItemScrollOffset > viewportHeight / 2"))
    }

    @Test
    fun webSearchUsesUnifiedDeepSeekKey() {
        val engine = SourceGuard.read("data/remote/websearch/DeepSeekWebSearchEngine.kt")
        val factory = SourceGuard.read("data/remote/websearch/WebSearchProviderFactory.kt")
        assertTrue(engine.hasCode("getEffectiveApiKey()"))
        assertFalse(engine.hasCode("BuildConfig.DEEPSEEK_API_KEY"))
        assertFalse(factory.hasCode("apiKey.first()"))
        val hits = SourceGuard.relativePaths { _, text ->
            text.hasCode("BuildConfig.DEEPSEEK_API_KEY")
        }
        assertEquals(emptySet<String>(), hits)
        assertTrue(SourceGuard.read("data/remote/DeepSeekCallGuard.kt").hasCode("getEffectiveApiKey()"))
    }

    @Test
    fun oldWebSearchProvidersAreGone() {
        val hits = SourceGuard.relativePaths { _, text ->
            text.hasCode("BoChaWebSearchProvider") ||
                text.hasCode("SerperWebSearchProvider") ||
                text.hasCode("BuildConfig.BOCHA_API_KEY") ||
                text.hasCode("BuildConfig.SERPER_API_KEY")
        }
        assertTrue(hits.toString(), hits.isEmpty())
    }

    @Test
    fun feedAndHabitCards_heightFollowsContentWithoutMorph() {
        for (rel in listOf(
            "ui/business/feed/FeedCard.kt",
            "ui/business/feed/FeedCardScrollLite.kt",
            "ui/unified/UnifiedAuroraHabitCard.kt",
        )) {
            assertTrue("$rel 高度须一次到位", SourceGuard.read(rel).hasCode("animateContentSize = false"))
        }
    }
}
