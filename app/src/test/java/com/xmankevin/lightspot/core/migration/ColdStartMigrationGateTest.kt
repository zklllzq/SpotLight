package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.xmankevin.lightspot.test.guard.KotlinAst

class ColdStartMigrationFailurePolicyTest {

    @Test
    fun recoverable_autoRetriesOnce() {
        assertTrue(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.RECOVERABLE,
                attempt = 0,
                stallWriterReleased = null,
            ),
        )
        assertFalse(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.RECOVERABLE,
                attempt = 1,
                stallWriterReleased = null,
            ),
        )
    }

    @Test
    fun stall_retriesOnlyWhenWriterReleased() {
        assertTrue(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.STALL,
                attempt = 0,
                stallWriterReleased = true,
            ),
        )
        assertFalse(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.STALL,
                attempt = 0,
                stallWriterReleased = false,
            ),
        )
        assertFalse(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.STALL,
                attempt = 0,
                stallWriterReleased = null,
            ),
        )
    }

    @Test
    fun spaceAndPermanent_neverRetry() {
        assertFalse(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.INSUFFICIENT_SPACE,
                0,
                true,
            ),
        )
        assertFalse(
            ColdStartMigrationFailurePolicy.shouldAutoRetry(
                MigrationFailureKind.PERMANENT,
                0,
                true,
            ),
        )
        assertEquals(
            "存储空间不足，请清理后再试。数据尚未改动。",
            ColdStartMigrationFailurePolicy.userMessage(MigrationFailureKind.INSUFFICIENT_SPACE),
        )
        assertEquals(
            "升级被打断，可以再试一次。",
            ColdStartMigrationFailurePolicy.headline(null),
        )
        assertEquals("状态写入失败", ColdStartMigrationFailurePolicy.detail("状态写入失败", MigrationFailureKind.RECOVERABLE))
        assertEquals(
            null,
            ColdStartMigrationFailurePolicy.detail(
                "升级被打断，可以再试一次。",
                MigrationFailureKind.RECOVERABLE,
            ),
        )
    }
}

class ColdStartHomeGateTest {

    @Test
    fun idleUnknown_holdsSplash() {
        assertEquals(
            ColdStartSurface.HOLD_SPLASH,
            ColdStartHomeGate.surface(
                showProgressChrome = false,
                failed = false,
                blockingHome = false,
                phase = "Idle",
                terminalSuccess = false,
            ),
        )
    }

    @Test
    fun planning_holdsSplashWithoutUpgradeChrome() {
        assertEquals(
            ColdStartSurface.HOLD_SPLASH,
            ColdStartHomeGate.surface(
                showProgressChrome = false,
                failed = false,
                blockingHome = true,
                phase = "Planning",
                terminalSuccess = false,
            ),
        )
    }

    @Test
    fun runningOrFailed_showsUpgrade() {
        assertEquals(
            ColdStartSurface.UPGRADE,
            ColdStartHomeGate.surface(
                showProgressChrome = true,
                failed = false,
                blockingHome = true,
                phase = "Running",
                terminalSuccess = false,
            ),
        )
        assertEquals(
            ColdStartSurface.UPGRADE,
            ColdStartHomeGate.surface(
                showProgressChrome = true,
                failed = true,
                blockingHome = true,
                phase = "Failed",
                terminalSuccess = false,
            ),
        )
    }

    @Test
    fun succeededOrPeekDone_showsHome() {
        assertEquals(
            ColdStartSurface.HOME,
            ColdStartHomeGate.surface(
                showProgressChrome = false,
                failed = false,
                blockingHome = false,
                phase = "Succeeded",
                terminalSuccess = false,
            ),
        )
        assertEquals(
            ColdStartSurface.HOME,
            ColdStartHomeGate.surface(
                showProgressChrome = false,
                failed = false,
                blockingHome = true,
                phase = "Idle",
                terminalSuccess = true,
            ),
        )
    }

    @Test
    fun planning_withoutLatch_doesNotShowChrome() {
        assertFalse(
            ColdStartHomeGate.shouldShowUpgradeChrome(
                MigrationUiState.Planning(1, 3, "正在检查 1/3"),
                latched = false,
            ),
        )
    }

    @Test
    fun planning_afterUpgradeLatch_keepsChrome() {
        assertTrue(
            ColdStartHomeGate.shouldShowUpgradeChrome(
                MigrationUiState.Planning(1, 3, "正在检查 1/3"),
                latched = true,
            ),
        )
        assertTrue(
            ColdStartHomeGate.shouldShowUpgradeChrome(
                MigrationUiState.Running("s", MigrationRunningUserMessage, 0, 8, 0),
                latched = false,
            ),
        )
    }

    @Test
    fun upgradeToHome_overlayUntilFinished() {
        assertTrue(
            UpgradeHomeHandoffPolicy.shouldShowOverlay(
                seenUpgrade = true,
                showHome = true,
                finished = false,
            ),
        )
        assertFalse(
            UpgradeHomeHandoffPolicy.shouldShowOverlay(
                seenUpgrade = true,
                showHome = true,
                finished = true,
            ),
        )
        assertFalse(
            UpgradeHomeHandoffPolicy.shouldShowOverlay(
                seenUpgrade = false,
                showHome = true,
                finished = false,
            ),
        )
        assertFalse(
            UpgradeHomeHandoffPolicy.shouldShowOverlay(
                seenUpgrade = true,
                showHome = false,
                finished = false,
            ),
        )
        assertTrue(UpgradeHomeHandoffPolicy.shouldAnimate(reduceMotion = false))
        assertFalse(UpgradeHomeHandoffPolicy.shouldAnimate(reduceMotion = true))
    }
}

class ColdStartMigrationGateTest {

    @Test
    fun homeViewModel_isNotCreatedAtActivityField() {
        val main = locate("MainActivity.kt")
        assertFalse(main.hasCode("private val viewModel: HomeViewModel by viewModels"))
        assertFalse(main.hasCode("ColdStartBrandShell"))
        assertTrue(main.hasCode("DatabaseUpgradeScreen"))
        assertTrue(main.hasCode("showDatabaseUpgrade"))
        assertTrue(main.hasCode("ColdStartHomeGate.surface"))
        assertTrue(main.hasCode("ColdStartSurface.HOLD_SPLASH"))
        assertTrue(main.hasCode("showHome"))
        assertFalse(main.hasCode("showProgressChrome || migrationUi.failed"))
        assertFalse(main.hasCode("homeAllowed"))
        assertFalse(main.hasCode("homeShellReady"))
        assertTrue(main.hasCode("HomeSearchViewModel.Factory(articleSession.sessionWriter)"))
        assertTrue(main.hasCode("HomeViewModel.Factory(articleSession, homeSearch)"))
        val lightSpotApp = main.let { KotlinAst.functionTail(it, "LightSpotApp") }
        assertFalse(lightSpotApp.hasCode("UnifiedProgressDialog"))
        assertFalse(main.hasText("数据升级中") && main.hasCode("UnifiedProgressDialog"))
    }

    @Test
    fun brandShell_hasNoDialogPanelOrBackdrop() {
        val src = locate("ui/screens/startup/DatabaseUpgradeScreen.kt")
        assertTrue(src.hasCode("DisplayText"))
        assertTrue(src.hasCode("UnifiedCapsuleButton"))
        assertTrue(src.hasCode("quantityLabel"))
        assertTrue(src.hasCode("ColdStartMigrationFailurePolicy"))
        assertTrue(src.hasCode("ui.detail"))
        assertTrue(src.hasCode("LocalContentColor"))
        assertTrue(src.hasCode("onBackground"))
        assertTrue(src.hasCode("clearAndSetSemantics"))
        assertTrue(src.hasCode("focusRequester"))
        assertTrue(src.hasCode("isReduceMotion"))
        assertFalse(src.hasCode("UnifiedDialog"))
        assertFalse(src.hasCode("UnifiedPanel"))
        assertFalse(src.hasCode("layerBackdrop"))
        assertFalse(src.hasCode("Haze"))
        assertFalse(src.hasCode("painterResource"))
        assertTrue(src.hasCode("UnifiedResourceImage"))
        assertTrue(src.hasCode("ic_launcher_round"))
        assertTrue(SourceGuard.readRaw("ui/screens/startup/DatabaseUpgradeScreen.kt").contains("仅在确有数据库升级任务或升级失败时展示"))
        assertFalse(src.hasText("正在准备光点"))
        assertFalse(
            "logo 与进度之间禁止 weight 撑开到屏幕两端",
            src.hasCode("Spacer(Modifier.weight(1f))"),
        )
        assertFalse(src.hasCode("weight(1.4f"))
        assertTrue(src.hasCode("heightIn(min = maxHeight)"))
        assertTrue(src.hasCode("verticalArrangement = Arrangement.Center"))
    }

    @Test
    fun splashIsNotDismissedBeforeUpgradeChromeOrHomeFirstFrame() {
        val main = locate("MainActivity.kt")
        val retryBlock = main.substringAfter("LaunchedEffect(retryTick)").substringBefore("val hdrSurfaceOverscrollFactory")
        assertFalse(retryBlock.hasCode("keepSplashScreen.value = false"))
        assertFalse(retryBlock.hasCode("startDeferredRuntime"))
        assertFalse(retryBlock.hasCode("markReady()"))
        assertTrue(retryBlock.hasCode("ensureColdStartFeedBootstrapStarted"))
        assertTrue(retryBlock.hasCode("peekSucceededOrNothingToDo()"))
        assertTrue(retryBlock.hasCode("withContext(Dispatchers.IO)"))
        assertFalse(retryBlock.hasCode("awaitColdStartFeedReadyForHome"))
        assertFalse(retryBlock.hasCode("homeAllowed = true"))
        assertFalse(main.hasCode("coldStartHomeReady"))
        assertFalse(main.hasCode("homeFirstFramePosted"))
        assertTrue(main.hasCode("onUpgradeChromeFirstFrame = { brandSplashReleased = true }"))
        assertTrue(main.hasCode("onFirstFrameReady = {"))
        assertTrue(main.hasCode("onFirstComposition = { keepSplashScreen.value = false }"))
        assertTrue(main.hasCode("startDeferredRuntime(token)"))
        val firstFrameLambda = main.substringAfter("onFirstFrameReady = {").substringBefore("LightSpotApp(")
        assertTrue(firstFrameLambda.hasCode("brandSplashReleased = true"))
        assertTrue(
            "冷启动耗时按首页就绪计：首页首帧须 reportFullyDrawn，coldstart-release.sh 读系统日志 Fully drawn",
            firstFrameLambda.hasCode("reportFullyDrawn()"),
        )
        assertFalse(main.hasCode("homeShellReady"))
        val shell = locate("ui/screens/startup/DatabaseUpgradeScreen.kt")
        val firstFrame = shell.substringAfter("LaunchedEffect(Unit)").substringBefore("Box(")
        assertTrue(firstFrame.hasCode("onUpgradeChromeFirstFrame"))
        assertFalse(firstFrame.hasCode("if (showChrome)"))
        val mainGate = main.substringAfter("showDatabaseUpgrade ->").substringBefore("showHome ->")
        assertTrue(mainGate.hasCode("DatabaseUpgradeScreen("))
        assertFalse(mainGate.hasCode("HomeViewModel.Factory"))
        assertFalse(mainGate.hasCode("colorScheme.background"))
        val holdBlock = main.substringAfter("ColdStartSurface.HOLD_SPLASH")
        assertTrue(holdBlock.hasCode("Box(Modifier.fillMaxSize())"))
        assertFalse(holdBlock.hasCode("HomeViewModel.Factory"))
        val app = locate("AppContainer.kt")
        val request = app.let { KotlinAst.functionTail(it, "requestMigrationThenDeferredRuntime") }
        assertFalse(request.hasCode("startDeferredRuntime"))
        assertFalse(request.hasCode("markReady"))
        assertTrue(request.hasCode("runMigrationThenBootstrapFeed(migrationEngine, coldStartFeed)"))
        // 迁移后续逻辑归 ProcessLifecycleCoordinator：跑完（成功 / 无事可做）才 ensureColdStartFeedBootstrapStarted
        val coordinator = locate("core/lifecycle/ProcessLifecycleCoordinator.kt")
            .let { KotlinAst.functionTail(it, "runMigrationThenBootstrapFeed") }
        assertTrue(coordinator.hasCode("ensureColdStartFeedBootstrapStarted"))
        assertTrue(coordinator.hasCode("MigrationRunResult.Succeeded || result is MigrationRunResult.NothingToDo"))
        assertFalse(coordinator.hasCode("startDeferredRuntime"))
        assertFalse(coordinator.hasCode("markReady"))
        val ensure = locate("core/startup/ColdStartFeedHost.kt")
            .let { KotlinAst.functionTail(it, "ensureColdStartFeedBootstrapStarted") }
        assertTrue(ensure.hasCode("publishFirstScreenPeekIfAvailable"))
        assertFalse(
            "ensure 只发首屏 peek，整表须等首帧后 loadFullFeedAfterHomeFirstFrame",
            ensure.hasCode("awaitColdStartFeedReadyForHome"),
        )
        assertFalse(ensure.hasCode("startDeferredRuntime"))
        val init = app.let { KotlinAst.functionTail(it, "init") }
        // 块体归 ProcessLifecycleCoordinator，AppContainer.init 只剩按名调用
        assertTrue(init.hasCode("warmupEarlyFeed(coldStartFeed)"))
        assertTrue(init.hasCode("ensureColdStartFeedBootstrapStarted()"))
        assertTrue(
            "MNN 须在 Application init 异步加载，不得等首页首帧（对齐 HEAD 滑动/切 Tab）",
            init.hasCode("bootstrapNativeRuntime(ctx)"),
        )
        assertTrue(init.hasCode("refreshOpenClSupport(openClDeviceSupportCoordinator)"))
        val lifecycle = locate("core/lifecycle/ProcessLifecycleCoordinator.kt")
        assertTrue(lifecycle.hasText("early feed cache warmup"))
        assertTrue(lifecycle.hasCode("loadFullFeedAfterHomeFirstFrame"))
        assertTrue(lifecycle.hasCode("awaitColdStartFeedReadyForHome()"))
        assertTrue(lifecycle.hasCode("MnnRuntimeBootstrap.initIfNeeded"))
        assertTrue(lifecycle.hasCode("openCl.refresh()"))
        assertTrue(init.hasCode("preVecScheduler.startMainLoop()"))
        assertFalse(init.hasCode("modelNpuSupportCoordinator.refreshAll()"))
        assertFalse(init.hasCode("getNpuDisplayName()"))
        assertFalse(init.hasCode("SocNpuLabel"))
        assertFalse(init.hasCode("runBlocking"))
        assertTrue(init.hasCode("primeColdStartIfAlreadyTerminal()"))
        assertFalse(
            "Application init 只许轻量探账本，禁止同步跑完整 migrate",
            init.hasCode("migrationEngine.run()"),
        )
        val factory = locate("ui/screens/HomeViewModelFactoryDependencies.kt")
            .substringAfter("internal fun createHomeViewModel")
            .substringBefore("savedStateHandle = savedStateHandle")
        assertTrue(factory.hasCode("peekColdStartFeedBootstrap()"))
        assertTrue(factory.hasCode("peekColdStartFeedSectionsForFactory()"))
        assertTrue(factory.hasCode("awaitColdStartFeedReadyForHome()"))
        assertTrue(factory.hasCode("cached.sections != null"))
        assertTrue(factory.hasCode("readColdStartFormattedTitles"))
        assertTrue(factory.hasCode("runBlocking"))
        val llmRouterInit = init.substringAfter("llmTaskRouter = LlmTaskRouter")
        assertTrue(llmRouterInit.hasCode("refreshModelChoiceSnapshot(llmTaskRouter)"))
        assertFalse(llmRouterInit.hasCode("runBlocking"))
        val deferred = app.substringAfter("fun startDeferredRuntime").substringBefore("val _appResumedFlow")
        assertTrue(deferred.hasCode("loadFullFeedAfterHomeFirstFrame(coldStartFeed)"))
        assertFalse(deferred.hasCode("pruneFeedCacheAfterStartupReady"))
        assertFalse(deferred.hasCode("bootstrapNativeRuntime"))
        assertFalse(deferred.hasCode("startMainLoop()"))
        assertFalse(deferred.hasCode("modelNpuSupportCoordinator.refreshAll()"))
        val glow = main.substringAfter("var hdrGlowOverlayReady").substringBefore("LaunchedEffect(retryTick)")
        assertTrue(glow.hasCode("withFrameNanos"))
        assertTrue(glow.hasCode("hdrGlowOverlayReady = true"))
        val firstFrameCall = main.substringAfter("onFirstFrameReady = {").substringBefore("}")
        assertTrue(firstFrameCall.hasCode("brandSplashReleased = true"))
        assertFalse(firstFrameCall.hasCode("hdrGlowOverlayReady = true"))
        assertFalse(app.hasCode("scheduleColdStartFeedCoverWarmup"))
        assertFalse(app.hasCode("decodeFeedCoverIntoMemoryCache"))
        assertFalse(app.hasCode("scheduleColdStartSectionsComputeIfNeeded"))
        assertTrue(locate("core/startup/ColdStartFeedBootstrap.kt").hasCode("fun coverUrlsForPrefetch"))
        assertTrue(main.hasCode("hdrGlowOverlayReady && showHome"))
        assertFalse(main.hasCode("hdrGlowOverlayReady && !showDatabaseUpgrade"))
        assertFalse(main.hasCode("coldStartHomeReady"))
        assertTrue(main.hasCode("UpgradeHomeHandoffPolicy"))
        assertTrue(main.hasCode("DatabaseUpgradeHandoffOverlay("))
        assertFalse(main.hasCode("shouldFadeUpgradeToHome"))
        assertFalse(main.hasCode("UnifiedFadeExitTransition"))
        assertFalse(main.hasCode("label = \"coldStartSurface\""))
        assertTrue(shell.hasCode("contentAlpha"))
        assertTrue(shell.hasCode("scrimAlpha"))
        assertTrue(shell.hasCode("graphicsLayer { alpha = scrimAlpha }"))
        assertTrue(shell.hasCode("graphicsLayer { alpha = contentAlpha }"))
    }

    @Test
    fun coverUrlsForPrefetch_keepsFirstScreenHttpCovers() {
        val item = com.xmankevin.lightspot.data.model.FeedItem(
            title = "t",
            link = "https://example.com/a",
            description = "",
            pubDate = "",
            source = "s",
            imageUrl = "https://cdn.example.com/a.jpg",
        )
        val boot = com.xmankevin.lightspot.core.startup.ColdStartFeedBootstrap(
            items = listOf(item),
            sections = listOf("今日" to listOf(item)) to emptyList(),
        )
        assertEquals(listOf("https://cdn.example.com/a.jpg"), boot.coverUrlsForPrefetch(limit = 8))
    }

    @Test
    fun workerSchedule_removedAndSingleEngineEntry() {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            File("../app/src/main/java/com/xmankevin/lightspot"),
        )
        val root = roots.first { it.isDirectory }
        val scheduleHits = root.walkTopDown()
            .filter { it.isFile && it.name.endsWith("MigrationWorker.kt") }
            .filter { it.readCode().hasCode("fun schedule(") }
            .map { it.name }
            .toList()
        assertTrue("仍有 Worker.schedule: $scheduleHits", scheduleHits.isEmpty())
        val app = File(root, "AppContainer.kt").readCode()
        assertFalse(app.hasCode("normalizePodcastTtsToSystemOnly()"))
        assertFalse(app.hasCode("migrateAndPruneExecutionDetailCache()"))
        assertFalse(app.hasCode("migrateFromRoomDatabaseIfPresent()"))
        assertTrue(app.hasCode("migrationEngine"))
        val factory = File(root, "core/migration/LightSpotMigrationFactory.kt").readCode()
        assertTrue(factory.hasCode("FileMigrationSlotBackend.from"))
        assertTrue(factory.hasCode("PrefsLedgerWatermarkBackend.from"))
        assertFalse(factory.hasCode("SharedPreferencesMigrationSlotBackend.from"))
    }

    private fun locate(rel: String): String = SourceGuard.readFamily(rel)
}

class StartupOwnershipAuditTest {

    @Test
    fun deferredRuntime_requiresReadyToken() {
        val gate = com.xmankevin.lightspot.core.startup.StartupGate()
        try {
            gate.requireReady()
            org.junit.Assert.fail("Ready 前应失败")
        } catch (_: IllegalStateException) {
        }
        val token = gate.markReady()
        assertEquals(token.nonce, gate.requireReady().nonce)
        assertTrue(gate.ready)
        assertEquals(token.nonce, gate.markReady().nonce)
    }

    @Test
    fun packagesAreAcyclic_andOwnershipIsDeclared() {
        val bootstrap = locateMain("core/startup/bootstrap/BootstrapStores.kt")
        val deps = locateMain("core/startup/migrationdeps/MigrationDependencies.kt")
        val deferred = locateMain("core/startup/deferred/DeferredRuntime.kt")
        assertFalse(bootstrap.hasCode("core.startup.deferred"))
        assertFalse(deps.hasCode("core.startup.deferred"))
        assertTrue(deferred.hasCode("StartupReadyToken"))
        val app = locateMain("AppContainer.kt")
        assertTrue(app.hasCode("fun startDeferredRuntime"))
        assertTrue(app.hasCode("LightSpotBootstrapStores"))
        val lightSpotApp = locateMain("LightSpotApp.kt")
        assertTrue(lightSpotApp.hasCode("startupGate.awaitReady()"))
        val onStart = lightSpotApp.substringAfter("Lifecycle.Event.ON_START").substringBefore("Lifecycle.Event.ON_STOP")
        assertTrue(onStart.hasCode("startupGate.awaitReady()"))
        assertTrue(onStart.hasCode("onAppResumed()"))
        val onStop = lightSpotApp.substringAfter("Lifecycle.Event.ON_STOP").substringBefore("else ->")
        assertTrue(onStop.hasCode("startupGate.awaitReady()"))
        val debugSurvey = lightSpotApp.substringAfter("if (BuildConfig.DEBUG)").substringBefore("ArticleAutoCacheRuntimeScheduler.start")
        assertTrue(debugSurvey.hasCode("Dispatchers.IO"))
        assertTrue(debugSurvey.hasCode("runSystemTtsVoiceSurveyForDebug()"))
        val main = locateMain("MainActivity.kt")
        assertTrue(main.hasCode("stallWriterReleased = result.writerReleased"))
        assertFalse(main.hasCode("stallWriterReleased = true"))
        assertTrue(main.hasCode("hdrGlowOverlayReady && showHome"))
        assertFalse(main.hasCode("coldStartHomeReady"))
        val onResume = main.let { KotlinAst.functionTail(it, "onResume") }
        assertTrue(onResume.hasCode("startupGate.awaitReady()"))
        val service = locateMain("service/PodcastPlaybackService.kt")
        assertTrue(service.hasCode("startupGate.awaitReady()"))
        val shell = locateMain("ui/screens/startup/DatabaseUpgradeScreen.kt")
        assertTrue(shell.hasCode("liveRegion"))
        assertTrue(shell.hasCode("ColdStartAccessibilityPolicy"))
        assertFalse(locateMain("MainActivity.kt").hasCode("ColdStartBrandShell"))
        assertTrue(locateMain("MainActivity.kt").hasCode("ColdStartHomeGate.surface"))
        assertFalse(locateMain("MainActivity.kt").hasCode("showProgressChrome || migrationUi.failed"))
        val engine = locateMain("core/migration/VersionAwareMigrationEngine.kt")
        assertTrue(engine.hasText("plan window="))
        assertTrue(engine.hasText("result=NothingToDo"))
        assertTrue(engine.hasText("result=Succeeded"))
        assertTrue(engine.hasCode("skippedIds"))
        assertTrue(engine.hasCode("steps.keys.toSet()"))
        assertTrue(engine.hasCode("alreadyTerminal"))
        assertTrue(engine.hasText("cached=terminal"))
        val keepAlive = locateMain("data/llm/prevec/PreVecKeepAliveCoordinator.kt")
        val sync = keepAlive.let { KotlinAst.functionTail(it, "syncPreVectorizationBackgroundKeepAlive") }
        assertTrue(sync.hasCode("startupReady()"))
    }

    private fun locateMain(rel: String): String = SourceGuard.readFamily(rel)

}
