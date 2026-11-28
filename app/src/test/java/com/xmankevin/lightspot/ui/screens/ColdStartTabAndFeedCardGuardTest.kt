package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst

class ColdStartTabAndFeedCardGuardTest {

    @Test
    fun homeTabPager_doesNotComposeUnvisitedTabsOnColdStart() {
        val source = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(source.hasCode("shouldComposeHomeTabLayer("))
        assertTrue(source.hasCode("shouldMarkHomeTabLayerKeepAlive("))
        assertTrue(source.hasCode("podcastTabKeepAlive"))
        assertTrue(source.hasCode("settingsTabKeepAlive"))
        assertTrue(source.hasCode("homeTabKeepAlive"))
        assertTrue(source.hasCode("composeHomeTabLayer"))
        assertTrue(source.hasCode("HomeTabSettingsIdleKeepAlive("))
        assertTrue(source.hasCode("ProvideFirstTabMountSnap(visible = selectedTab == 2)"))
        assertFalse(source.hasCode("settingsIdleRasterize"))
        assertFalse(source.hasCode("settingsWarmLayer"))
        assertFalse(
            "禁止把设置层画进首页（会把 UnifiedCard 高度收成 0）",
            source.hasCode("settingsPrimeDraw"),
        )
        assertFalse(
            "预挂设置不得 skip C",
            source.hasCode("LocalSkipUnifiedCardSolutionCBackdrop"),
        )
        assertTrue(
            readMain("ui/HomeTabSettingsIdleKeepAlive.kt").hasCode("shouldIdleKeepAliveSettingsTabLayer()"),
        )
        assertFalse(source.hasCode("offscreenTabLayersReady"))
        assertFalse(
            "冷启不得在资讯 TAB 同时组播客/设置整树（alpha=0 仍采玻璃）",
            source.hasCode("val composePodcastTabLayer = !portraitArticleOccludingTabs || selectedTab == 1"),
        )
        val app = readMain("AppContainer.kt")
        assertFalse(
            "MediaController 不得在 Application 首帧 Choreographer 里 connect",
            app.hasCode("podcastPlaybackController.connect()"),
        )
        val pager = source.substringAfter("if (composePodcastTabLayer) {")
        assertTrue(
            "播客 TAB 首次进树才 connect，避免冷启第二下掉帧",
            pager.hasCode("playbackController.connect()"),
        )
    }

    @Test
    fun lightSpotApp_splitsFirstCompositionUnderSplash() {
        val source = readMain("MainActivity.kt")
        val region = source.substringAfter("fun LightSpotApp(").substringBefore("HdrImageSurfaceOverlayProvider")
        assertTrue(region.hasCode("var composeAppContent by remember { mutableStateOf(false) }"))
        assertTrue(region.hasCode("composeAppContent = true"))
        assertTrue(
            "首页空壳与资讯整树必须分帧，避免首帧测高卡死",
            region.split("withFrameNanos").size >= 3,
        )
        assertTrue(region.hasCode("if (!composeAppContent)"))
    }

    @Test
    fun mainActivity_defersHdrGlowOverlayUntilAfterFirstFrame() {
        val source = readMain("MainActivity.kt")
        assertTrue(source.hasCode("var hdrGlowOverlayReady by remember { mutableStateOf(false) }"))
        assertTrue(source.hasCode("if (hdrGlowOverlayReady && showHome)"))
        assertFalse(source.hasCode("hdrGlowOverlayReady && !showDatabaseUpgrade"))
        val glow = source.substringAfter("var hdrGlowOverlayReady").substringBefore("LaunchedEffect(retryTick)")
        assertTrue(glow.hasCode("withFrameNanos"))
        assertTrue(glow.hasCode("hdrGlowOverlayReady = true"))
        val firstFrameCall = source.substringAfter("onFirstFrameReady = {").substringBefore("}")
        assertFalse(firstFrameCall.hasCode("hdrGlowOverlayReady = true"))
        assertFalse(source.hasCode("homeAllowed"))
        assertFalse(source.hasCode("coldStartHomeReady"))
        val factory = readMain("ui/screens/HomeViewModelFactoryDependencies.kt")
            .substringAfter("internal fun createHomeViewModel")
            .substringBefore("savedStateHandle = savedStateHandle")
        assertTrue(factory.hasCode("runBlocking"))
        assertTrue(factory.hasCode("awaitColdStartFeedReadyForHome()"))
        assertTrue(factory.hasCode("peekColdStartFeedSectionsForFactory()"))
        assertTrue(factory.hasCode("titlesNeedIo"))
        assertTrue(factory.hasCode("readColdStartFormattedTitles"))
        val app = readMain("AppContainer.kt")
        val init = app.let { KotlinAst.functionTail(it, "init") }
        assertTrue("init 须在 feedCacheStore 构造后立刻触发早期 feed 预热", init.hasCode("warmupEarlyFeed(coldStartFeed)"))
        val filterStoreAt = init.indexOf("selectedSourceFilterDataStore =")
        val warmupAt = init.indexOf("warmupEarlyFeed(coldStartFeed)")
        assertTrue(
            "筛选店须在 early feed 预热前构造，首屏 peek 才能并行等筛选且不挡 Splash",
            filterStoreAt >= 0 && warmupAt > filterStoreAt,
        )
        val coordinator = readMain("core/lifecycle/ProcessLifecycleCoordinator.kt")
            .let { KotlinAst.functionTail(it, "warmupEarlyFeed") }
        assertTrue(coordinator.hasCode("publishFirstScreenPeekIfAvailable()"))
        assertFalse(
            "首帧前禁止在 early warmup 里读整表 JSON",
            coordinator.hasCode("awaitColdStartFeedReadyForHome()"),
        )
        val afterFrame = readMain("core/lifecycle/ProcessLifecycleCoordinator.kt")
            .let { KotlinAst.functionTail(it, "loadFullFeedAfterHomeFirstFrame") }
        assertTrue(afterFrame.hasCode("awaitColdStartFeedReadyForHome()"))
        val pruneAt = afterFrame.indexOf("pruneFeedCacheAfterHomeReady()")
        val persistAt = afterFrame.indexOf("persistFirstScreenSnapshotNow(")
        assertTrue(pruneAt >= 0 && persistAt > pruneAt)
        assertTrue(afterFrame.hasCode("requireFullFeed = true"))
        assertFalse(afterFrame.hasCode("persistFirstScreenSnapshot("))
        assertTrue(init.hasCode("preVecScheduler.startMainLoop()"))
        assertTrue("MNN 运行时初始化须在 init 期经协调器异步触发", init.hasCode("bootstrapNativeRuntime(ctx)"))
        assertTrue(
            readMain("core/lifecycle/ProcessLifecycleCoordinator.kt")
                .let { KotlinAst.functionTail(it, "bootstrapNativeRuntime") }
                .hasCode("MnnRuntimeBootstrap.initIfNeeded"),
        )
        assertTrue(init.hasCode("primeColdStartIfAlreadyTerminal()"))
        assertFalse(init.hasCode("SocNpuLabel"))
        val deferred = app.substringAfter("fun startDeferredRuntime").substringBefore("val _appResumedFlow")
        assertTrue(deferred.hasCode("loadFullFeedAfterHomeFirstFrame(coldStartFeed)"))
        assertFalse(deferred.hasCode("pruneFeedCacheAfterStartupReady"))
        assertFalse(deferred.hasCode("preVecScheduler.startMainLoop()"))
        assertFalse(deferred.hasCode("bootstrapNativeRuntime"))
        assertFalse(app.hasCode("scheduleColdStartFeedCoverWarmup"))
        assertFalse(app.hasCode("decodeFeedCoverIntoMemoryCache"))
    }

    @Test
    fun unifiedCard_snapsNonVisualListMotionDuringScrollWithoutStrippingPress() {
        val source = readMain("ui/unified/UnifiedCard.kt")
        assertTrue(source.hasCode("rememberSkipUnifiedCardListMotion"))
        assertTrue(source.hasCode("skippableMotionSpec<androidx.compose.ui.unit.Dp>("))
        assertTrue(source.hasCode("unifiedSkippableContentSize(UnifiedContentSizeAnimationSpec, skipListMotion)"))
        assertFalse("滑动状态不得在组合阶段读，否则滑动起停整批卡片重组", source.hasCode("LocalFastScrolling.current"))
        assertTrue(source.hasCode("pressing -> tween<Float>(CardScaleDurationMs"))
        assertTrue(source.hasCode("pressing -> tween<androidx.compose.ui.unit.Dp>(CardScaleDurationMs"))
        assertFalse(
            "按压期不得 tween(0) 形变",
            source.hasCode("if (pressing) tween(0)"),
        )
    }

    @Test
    fun unifiedCard_doesNotAttachPerCardLayerBackdrop() {
        val source = readMain("ui/unified/UnifiedCard.kt")
        assertFalse(
            "普通卡不得再挂独立 LayerBackdrop 采样源",
            source.hasCode("rememberUnifiedCardLayerBackdrop(") ||
                source.hasCode("layerBackdrop(cardBackdrop)"),
        )
        assertTrue(source.hasCode("LocalSkipNestedGlassSampling provides true"))
    }

    @Test
    fun newsFeedList_doesNotProvideCardLayerBackdropPool() {
        val feed = readMain("ui/screens/home/NewsFeedListScroll.kt")
        assertTrue(
            "资讯 Feed 须经 ProvideUnifiedListScroll",
            feed.hasCode("ProvideUnifiedListScroll("),
        )
        val scroll = readMain("ui/unified/UnifiedListScroll.kt")
        assertFalse(
            "卡片独立采样源已拆除，不得再挂 ProvideUnifiedCardLayerBackdropPool",
            scroll.hasCode("ProvideUnifiedCardLayerBackdropPool("),
        )
        val poolFile = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedCardLayerBackdropPool.kt")
            .let { if (it.isFile) it else SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedCardLayerBackdropPool.kt") }
        assertFalse("UnifiedCardLayerBackdropPool.kt 须已删除", poolFile.isFile)
    }

    @Test
    fun homeScreen_snapsFeedToTopOnceWhenEnteringSearchIfScrolled() {
        val home = readMain("ui/screens/HomeScreen.kt")
        val lazy = readMain("ui/screens/home/HomeFeedLazySection.kt")
        assertTrue(home.hasCode("HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter("))
        assertTrue(home.hasCode("enteringSearch"))
        assertFalse(home.hasCode("val searchScrollKey"))
        assertFalse(
            "禁止抢占 380ms 统一回顶",
            home.hasCode("listState.scrollToItem(0)"),
        )
        assertFalse(
            "资讯↔搜索须同一 LazyColumn，禁止跟 isSearchMode 重建",
            home.hasCode("listIdentity = searchState.isSearchMode"),
        )
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode to aiListActive"))
        assertTrue(lazy.hasCode("listIdentity: Any = Unit"))
        assertTrue(
            "冷启动仍可把资讯列表钉在摘要",
            home.hasCode("pinHomeListToSummary") && home.hasCode("requestScrollToItem(0)"),
        )
    }

    @Test
    fun homeScreen_warmsNearTopLiteWhenBackToTopIdle() {
        val extras = readMain("ui/screens/HomeScreenTopBarExtras.kt")
        val home = readMain("ui/screens/HomeScreen.kt")
        assertTrue(extras.hasCode("BackToTopNearTopLiteWarmup("))
        assertTrue(extras.hasCode("!listState.isScrollInProgress"))
        assertTrue(
            "AI 分流回顶须按堆预组近顶 Lite，禁止仍用普通资讯卡",
            extras.hasCode("topHeapLiteWarmupItems(") && extras.hasCode("itemSizeLedgerKey"),
        )
        val inference = readMain("ui/screens/InferenceTaskListScreen.kt")
        assertTrue(
            "推理任务列表回顶须按筛选身份换高度账本",
            inference.hasCode("itemSizeLedgerKey = filterPrefs to isEditMode"),
        )
        val topic = readMain("ui/screens/TopicClassificationScreen.kt")
        assertTrue(
            "主题分类回顶须按选题/标签换高度账本",
            topic.hasCode("itemSizeLedgerKey = Triple(selectedTopicKey, selectedTags, showFullListContent)"),
        )
        val readLater = readMain("ui/screens/ReadLaterScreen.kt")
        assertTrue(
            "稍后读回顶须按分类换高度账本",
            readLater.hasCode("itemSizeLedgerKey = selectedReadLaterCategory"),
        )
        val topicHeap = readMain("ui/screens/TopicHeapArticlesScreen.kt")
        assertTrue(
            "专题查看更多须记 item 高度",
            topicHeap.hasCode("itemSizeLedgerKey = heapId"),
        )
        assertFalse(topicHeap.hasCode("enableFarPreJump"))
        assertFalse(topicHeap.hasCode("BackToTopNearTopLiteWarmup("))
        val estimate = readMain("ui/unified/UnifiedBackToTopScroll.kt")
            .substringAfter("fun estimateLazyListScrollDistanceToTopPx(")
            .substringBefore("internal class LazyListBackToTopSizeLedger")
        assertTrue(
            "已滚过第 0 项时估算必须加回顶栏 contentPadding，禁止 offset-padding 把这一截减没",
            estimate.hasCode("layoutInfo.beforeContentPadding") &&
                estimate.hasCode("firstVisibleItemIndex == 0"),
        )
        assertFalse(
            "估算全距禁止再叠加 computeLazyListScrollDistanceToTopPx（会把 padding 减成 0）",
            estimate.hasCode("computeLazyListScrollDistanceToTopPx"),
        )
        assertFalse(
            "顶栏量高不得 animate contentPadding",
            home.hasCode("topBarPaddingDpEffective by animateDpAsState"),
        )
        val heightAnim = readMain("ui/unified/UnifiedListAnimations.kt")
        assertTrue(
            "摘要首帧不得用 animateIntAsState 初值 0 当高度",
            heightAnim.hasCode("fun unclippedContentHeightUseMeasuredHeight") &&
                heightAnim.hasCode(
                    "skipHomeInitialMotion || !heightSettled || releaseSkipSnap || followImmediately",
                ) &&
                heightAnim.hasCode("if (useMeasuredHeight)") &&
                heightAnim.hasCode("placeable.height"),
        )
        val backToTop = readMain("ui/unified/UnifiedBackToTop.kt")
        assertTrue(
            "回顶须在本列表记住摘要卡高度，禁止进程级全局 object",
            backToTop.hasCode("firstItemSizePx[0] = it") &&
                backToTop.hasCode("firstItemSizePx = firstItemSizePx[0]"),
        )
        val backToTopScroll = readMain("ui/unified/UnifiedBackToTopScroll.kt")
        assertFalse(
            "禁止进程级 BackToTopAnchorItemSize",
            backToTopScroll.hasCode("object BackToTopAnchorItemSize"),
        )
        assertFalse(
            "首页首帧不得在主线程 computeSections",
            home.hasCode("coldStartSectionsSeed ?: computeSections"),
        )
        assertTrue(
            "摘要与下方列表须同一帧进树",
            home.hasCode("homeFeedFirstPaintReady"),
        )
        val factory = readMain("ui/screens/HomeViewModelFactoryDependencies.kt")
        assertTrue(
            "工厂首页快照完成后 restore 即完成，不得绑 heapRecords.isNotEmpty",
            factory.hasCode("coldStartInboxRestoreReady = true"),
        )
        assertFalse(
            factory.hasCode("coldStartInboxRestoreReady = heapRecords.isNotEmpty()"),
        )
        assertTrue(
            "AI 分流异常组必须进工厂首帧，禁止堆先上屏再闪入异常组",
            factory.hasCode("peekHomeAnomalyAlerts()"),
        )
        assertFalse(
            "未热的 inbox peek 不得当成空异常组",
            factory.hasCode("peekedInbox ?: Triple"),
        )
        assertTrue(factory.hasCode("peekedInbox != null && signaturesReady != null"))
        assertTrue(factory.hasCode("inboxLayout"))
        assertTrue(factory.hasCode("withPinnedItems"))
        assertTrue(factory.hasCode("seatedOnCompleteFeed"))
        assertFalse(factory.hasCode("withAiFirstScreen"))
        assertTrue(factory.hasCode("coldStartHeapMemberItems"))
        assertTrue(factory.hasCode("coldStartHomeFeedFilter = HomeFeedFilterPeek()"))
        assertFalse(factory.hasCode("peekHomeFeedFilter()"))
        assertFalse(factory.hasCode("forColdStartHome()"))
        assertTrue(factory.hasCode("heapMemberItems"))
        assertTrue(factory.hasCode("mergeStoreMembersIntoSeatedOrder"))
        assertTrue(factory.hasCode("seatedOnCompleteFeed"))
        assertTrue(
            "异常已读签名未热不得当空集合，否则已读组会先闪出来",
            factory.hasCode("peekReadSignatures()"),
        )
        assertTrue(factory.hasCode("readSignatures()"))
        val initFeed = readMain("ui/screens/HomeViewModelInitFeed.kt")
            .substringAfter("internal fun HomeViewModel.installHomeInitFeed()")
            .substringBefore("viewModelScope.launch(Dispatchers.IO + exceptionHandler)")
        assertTrue(
            "工厂已注入的异常组必须在 init 同步算进 visibleHeaps，禁止等 collector 再闪入",
            initFeed.hasCode("coldStartAnomalyAlerts.isNotEmpty()"),
        )
        assertTrue(initFeed.hasCode("alerts = deps.coldStart.coldStartAnomalyAlerts"))
        val summary = readMain("data/llm/summary/SummaryCoordinator.kt")
        assertTrue("相等摘要不得再 copy 一帧", summary.hasCode("private fun emitSummary"))
        assertTrue(summary.hasCode("if (next == cur) cur else next"))
        val settingsWarmup = readMain("MainActivityShellViewModelWarmup.kt")
        assertTrue(
            "设置 VM 不得在首页首帧同步创建",
            settingsWarmup.hasCode("if (!needed) return"),
        )
        assertTrue(settingsWarmup.hasCode("withFrameNanos"))
        assertTrue(
            "设置 VM 预热须晚于 Displayed，不得首帧下一拍就装 13 个",
            settingsWarmup.hasCode("autoRefreshOnLaunchDelayMs()"),
        )
        val warmup = readMain("ui/screens/home/BackToTopNearTopLiteWarmup.kt")
        assertTrue(warmup.hasCode("BackToTopNearTopLiteWarmupCount = 9"))
        assertTrue(warmup.hasCode("LocalSkipUnifiedCardSolutionCBackdrop provides true"))
    }

    @Test
    fun appContainer_releasesInferenceServiceWhenAllOnDeviceWorkIdle() {
        val keep = readMain("data/llm/prevec/PreVecKeepAliveCoordinator.kt")
        val retain = keep.let { KotlinAst.functionTail(it, "shouldRetainInferenceServiceForPreVectorization") }
        assertTrue(retain.hasCode("hasActiveBackgroundPreVectorizationWork()"))
        assertFalse(
            "武装窗口不得单独挂住推理通知",
            retain.hasCode("preVectorizationBackgroundArmed"),
        )
        assertTrue(keep.hasCode("fun releaseInferenceServiceIfIdle()"))
        assertTrue(keep.hasCode("fun dismissSharedInferenceNotificationWhenInteractive()"))
        assertTrue(keep.hasCode("InferenceService.stopWhenIdle("))
        val sync = keep.let { KotlinAst.functionTail(it, "syncPreVectorizationBackgroundKeepAlive") }
        assertTrue(sync.hasCode("shouldHoldSharedInferenceForegroundService("))
        assertTrue(sync.hasCode("hasAnyTask"))
        assertTrue(sync.hasCode("startupReady()"))
        assertFalse(
            "武装窗口不得单独 startForeground",
            sync.hasCode("preVectorizationBackgroundArmed"),
        )
        val queue = readMain("data/llm/OnDeviceTaskQueue.kt")
        val startFn = queue.substringAfter("private fun startSharedInferenceService")
            .substringBefore("\n    }")
        assertTrue(startFn.hasCode("PreVecRunMode.RUNNING_FULL"))
    }

    @Test
    fun inferenceDiskLog_initMustNotBlockMain() {
        val source = readMain("data/llm/inference/InferenceDiskLog.kt")
        val init = source.let { KotlinAst.functionTail(it, "init") }
        assertTrue(init.hasCode("executor.execute"))
        assertFalse(
            "init 不得在调用线程同步 trim/append",
            init.substringBefore("executor.execute").hasCode("trimIfOversized"),
        )
    }

    @Test
    fun feedCard_readsFailedLinksFromCompositionLocalNotPerCardCollect() {
        val source = readMain("ui/business/feed/FeedCard.kt")
        val feedCard = source.substringAfter("internal fun FeedCard(")
        assertTrue(feedCard.hasCode("LocalSummaryOnlyFailedLinks.current"))
        assertFalse(
            "每张 FeedCard collectAsState(failedLinks) 会在滑动期放大 Snapshot 订阅",
            feedCard.hasCode("SummaryOnlyArticlePolicy.failedLinks.collectAsState()"),
        )
        val app = readMain("MainActivity.kt")
        assertTrue(app.hasCode("LocalSummaryOnlyFailedLinks provides summaryOnlyFailedLinks"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
