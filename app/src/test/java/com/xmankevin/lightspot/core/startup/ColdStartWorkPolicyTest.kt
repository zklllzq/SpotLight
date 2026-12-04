package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.ui.screens.startup.ColdStartBrandSplashPolicy

class ColdStartWorkPolicyTest {

    @Test
    fun splash_waitsForHomeTree_notEmptyHost() {
        assertFalse(ColdStartWorkPolicy.shouldPruneFeedCacheOnHomeReadyPath())
        assertFalse(ColdStartWorkPolicy.shouldEnsurePreVecRunningBeforeStartupReady())
        assertFalse(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = false,
                inboxPeekReady = true,
                signaturesPeekReady = true,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = true,
                inboxPeekReady = false,
                signaturesPeekReady = true,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = true,
                inboxPeekReady = true,
                signaturesPeekReady = false,
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = true,
                inboxPeekReady = true,
                signaturesPeekReady = true,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = false,
                feedPeekReady = true,
                inboxPeekReady = true,
                signaturesPeekReady = true,
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = true,
                inboxPeekReady = false,
                signaturesPeekReady = false,
                inboxLayoutInFeedPeek = true,
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = true,
                inboxPeekReady = false,
                signaturesPeekReady = false,
                feedEmpty = true,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldAttachHomeTree(
                surfaceIsHome = true,
                feedPeekReady = false,
                inboxPeekReady = false,
                signaturesPeekReady = false,
                feedEmpty = true,
            ),
        )
        assertTrue(ColdStartWorkPolicy.shouldPublishEmptyFirstScreenWhenCacheMissing())
        val attachSrc = SourceGuard.readExact("core/startup/ColdStartWorkPolicy.kt")
            .let { KotlinAst.functionTail(it, "shouldAttachHomeTree") }
        assertFalse("筛选不得作为 Splash 挂树闸", attachSrc.hasCode("filterPeekReady"))
        assertFalse(ColdStartWorkPolicy.shouldSkipSplashExitTransition())
        assertTrue(ColdStartWorkPolicy.shouldPublishFirstScreenPeekBeforeFullCache())
        assertFalse(ColdStartWorkPolicy.shouldLoadFullFeedCacheBeforeHomeFirstFrame())
        assertEquals(24, ColdStartWorkPolicy.firstScreenPeekItemLimit())
        assertTrue(ColdStartWorkPolicy.shouldSliceFirstScreenSnapshotToPeekLimit())
        assertFalse(
            ColdStartWorkPolicy.shouldOmitUncategorizedLeftoverOnColdStartPeek(
                withinStableWindow = true,
                uiItemCount = 24,
                completeItemCount = 543,
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldOmitUncategorizedLeftoverOnColdStartPeek(
                withinStableWindow = true,
                uiItemCount = 24,
                completeItemCount = 24,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldOmitUncategorizedLeftoverOnColdStartPeek(
                withinStableWindow = true,
                uiItemCount = 543,
                completeItemCount = 543,
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldOmitUncategorizedLeftoverOnColdStartPeek(
                withinStableWindow = false,
                uiItemCount = 24,
                completeItemCount = 543,
            ),
        )
        assertFalse(ColdStartWorkPolicy.isIncompletePeekFirstScreen())
        assertFalse(ColdStartWorkPolicy.isOversizedFirstScreenForPaint(24))
        assertTrue(ColdStartWorkPolicy.isOversizedFirstScreenForPaint(543))
        assertEquals(543, ColdStartWorkPolicy.fullItemCountFromSignature("543:a#1:b#2"))
        assertTrue(
            ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = true,
                presentInNext = false,
                anomalySignature = "sig-1",
                readSignatures = setOf("sig-1"),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = true,
                presentInNext = false,
                anomalySignature = "sig-1",
                readSignatures = emptySet(),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = false,
                presentInNext = false,
                anomalySignature = null,
                readSignatures = setOf("sig-1"),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = true,
                presentInNext = true,
                anomalySignature = "sig-1",
                readSignatures = setOf("sig-1"),
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldDropSeatedAnomalyHeap(
                isAnomaly = true,
                presentInNext = false,
                anomalySignature = "sig-1",
                readSignatures = emptySet(),
                ignored = true,
            ),
        )
        assertFalse(ColdStartWorkPolicy.shouldReorderHomeHeaps(explicitEvent = false))
        assertTrue(ColdStartWorkPolicy.shouldPinCompleteInboxHeapMembersOnFirstScreen())
        assertTrue(ColdStartWorkPolicy.shouldKeepDatePeekItemsSeparateFromHeapPayload())
        assertTrue(ColdStartWorkPolicy.shouldKeepSnapshotSeatedHeapOrder())
        assertTrue(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "k1",
                storeTriageKey = "k1",
                snapshotHeapIds = listOf("a", "b"),
                storeHeapIds = listOf("b", "a"),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "old",
                storeTriageKey = "new",
                snapshotHeapIds = listOf("a", "b"),
                storeHeapIds = listOf("a", "b"),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "k1",
                storeTriageKey = "k1",
                snapshotHeapIds = listOf("a"),
                storeHeapIds = listOf("a", "c"),
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "k1",
                storeTriageKey = "k1",
                snapshotHeapIds = listOf("a", "uncategorized"),
                storeHeapIds = listOf("a"),
                ignoreHeapIds = setOf("uncategorized"),
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "k1",
                storeTriageKey = null,
                snapshotHeapIds = listOf("a"),
                storeHeapIds = emptyList(),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
                snapshotTriageKey = "k1",
                storeTriageKey = "k1",
                snapshotHeapIds = emptyList(),
                storeHeapIds = listOf("a"),
            ),
        )
        assertTrue(ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(12))
        assertTrue(ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(80))
        assertTrue(ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(113))
        assertFalse(ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(0))
        assertFalse(ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(927))
        assertEquals(240, ColdStartWorkPolicy.maxPersistedInboxHeapRecords())
        assertTrue(ColdStartWorkPolicy.shouldReorderHomeHeaps(explicitEvent = true))
        assertTrue(ColdStartWorkPolicy.shouldPreservePersistedHeapRecordOrder(explicitReorderEvent = false))
        assertFalse(ColdStartWorkPolicy.shouldPreservePersistedHeapRecordOrder(explicitReorderEvent = true))
        assertFalse(
            ColdStartWorkPolicy.shouldAnimateHeapScrollAnchor(
                withinColdStartLock = true,
                previousHeapIds = listOf("a"),
                nextHeapIds = listOf("b", "a"),
            ),
        )
        assertFalse(
            ColdStartWorkPolicy.shouldAnimateHeapScrollAnchor(
                withinColdStartLock = false,
                previousHeapIds = listOf("a"),
                nextHeapIds = listOf("a", "b"),
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldAnimateHeapScrollAnchor(
                withinColdStartLock = false,
                previousHeapIds = listOf("a"),
                nextHeapIds = listOf("b", "a"),
            ),
        )
        assertEquals(
            3400L,
            ColdStartWorkPolicy.homeFeedPlacementFreezeMs(
                remainingStableMs = 3_000L,
                minAppearSkipMs = 1_520L,
            ),
        )
        assertTrue(ColdStartWorkPolicy.shouldDeferFullFeedFlushWhileScrolling())
        assertEquals(8_000L, ColdStartWorkPolicy.articleAutoCacheFirstForegroundDelayMs())
        assertTrue(ColdStartWorkPolicy.shouldDeferArticleAutoCacheWhileListBusy())
        assertFalse(
            ColdStartWorkPolicy.shouldDeferDiskFeedHydration(
                uiPerformanceProtected = false,
                pointerOrScrollBusy = false,
            ),
        )
        assertTrue(
            ColdStartWorkPolicy.shouldDeferDiskFeedHydration(
                uiPerformanceProtected = false,
                pointerOrScrollBusy = true,
            ),
        )
        assertFalse(ColdStartWorkPolicy.shouldAcceptFeedMutationAutoCache(processUptimeMs = 2_500L))
        assertTrue(ColdStartWorkPolicy.shouldAcceptFeedMutationAutoCache(processUptimeMs = 8_000L))
        assertEquals(400L, ColdStartWorkPolicy.autoRefreshOnLaunchDelayMs())
        assertTrue(ColdStartWorkPolicy.shouldIdleKeepAliveSettingsTabLayer())
        assertEquals(8, ColdStartWorkPolicy.idleKeepAliveSettingsTabDeferFrames())
        assertEquals(500L, ColdStartWorkPolicy.idleKeepAliveSettingsTabDelayMs())
        val policySrc = SourceGuard.readFamily("core/startup/ColdStartWorkPolicy.kt")
        assertFalse(policySrc.hasCode("idleRasterizeSettingsTabFrames"))
        assertTrue(
            "设置预挂须晚于 Displayed 与自动刷新，且须短于用户首次切 TAB（约 1.5s）",
            ColdStartWorkPolicy.idleKeepAliveSettingsTabDelayMs() >=
                ColdStartWorkPolicy.autoRefreshOnLaunchDelayMs() &&
                ColdStartWorkPolicy.idleKeepAliveSettingsTabDelayMs() <= 800L,
        )
        assertEquals(4_500L, ColdStartWorkPolicy.preVecEnsureRunningAfterActivityResumedDelayMs())
        assertEquals(4_500L, ColdStartWorkPolicy.remainingPreVecEnsureDelayMs(0L))
        assertEquals(0L, ColdStartWorkPolicy.remainingPreVecEnsureDelayMs(4_500L))
        assertEquals(2_000L, ColdStartWorkPolicy.remainingAiInsightScheduleDelayMs(0L))
        assertEquals(800L, ColdStartWorkPolicy.remainingAiInsightScheduleDelayMs(1_200L))
        assertEquals(0L, ColdStartWorkPolicy.remainingAiInsightScheduleDelayMs(5_000L))
        assertEquals(3_000L, ColdStartWorkPolicy.remainingPackedVectorHydrateDelayMs(0L))
        assertEquals(0L, ColdStartWorkPolicy.remainingPackedVectorHydrateDelayMs(3_000L))
        assertTrue(
            ColdStartWorkPolicy.packedVectorHydrateAfterProcessStartMs() <
                ColdStartWorkPolicy.preVecEnsureRunningAfterActivityResumedDelayMs(),
        )
        assertEquals(
            ColdStartWorkPolicy.articleAutoCacheFirstForegroundDelayMs(),
            ColdStartWorkPolicy.remainingDisplayCopyOrphanSweepDelayMs(0L),
        )
        assertEquals(0L, ColdStartWorkPolicy.remainingDisplayCopyOrphanSweepDelayMs(60_000L))
        assertTrue(ColdStartWorkPolicy.shouldWaitHomeFeedIdleBeforePreVecEnsureRunning())
        assertFalse(ColdStartWorkPolicy.shouldPersistFirstScreenSnapshotDuringInboxPreload())
        assertTrue(
            ColdStartWorkPolicy.shouldHoldFullFeedUiReplace(pointerOrScrollBusy = true),
        )
        assertFalse(
            "空闲必须把完整资讯写进列表，禁止再等空闲窗或分页",
            ColdStartWorkPolicy.shouldHoldFullFeedUiReplace(pointerOrScrollBusy = false),
        )
        assertTrue(
            "签名还没发布时禁止把 24 条前缀当成未灌完去抢磁盘",
            ColdStartWorkPolicy.feedUiCoversWarmedCache(uiCount = 24, warmedSignature = "0"),
        )
        assertFalse(
            ColdStartWorkPolicy.feedUiCoversWarmedCache(uiCount = 24, warmedSignature = "800:a|b"),
        )
        assertTrue(
            ColdStartWorkPolicy.feedUiCoversWarmedCache(uiCount = 800, warmedSignature = "800:a|b"),
        )
    }

    @Test
    fun homeFeed_holdsFullReplaceUntilPointerIdle() {
        val lazy = SourceGuard.readExact("ui/screens/home/HomeFeedLazySection.kt")
        assertTrue(lazy.hasCode("DragInteraction.Start"))
        assertTrue(lazy.hasCode("inProgress || pointerDown"))
        assertFalse(
            "禁止滑到列表底再加载下一段",
            lazy.hasCode("onViewportNearEnd"),
        )
        assertFalse(lazy.hasCode("layoutInfo"))
        val home = SourceGuard.readExact("ui/screens/HomeScreen.kt")
        assertTrue(home.hasCode("noteHomeFeedListBusy"))
        assertFalse(home.hasCode("onViewportNearEnd"))
        assertFalse(home.hasCode("publishNextStaged"))
        val refresh = SourceGuard.readExact("ui/screens/HomeFeedRefresh.kt")
        assertTrue(refresh.hasCode("shouldHoldFullFeedUiReplace()"))
        assertTrue(refresh.hasCode("homeFeedInteractionBusy"))
        assertTrue(refresh.hasCode("publishCompleteHomeFeedUiIfIdle()"))
        assertFalse(
            "禁止在滑动帧 ignoreScroll 强制灌整表",
            refresh.hasCode("flushDeferredFeedUiUpdates(ignoreScroll = true)"),
        )
        val cache = SourceGuard.readExact("ui/screens/HomeFeedCache.kt")
        assertTrue(cache.hasCode("commitCachedFeedToUi"))
        assertFalse(cache.hasCode("skip (feed stable window, already hydrated)"))
        val heaps = SourceGuard.readExact("ui/screens/HomeInboxHeaps.kt")
        assertTrue(heaps.hasCode("completeFeedItems"))
        assertTrue(heaps.hasCode("freezeVisibleHeapsIfNeeded("))
        assertTrue(heaps.hasCode("publishCompleteHomeFeedUiIfIdle"))
        assertTrue(heaps.hasCode("mergeHeapsInPlace"))
        assertTrue(heaps.hasCode("shouldDropSeatedAnomalyHeap"))
        assertTrue(heaps.hasCode("readSignatures = readSignatures"))
        assertTrue(heaps.hasCode("mergeFeedItemsByLink"))
        assertTrue(heaps.hasCode("coldStartHeapMemberItems"))
        assertFalse(heaps.hasCode("mergeHeapsKeepingSeatedOrder"))
        assertFalse(
            "冻结组序时禁止用 preview 合并把组内资讯冻在旧 24 条",
            SourceGuard.readExact("ui/screens/HomeInboxHeaps.kt")
                .let { KotlinAst.functionTail(it, "freezeVisibleHeapsIfNeeded") }
                .hasCode("mergePublishedHeaps"),
        )
        val collectors = SourceGuard.readExact("ui/screens/HomeViewModelInitTriageCollectors.kt")
        assertTrue(collectors.hasCode("items = feedItemsForWork()"))
        assertFalse(
            "AI 组不得用 UI 上仍是 24 条的 feed.items 覆盖完整成员",
            collectors.hasCode("items = feed.items"),
        )
        assertTrue(heaps.hasCode("shouldPreservePersistedHeapRecordOrder"))
        assertFalse(heaps.hasCode("takeNextFeedUiItems"))
        assertFalse(heaps.hasCode("takeNextStagedHeaps"))
        assertFalse(heaps.hasCode("keep partial feed ui"))
        val bootstrap = SourceGuard.readExact("core/startup/ColdStartFeedBootstrap.kt")
        val firstScreen = bootstrap.substringAfter("fun withAiFirstScreen")
        assertTrue(firstScreen.hasCode("seatedOnCompleteFeed"))
        assertTrue(firstScreen.hasCode("shouldKeepDatePeekItemsSeparateFromHeapPayload()"))
        assertTrue(firstScreen.hasCode("inboxLayout = seated"))
        assertFalse(firstScreen.hasCode("copy(items = pin"))
        assertFalse(firstScreen.hasCode("items = pin,"))
        assertFalse(firstScreen.hasCode("shownRecords"))
        assertFalse(firstScreen.hasCode("pin.size >= cap"))
        assertFalse(firstScreen.hasCode("?: item.title"))
        assertTrue(bootstrap.hasCode("withHeapSidecarTitles"))
        assertTrue(bootstrap.hasCode("withRetainedExtraTitles"))
        assertTrue(bootstrap.hasCode("withoutRawExtraTitles"))
        assertTrue(bootstrap.hasCode("itemsOutsideDatePrefix"))
        assertFalse(bootstrap.hasCode("putIfAbsent(item.link, item.title)"))
        val seating = SourceGuard.readExact("core/startup/ColdStartInboxSeating.kt")
        assertTrue(seating.hasCode("shouldPinCompleteInboxHeapMembersOnFirstScreen()"))
        assertTrue(seating.hasCode("preserveRecordOrder = false"))
        assertTrue(seating.hasCode("includeUncategorizedLeftover"))
        val factorySrc = SourceGuard.readExact("ui/screens/HomeViewModelFactoryDependencies.kt")
        assertTrue(factorySrc.hasCode("mergeStoreMembersIntoSeatedOrder"))
        assertTrue(factorySrc.hasCode("shouldReuseSnapshotSeatedHeapRecords"))
        assertTrue(factorySrc.hasCode("ignoreHeapIds"))
        assertTrue(factorySrc.hasCode("fromStore?.anomalyAlerts ?: snapshot.anomalyAlerts"))
        assertTrue(factorySrc.hasCode("val seatedSnapshot = snapshot.seated && snapHeaps.isNotEmpty()"))
        assertTrue(factorySrc.hasCode("if (seatedSnapshot) {"))
        assertFalse(factorySrc.hasCode("anomalyAlerts?.takeIf { it.isNotEmpty() }"))
        assertTrue(factorySrc.hasCode("seatedOnCompleteFeed"))
        assertTrue(factorySrc.hasCode("if (withMembers.seated)"))
        assertTrue(factorySrc.hasCode("coldStartHomeFeedFilter = HomeFeedFilterPeek()"))
        assertFalse(factorySrc.hasCode("peekHomeFeedFilter()"))
        assertFalse(factorySrc.hasCode("forColdStartHome()"))
        assertFalse(factorySrc.hasCode("withAiFirstScreen("))
        assertFalse(factorySrc.hasCode("overlayFactoryHeapSidecarTitles"))
        assertFalse(factorySrc.hasCode("readDisplayMaps("))
        assertTrue(factorySrc.hasCode("withoutRawExtraTitles"))
        val modeSwitch = SourceGuard.readExact("ui/screens/HomeInboxActions.kt")
            .let { KotlinAst.functionTail(it, "setHomeFeedListModeImpl") }
        assertTrue(modeSwitch.hasCode("persistDisplayedHomeSnapshot"))
        assertTrue(modeSwitch.hasCode("allowReorder = false"))
        val triageRun = SourceGuard.readExact("ui/screens/HomeViewModelInitTriageRun.kt")
        assertTrue(triageRun.hasCode("allowReorder = true"))
        assertTrue(triageRun.hasCode("persistDisplayedHomeSnapshot"))
        assertTrue(triageRun.hasCode("markInboxTriageCandidatePersisted(triageKeySnapshot)"))
        val triageGate = SourceGuard.readExact("data/llm/inboxtriage/InboxTriageCoordinator.kt")
        assertTrue(
            KotlinAst.functionTail(triageGate, "markCandidatePersisted").hasCode("setLastTriagedCandidateKey(key)"),
        )
        assertTrue(triageRun.hasCode("persistedInboxHeapsThisRun"))
        val apply = SourceGuard.readExact("ui/screens/HomeFeedRefreshApply.kt")
        assertTrue(apply.hasCode("uiItemsForCompleteArrival"))
        assertTrue(apply.hasCode("rememberCompleteFeedItems(filtered)"))
        val initFeed = SourceGuard.readExact("ui/screens/HomeViewModelInitFeed.kt")
        assertTrue(initFeed.hasCode("uiItemsForCompleteArrival(_state.value.feed.items, cached)"))
        assertTrue(initFeed.hasCode("shouldDeferDiskFeedHydration"))
        assertTrue(initFeed.hasCode("ArticleAutoCacheRuntimeScheduler.triggerNow"))
        assertFalse(
            "feed_cache_flow 不得旁路 RuntimeScheduler 在冷启动 2.5s 直接 schedule",
            initFeed.hasCode("ArticleContentAutoCache.schedule"),
        )
        assertFalse(
            "收藏补齐须走 hold 判断，禁止无条件 items = cached",
            initFeed.hasCode("feed = it.feed.copy(items = cached, isLoading = false, error = null)"),
        )
        val applyDeferred = SourceGuard.readExact("ui/screens/HomeFeedRefreshApply.kt")
        assertTrue(applyDeferred.hasCode("shouldAcceptFeedMutationAutoCache"))
        assertTrue(applyDeferred.hasCode("ArticleAutoCacheRuntimeScheduler.triggerNow"))
        assertFalse(applyDeferred.hasCode("ArticleContentAutoCache.schedule"))
        val autoCache = SourceGuard.readExact(
            "data/article/autocache/ArticleAutoCacheRuntimeScheduler.kt",
        )
        assertTrue(autoCache.hasCode("articleAutoCacheFirstForegroundDelayMs()"))
        assertTrue(autoCache.hasCode("homeFeedInteractionBusy"))
        val refreshLaunch = SourceGuard.readExact("ui/screens/HomeFeedRefresh.kt")
        assertTrue(refreshLaunch.hasCode("autoRefreshOnLaunchDelayMs()"))
        val launchFn = refreshLaunch
            .let { KotlinAst.functionTail(it, "autoRefreshOnLaunch") }
        assertFalse(
            "自动刷新网络不得 while 等 homeFeedInteractionBusy",
            launchFn.hasCode("homeFeedInteractionBusy"),
        )
        val refreshApply = SourceGuard.readExact("ui/screens/HomeFeedRefreshApply.kt")
            .substringAfter("suspend fun HomeViewModel.refreshFeeds(")
            .substringBefore("catch (e: Exception)")
        assertTrue(
            "划动 hold 时也要把网络结果放进 pending，禁止只记 complete 不上屏",
            refreshApply.hasCode("shouldHoldFullFeedUiReplace()"),
        )
        val preload = SourceGuard.readExact("core/lifecycle/ProcessLifecycleCoordinator.kt")
            .let { KotlinAst.functionTail(it, "preloadInboxSnapshot") }
        assertTrue(preload.hasCode("shouldPersistFirstScreenSnapshotDuringInboxPreload()"))
    }

    @Test
    fun brandSplash_takesOverFromInvisibleSystemSplash_untilHomeOrUpgradeFirstFrame() {
        val main = SourceGuard.readFamily("MainActivity.kt")
        val brand = main.substringAfter("if (!brandSplashFinished)")
        assertTrue(brand.hasCode("ColdStartBrandSplash("))
        assertTrue(brand.hasCode("released = brandSplashReleased"))
        assertTrue(
            "系统启动层在品牌页首次组合即释放，不得再挂到首页首帧",
            brand.hasCode("onFirstComposition = { keepSplashScreen.value = false }"),
        )
        assertTrue(brand.hasCode("onFinished = { brandSplashFinished = true }"))
        assertTrue(main.hasCode("onUpgradeChromeFirstFrame = { brandSplashReleased = true }"))
        assertTrue(
            "品牌页蓝底期间状态栏须用浅色图标",
            main.hasCode("updateStatusBarAppearance(darkTheme || !brandSplashFinished)"),
        )

        val splash = SourceGuard.readExact("ui/screens/startup/ColdStartBrandSplash.kt")
        assertTrue(splash.hasCode("DisplayText("))
        assertFalse(splash.hasCode("AppContainer"))
        val fade = splash.let { KotlinAst.functionTail(it, "ColdStartBrandSplash") }
        assertTrue(fade.hasCode("if (!released) return@LaunchedEffect"))
        val release = fade.substringAfter("LaunchedEffect(Unit)").substringBefore("LaunchedEffect(released")
        assertTrue(release.hasCode("onFirstComposition()"))
        assertFalse("系统层释放不再等帧", release.hasCode("withFrameNanos"))
        assertTrue(fade.hasCode("ColdStartBrandSplashPolicy.shouldAnimate(reduceMotion)"))
        assertTrue(ColdStartBrandSplashPolicy.shouldAnimate(reduceMotion = false))
        assertFalse(ColdStartBrandSplashPolicy.shouldAnimate(reduceMotion = true))

        val manifest = SourceGuard.repoFile("app/src/main/AndroidManifest.xml").readCode()
        val mainActivity = manifest.substringAfter("android:name=\".MainActivity\"").substringBefore("</activity>")
        assertTrue(mainActivity.contains("android:theme=\"@style/Theme.LightSpot.Starting\""))
        val themes = SourceGuard.repoFile("app/src/main/res/values/themes.xml").readCode()
        val starting = themes.substringAfter("name=\"Theme.LightSpot.Starting\"").substringBefore("</style>")
        assertTrue(
            "非桌面启动不画系统启动层；桌面启动由透明图标 + 品牌底色兜住",
            starting.contains("<item name=\"android:windowDisablePreview\">true</item>"),
        )
        assertTrue(starting.contains("@drawable/splash_icon_transparent"))
        assertTrue(starting.contains("@color/brand_splash_background"))
        assertTrue(starting.contains("<item name=\"postSplashScreenTheme\">@style/Theme.LightSpot</item>"))
    }

    @Test
    fun showHome_attachesHomeTreeImmediately_withoutEmptyHostSwap() {
        val main = SourceGuard.readFamily("MainActivity.kt")
        assertFalse(main.hasCode("homeHostAttached"))
        assertFalse(main.hasCode("homeShellReady"))
        assertFalse(main.hasCode("homeFirstFramePosted"))
        assertFalse(main.hasCode("coldStartHomeReady"))
        assertTrue(main.hasCode("installKeptColdStartSplash"))
        val install = main.let { KotlinAst.functionTail(it, "installKeptColdStartSplash") }
        assertTrue(install.hasCode("setKeepOnScreenCondition { keepOnScreen() }"))
        assertFalse(
            "退出回调要等主线程，首页构建期间启动层会多盖一两秒；须由系统自行移除",
            main.hasCode("setOnExitAnimationListener"),
        )
        val showHome = main.substringAfter("showHome -> {").substringBefore("else -> {")
        assertTrue(showHome.hasCode("HomeViewModel.Factory(articleSession, homeSearch)"))
        assertTrue(showHome.hasCode("onFirstFrameReady = {"))
        assertTrue(
            "品牌启动页只能在首页首帧撤",
            showHome.hasCode("brandSplashReleased = true"),
        )
        assertFalse(
            "系统启动层由品牌启动页首次组合释放，不再等首页",
            showHome.hasCode("keepSplashScreen.value = false"),
        )
        assertTrue(showHome.hasCode("ColdStartWorkPolicy.shouldAttachHomeTree("))
        assertTrue(showHome.hasCode("inboxLayout"))
        assertTrue(main.hasCode("homePeekReady"))
        assertTrue(main.hasCode("homeDisplayPeekReady"))
        assertTrue(main.hasCode("readSignaturesPeekReady"))
        assertTrue(showHome.hasCode("feedPeekReady"))
        assertTrue(showHome.hasCode("inboxPeekReady"))
        assertTrue(showHome.hasCode("signaturesPeekReady"))
        assertTrue(showHome.hasCode("feedEmpty"))
        assertFalse(
            "筛选不得作为 Splash 挂树闸",
            showHome.hasCode("filterPeekReady"),
        )
        assertFalse(main.hasCode("homeFeedFilterPeekReady"))
        assertFalse(showHome.hasCode("if (!homeHostAttached)"))
        assertFalse(
            "showHome 等待 peek 的空 Box 不得铺 background，且 Splash 只能在 onFirstFrameReady 撤",
            showHome.hasCode("colorScheme.background"),
        )
        val host = SourceGuard.readExact("core/startup/ColdStartFeedHost.kt")
        assertTrue(host.hasCode("ColdStartWorkPolicy.shouldPruneFeedCacheOnHomeReadyPath()"))
        assertTrue(host.hasCode("homePeekReady"))
        assertTrue(host.hasCode("publishFirstScreenPeekIfAvailable"))
        assertTrue(host.hasCode("shouldPublishEmptyFirstScreenWhenCacheMissing()"))
        assertTrue(host.hasCode("publishEmptyFirstScreenPeek"))
        assertTrue(host.hasText("source=empty"))
        val publishPeek = host.let { KotlinAst.functionTail(it, "publishFirstScreenPeekIfAvailable") }
        assertTrue(publishPeek.hasCode("preloadHomeFeedFilter"))
        assertTrue(publishPeek.hasCode("filterJob.await()"))
        assertTrue(publishPeek.hasCode("if (prefix.isEmpty())"))
        assertTrue(publishPeek.hasCode("publishEmptyFirstScreenPeek(started)"))
        assertTrue(publishPeek.hasCode("forFirstPaint()"))
        assertTrue(publishPeek.hasCode("peekCachedItemsPrefix"))
        assertTrue(publishPeek.hasCode("\"prefix\""))
        assertFalse(publishPeek.hasCode("full-after-incomplete-snapshot"))
        assertFalse(publishPeek.hasCode("loadFeedCacheForBootstrap()"))
        assertTrue(host.hasCode("persistFirstScreenSnapshot"))
        assertTrue(host.hasCode("persistFirstScreenSnapshotWithItems"))
        assertTrue(host.hasCode("persistFirstScreenSnapshotNow"))
        assertTrue(host.hasCode("withAiFirstScreen"))
        assertTrue(host.hasCode("withPinnedItems"))
        assertTrue(host.hasCode("forFirstPaint()"))
        assertTrue(host.hasCode("overlayHeapIndexTitles"))
        assertFalse(host.hasCode("overlayHeapSidecarTitles"))
        assertFalse(host.hasCode("readDisplayMapsEnsuringSidecar"))
        val writeSnapshot = host.let { KotlinAst.functionTail(it, "writeFirstScreenSnapshot") }
        assertTrue(writeSnapshot.hasCode("overlayHeapIndexTitles(sliceToWrite)"))
        val publishPeekBody = host.let { KotlinAst.functionTail(it, "publishFirstScreenPeekIfAvailable") }
        assertFalse(publishPeekBody.hasCode("overlayHeapIndexTitles"))
        assertFalse(publishPeekBody.hasCode("readDisplayMaps("))
        val persist = host.let { KotlinAst.functionTail(it, "persistFirstScreenSnapshot") }
        assertTrue(persist.hasCode("requireFullFeed = true"))
        val persistNow = host.let { KotlinAst.functionTail(it, "firstScreenSnapshotSlice") }
        assertTrue(persistNow.hasCode("withAiFirstScreen"))
        assertTrue(persistNow.hasCode("passed.seated"))
        assertTrue(
            "已坐好的分组必须原样落盘，不得再被 DataStore 未合并组盖掉",
            persistNow.indexOf("passed != null && passed.seated") < persistNow.indexOf("inboxLayoutProvider()"),
        )
        assertTrue(persistNow.hasCode("withCompleteDateSections"))
        assertTrue(persistNow.hasCode("firstScreenSlice(limit)"))
        assertTrue(persistNow.hasCode("datePrefixOfComplete = true"))
        assertTrue(host.hasCode("complete.inboxLayout"))
        assertTrue(host.hasCode("inboxLayoutProvider"))
        val deps = SourceGuard.readExact("ui/screens/HomeViewModelDependencies.kt")
        assertTrue(deps.hasCode("persistFirstScreenSnapshotWithItems(items, wait = true)"))
        val scheduler = SourceGuard.readExact("data/llm/prevec/PreVecScheduler.kt")
        val loop = scheduler.let { KotlinAst.functionTail(it, "startMainLoop") }
        assertTrue(loop.hasCode("ColdStartWorkPolicy"))
        assertTrue(loop.hasCode("activityResumed.first"))
        assertTrue(loop.hasCode("awaitPreVecEnsureRunningSlot()"))
        assertTrue(loop.hasCode("ensureRunning(\"app-init\")"))
        val concession = scheduler.let { KotlinAst.functionTail(it, "onEnterConcession") }
        assertTrue(concession.hasCode("awaitPreVecEnsureRunningSlot()"))
        assertFalse(
            "前台 concession 不得在冷启动首滑前同步 ensureRunning",
            concession.contains("ensureRunning(\"enter-concession\")\n    }"),
        )
        val unlocked = scheduler.let { KotlinAst.functionTail(it, "onScreenUnlocked") }
        assertTrue(unlocked.hasCode("activityResumed.value"))
        val coordinator = SourceGuard.readExact("core/lifecycle/ProcessLifecycleCoordinator.kt")
        val afterFrame = coordinator
            .let { KotlinAst.functionTail(it, "loadFullFeedAfterHomeFirstFrame") }
        val pruneAt = afterFrame.indexOf("pruneFeedCacheAfterHomeReady()")
        val persistAt = afterFrame.indexOf("persistFirstScreenSnapshotNow(")
        assertTrue("首帧后须先清过期再同步写快照", pruneAt >= 0 && persistAt > pruneAt)
        assertTrue(afterFrame.hasCode("requireFullFeed = true"))
        assertFalse(
            "首帧后禁止另起异步 persist 与 prune 抢写",
            afterFrame.hasCode("persistFirstScreenSnapshot("),
        )
        assertFalse(coordinator.hasCode("fun pruneFeedCacheAfterStartupReady("))
        val deferred = SourceGuard.readExact("AppContainer.kt")
            .substringAfter("fun startDeferredRuntime")
            .substringBefore("val _appResumedFlow")
        assertTrue(deferred.hasCode("loadFullFeedAfterHomeFirstFrame(coldStartFeed)"))
        assertFalse(deferred.hasCode("pruneFeedCacheAfterStartupReady"))
        assertFalse(deferred.hasCode("startMainLoop()"))
    }
}
