package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomeTabLayerCompositionTest {

    /**
     * 竖屏播客全页从迷你播放器长出 / 收回时，下层 TAB 照常绘制：停画会把收起后露出来的原页面清成空白。
     * 下层仍只按离屏规则跳过绘制，不得为省绘制卸树。
     */
    @Test
    fun tabLayersUnderPortraitFullscreen_skipDrawOnlyWhenPageSettled() {
        val pager = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        val podcast = readMain("ui/LightSpotPodcastTabLayer.kt")
        val composition = readMain("ui/HomeTabLayerComposition.kt")
        val grow = readMain("ui/unified/FluxPaneMotion.kt")
        val cover = readMain("ui/unified/FluxCoverMotion.kt")
        val fullScreen = readMain("ui/screens/PodcastFullScreenSlideLayer.kt")
        // 停画看全页真的长满且不透明：按固定时长估「已盖住」会在长出途中把背后清空。
        assertFalse(composition.hasCode("TabLayersCoverEnterSettleMs"))
        assertTrue(fullScreen.hasCode("hidesCoveredParentWhenSettled = !padPane"))
        assertTrue(grow.hasCode("settledRing.settledCovers.add(covers)"))
        assertTrue(grow.hasCode("grow.progress.value >= 0.9999f"))
        assertTrue(grow.hasCode("grow.contentAlpha.value >= 0.9999f"))
        assertTrue(cover.hasCode("fun hiddenBySettledPage()"))
        // 文章 / 面板 / 弹窗录首页快照时不得停画（mem-283）。
        assertTrue(composition.hasCode("!articleOccluding.value"))
        assertTrue(composition.hasCode("overlaySession?.value != true"))
        assertTrue(pager.hasCode("rememberTabLayersHiddenUnderFullPage(portraitArticleOccludingTabs)"))
        assertTrue(
            pager.hasCode(
                "if ((shouldDrawKeptTabLayer(selectedTab == 0, homeOffset) || homeLeaving) && !tabsHiddenUnderFullPage())",
            ),
        )
        assertTrue(
            pager.hasCode(
                "if ((shouldDrawKeptTabLayer(selectedTab == 2, settingsOffset) || settingsLeaving) && !tabsHiddenUnderFullPage())",
            ),
        )
        assertTrue(pager.hasCode("tabsHiddenUnderFullPage = tabsHiddenUnderFullPage"))
        assertTrue(
            podcast.hasCode(
                "if ((shouldDrawKeptTabLayer(selectedTab == 1, podcastOffset) || podcastStillLeaving) && !tabsHiddenUnderFullPage())",
            ),
        )
        assertFalse("只停画，禁止为省绘制卸树", composition.hasCode("Box(Modifier.fillMaxSize()); return"))
    }

    @Test
    fun coldStartHomeTab_doesNotComposePodcastOrSettings() {
        assertFalse(
            shouldComposeHomeTabLayer(
                isSelected = false,
                keepAlive = false,
                occluded = false,
            ),
        )
        assertFalse(
            shouldMarkHomeTabLayerKeepAlive(isSelected = false, offset = 1f),
        )
        assertFalse(
            shouldMarkHomeTabLayerKeepAlive(isSelected = false, offset = -1f),
        )
    }

    @Test
    fun selectedTab_alwaysComposesEvenIfOccluded() {
        assertTrue(
            shouldComposeHomeTabLayer(
                isSelected = true,
                keepAlive = false,
                occluded = true,
            ),
        )
        assertTrue(shouldMarkHomeTabLayerKeepAlive(isSelected = true, offset = 1f))
    }

    @Test
    fun keepAlive_survivesArticleOcclusion() {
        assertTrue(
            shouldComposeHomeTabLayer(
                isSelected = false,
                keepAlive = true,
                occluded = false,
            ),
        )
        assertTrue(
            "已访问设置不得因文章 overlay 卸树，否则关文章后切设置会 first_compose 卡顿",
            shouldComposeHomeTabLayer(
                isSelected = false,
                keepAlive = true,
                occluded = true,
            ),
        )
        assertFalse(
            shouldComposeHomeTabLayer(
                isSelected = false,
                keepAlive = false,
                occluded = true,
            ),
        )
    }

    @Test
    fun visitedHomeTab_staysComposedAndSkipsDrawWhenFullyOffscreen() {
        assertTrue(
            shouldComposeHomeTabLayer(
                isSelected = false,
                keepAlive = true,
                occluded = false,
            ),
        )
        assertFalse(shouldDrawKeptTabLayer(isSelected = false, offset = -1f))
        assertFalse(shouldDrawKeptTabLayer(isSelected = false, offset = 1f))
        assertTrue(shouldDrawKeptTabLayer(isSelected = false, offset = -0.5f))
        assertTrue(shouldDrawKeptTabLayer(isSelected = true, offset = 0f))
        assertTrue(
            "选中必须绘制，否则预挂 skip-draw 后卡片高度动画会把设置卡收成 0",
            shouldDrawKeptTabLayer(isSelected = true, offset = 1f),
        )
        assertFalse(tabLayerHitLive(isSelected = false, offset = 2f, leavingVisible = false))
        assertTrue(tabLayerHitLive(isSelected = false, offset = 2f, leavingVisible = true))
        assertTrue(tabLayerHitLive(isSelected = false, offset = 0.4f, leavingVisible = false))
        assertTrue(tabLayerHitLive(isSelected = true, offset = 0f, leavingVisible = false))
        val pager = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        val podcast = readMain("ui/LightSpotPodcastTabLayer.kt")
        assertTrue(pager.hasCode("LocalCliHitLive provides rememberTabLayerHitLive("))
        assertTrue(podcast.hasCode("LocalCliHitLive provides rememberTabLayerHitLive("))
        assertFalse(pager.hasCode("LocalCliHitLive provides tabLayerHitLive("))
        assertFalse(podcast.hasCode("LocalCliHitLive provides tabLayerHitLive("))
        assertTrue(pager.hasCode("LocalCliHitLive provides true"))
        assertTrue(podcast.hasCode("LocalCliHitLive provides true"))
        assertTrue(
            pager.hasCode("if (shouldMarkHomeTabLayerKeepAlive(selectedTab == 0, homeOffset))"),
        )
        assertTrue(pager.hasCode("homeTabKeepAlive = true"))
        assertTrue(pager.hasCode("shouldDrawKeptTabLayer(selectedTab == 0, homeOffset)"))
        assertTrue(podcast.hasCode("shouldDrawKeptTabLayer(selectedTab == 1, podcastOffset)"))
        assertTrue(pager.hasCode("shouldDrawKeptTabLayer(selectedTab == 2, settingsOffset)"))
        assertTrue(pager.hasCode("if (composeHomeTabLayer)"))
        assertFalse(
            "资讯离屏不得再整棵卸树（切回会重挂 Feed 卡顿）",
            pager.hasCode("homeTabKeepAlive = shouldMarkHomeTabLayerKeepAlive(selectedTab == 0, homeOffset)"),
        )
    }

    @Test
    fun slidingIn_marksKeepAliveBeforeFullyOffscreen() {
        assertTrue(shouldMarkHomeTabLayerKeepAlive(isSelected = false, offset = 0.5f))
        assertFalse(shouldMarkHomeTabLayerKeepAlive(isSelected = false, offset = 0.99f))
        assertTrue(shouldMarkHomeTabLayerKeepAlive(isSelected = false, offset = 0.98f))
    }

    @Test
    fun tabBar_appliesContentOnClickFrame_glowStaysOnButton() {
        val tabBar = readMain("ui/unified/UnifiedAdaptiveTabBar.kt")
        val selectTab = tabBar.substringAfter("val selectTab: (Int) -> Unit = {")
            .substringBefore("Box(modifier = modifier.fillMaxSize())")
        assertTrue(
            "点 TAB 当帧换页，不得再 rememberDeferredHomeTabSwitch 推迟 selectedTab",
            selectTab.hasCode("onItemSelected(dest)"),
        )
        assertFalse(tabBar.hasCode("rememberDeferredHomeTabSwitch"))
        assertFalse(readMain("ui/HomeTabSwitchDefer.kt").hasCode("rememberDeferredHomeTabSwitch"))
        assertTrue(
            "选中态须当帧跟上，不得等内容树",
            tabBar.hasCode("pendingIndex") && tabBar.hasCode("visualIndex"),
        )
        assertFalse(
            "TAB 栏禁止加速松手消散（不得缩短正常消散曲线；双播应靠预选连续/上升沿修复）",
            tabBar.hasCode("accelerateReleaseForNavigation()"),
        )
        val pager = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        assertFalse(pager.hasCode("offscreenTabLayersReady"))
        assertTrue(pager.hasCode("HomeTabLiteIdleWarmup("))
        assertTrue(pager.hasCode("ProvideFirstTabMountSnap"))
        assertTrue(pager.hasText("podcast_layer first_compose"))
        assertTrue(pager.hasText("settings_layer first_compose"))
        assertTrue(readMain("ui/HomeTabTrace.kt").hasText("LS.Home.Tab"))
        val physics = readMain("ui/unified/chrome/UnifiedInteractiveChromePhysics.kt")
        assertTrue(physics.hasText("release_clock start"))
        assertTrue(physics.hasText("release_hitch"))
        assertTrue(physics.hasText("release_clock done"))
    }

    @Test
    fun idleWarmup_isInvisibleSkipC_andNotColdStartFrameTwo() {
        assertTrue(HomeTabLiteIdleWarmupDeferFrames >= 8)
        val warmup = readMain("ui/HomeTabLiteIdleWarmup.kt")
        assertTrue(warmup.hasCode("LocalSkipUnifiedCardSolutionCBackdrop provides true"))
        assertTrue(warmup.hasCode("size(0.dp)"))
        assertFalse(warmup.hasCode("podcastPlaybackController.connect()"))
        assertFalse(warmup.hasCode("UnifiedPodcastCard"))
        val pager = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        val keepAlive = readMain("ui/HomeTabSettingsIdleKeepAlive.kt")
        val snap = readMain("ui/HomeTabSwitchDefer.kt")
        val warmupVm = readMain("MainActivityShellViewModelWarmup.kt")
        assertTrue(pager.hasCode("HomeTabSettingsIdleKeepAlive("))
        assertTrue(pager.hasCode("ProvideFirstTabMountSnap(visible = selectedTab == 2)"))
        assertFalse(pager.hasCode("settingsIdleRasterize"))
        assertFalse(pager.hasCode("settingsWarmLayer"))
        assertFalse(pager.hasCode("rememberGraphicsLayer"))
        assertTrue(snap.hasCode("if (!visible) return@LaunchedEffect"))
        assertFalse(
            "禁止把设置层画进首页（会把 UnifiedCard 高度收成 0）",
            pager.hasCode("settingsPrimeDraw"),
        )
        assertFalse(
            "预挂设置不得包 LocalSkipUnifiedCardSolutionCBackdrop",
            pager.hasCode("LocalSkipUnifiedCardSolutionCBackdrop"),
        )
        assertTrue(keepAlive.hasText("settings_layer idle_keepalive"))
        assertTrue(keepAlive.hasCode("shouldIdleKeepAliveSettingsTabLayer()"))
        assertFalse(keepAlive.hasCode("idle_raster"))
        assertFalse(keepAlive.hasCode("onIdleRasterizeChange"))
        assertFalse(keepAlive.hasCode("idle_prime_draw"))
        assertFalse(pager.hasCode("shouldSkipOffscreenTabSolutionCBackdrop"))
        assertTrue(warmupVm.hasCode("idleKeepAliveSettingsTabDeferFrames()"))
        assertTrue(warmupVm.hasCode("autoRefreshOnLaunchDelayMs()"))
        assertFalse(
            "13 个设置 VM 不得在首帧下一拍装配",
            warmupVm.contains("withFrameNanos { }\n        needed = true"),
        )
        val tabTrace = readMain("ui/HomeTabTrace.kt")
        assertTrue(tabTrace.hasText("LS.Home.Tab"))
        assertTrue(tabTrace.hasCode("if (!BuildConfig.DEBUG) return"))
        assertFalse(
            "禁止空闲预挂播客整树（会 connect MediaController）",
            pager.hasCode("podcast_layer idle_keepalive"),
        )
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)
}
