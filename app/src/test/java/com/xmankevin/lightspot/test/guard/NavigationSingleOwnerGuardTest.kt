package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航持有者只许 AppShell / ArticleSession / PanelCoordinator。
 * rememberSaveable 持有 selectedTab / openSubPage 的文件冻结，allowlist 只许删。
 */
class NavigationSingleOwnerGuardTest {

    @Test
    fun saveableTabAndSubpage_matchFrozenAllowlist() {
        val actual = SourceGuard.relativePaths { _, text ->
            Regex("""var\s+(selectedTab|openSubPage|lastSettingsSubPage)\s+by\s+rememberSaveable""").containsMatchIn(text)
        }
        SourceGuard.allowlistEqualsExact(actual, NavigationSaveableOwnerAllowlist, "导航 rememberSaveable")
    }

    @Test
    fun settingsSubPageChangeDetection_readsNavigationOwnerNotSaveable() {
        // 1.4.9.03：L2 diff 从 Layers 抽出到 HomeTabReconcileEffects；真相仍是 AppShellNavigationViewModel.subPage。
        val reconcile = SourceGuard.readExact("ui/HomeTabReconcileEffects.kt")
        assertTrue(
            "设置 L2 变更检测只在 remember 里记上一次值（真相 = AppShellNavigationViewModel.subPage）",
            reconcile.hasCode("var lastSettingsSubPage by remember { mutableStateOf(openSubPage) }"),
        )
        assertFalse(reconcile.hasCode("import androidx.compose.runtime.saveable.rememberSaveable"))
        assertFalse(
            SourceGuard.readExact("ui/LightSpotPodcastTabLayer.kt").hasCode("rememberSaveable"),
        )
        assertFalse(
            SourceGuard.readExact("ui/screens/ArticleScreenAnimatedBody.kt").hasCode("rememberSaveable"),
        )
    }

    /** 全仓 `ArticleScreen(` 调用点恰为竖屏 overlay + 横屏窗格宿主两处；注释与函数定义不计。 */
    @Test
    fun articleScreenCallSites_exactlyOverlayAndPaneHost() {
        val callPattern = Regex("""(?<![\w.])ArticleScreen\(""")
        val actual = SourceGuard.relativePaths { _, text ->
            text.lineSequence().any { raw ->
                val line = raw.trim()
                !line.startsWith("*") && !line.startsWith("//") && !line.startsWith("/*") &&
                    !line.hasCode("fun ArticleScreen(") &&
                    callPattern.containsMatchIn(line)
            }
        }
        SourceGuard.allowlistEqualsExact(
            actual,
            setOf("ArticleDetailOverlay.kt", "ui/adaptive/ArticlePaneHost.kt"),
            "ArticleScreen( 调用点",
        )
        val overlay = SourceGuard.readExact("ui/adaptive/ChildPaneStackOverlay.kt")
        assertTrue("子栈文章路由须经 ArticlePaneHost", overlay.hasCode("ArticlePaneHost("))
        assertFalse("子栈不得再有 hostArticleSession 旗", overlay.hasCode("hostArticleSession"))
        val layers = SourceGuard.readExact("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue("首页右栏文章须经 ArticlePaneHost", layers.hasCode("ArticlePaneHost("))
        val screen = SourceGuard.readExact("ui/screens/ArticleScreen.kt")
        assertTrue(
            "正文列表滚动态由宿主必传（导航所有者进程内 Store），不得再 rememberSaveable 兜底",
            screen.hasCode("articleListState: LazyListState,") &&
                !screen.hasCode("saver = LazyListState.Saver"),
        )
    }

    @Test
    fun rotationPageStatePreserver_isFacadeOverAppShellPageStateStore() {
        val preserver = SourceGuard.readExact("ui/adaptive/RotationPageStatePreserver.kt")
        assertFalse("Preserver 不得自持 Map 状态", preserver.hasCode("mutableMapOf"))
        assertFalse(preserver.hasCode("HashMap"))
        assertFalse(preserver.hasCode("scrollPx"))
        assertFalse(preserver.hasCode("listFirstVisibleIndex"))
        assertTrue(preserver.hasCode("fun attach(pageStateStore: AppShellPageStateStore)"))
        val shell = SourceGuard.readExact("ui/shell/AppShellNavigationViewModel.kt")
        assertTrue(shell.hasCode("RotationPageStatePreserver.attach(pageStateStore)"))
        val store = SourceGuard.readExact("ui/shell/AppShellPageStateStore.kt")
        assertTrue(store.hasCode("KEY_PREFIX = \"shell_page_\""))
        assertFalse(
            "滚动双轨 helper 已删",
            SourceGuard.listUnder("ui/adaptive").any { it.name == "SyncScrollStateWithRotationPreserver.kt" },
        )
    }

    @Test
    fun homeNewsL2_ownedByAppShellOnly() {
        val home = SourceGuard.readExact("ui/screens/HomeViewModel.kt")
        assertFalse("Home 不得再持 homeNewsL2", home.hasCode("homeNewsL2"))
        assertFalse(home.hasCode("openHomeNewsL2"))
        assertFalse(home.hasCode("closeHomeNewsL2"))
        val shell = SourceGuard.readExact("ui/shell/AppShellNavigationViewModel.kt")
        assertTrue(shell.hasCode("fun openHomeNewsL2"))
        assertTrue(shell.hasCode("fun closeHomeNewsL2"))
        assertTrue(shell.hasCode("KEY_NEWS_L2 = \"shell_news_l2\""))
        val overlay = SourceGuard.readExact("ui/HomeNewsL2Overlay.kt")
        assertTrue(overlay.hasCode("navVm.closeHomeNewsL2()"))
        assertFalse(overlay.hasCode("viewModel.closeHomeNewsL2()"))
    }

    @Test
    fun childPaneArticleCache_livesOnArticleSession() {
        val overlay = SourceGuard.readExact("ui/adaptive/ChildPaneStackOverlay.kt")
        assertFalse("子栈文章缓存不得 rememberSaveable", overlay.hasCode("rememberSaveable"))
        assertTrue(overlay.hasCode("paneArticleCache"))
        assertTrue(overlay.hasCode("rememberPaneArticle"))
        val session = SourceGuard.readExact("ui/article/ArticleSessionViewModel.kt")
        assertTrue(session.hasCode("fun rememberPaneArticle"))
        assertTrue(session.hasCode("KEY_PANE_ARTICLE_LINKS"))
        assertFalse("SavedStateHandle 只存 link，禁止把 FeedItem Gson 整包写进 Bundle", session.hasCode("paneCacheGson"))
        assertFalse(session.hasCode("article_session_pane_cache_json"))
        assertTrue(session.hasCode("MaxPaneArticleLinks"))
    }

    @Test
    fun scrollStore_isProcessMemory_notSavedState() {
        val store = SourceGuard.readExact("ui/shell/AppShellScrollStore.kt")
        assertFalse("滚动不得再写 SavedStateHandle", store.hasCode("SavedStateHandle"))
        assertFalse(store.hasCode("shell_scroll_"))
        assertTrue(store.hasCode("fun reset("))
        val nav = SourceGuard.readExact("ui/shell/AppShellNavigationViewModel.kt")
        assertTrue(nav.hasCode("AppShellScrollStore()"))
        assertTrue(nav.hasCode("scrollStore.resetKeys"))
        assertTrue(nav.hasCode("resetEnteredChildScroll"))
        val panes = SourceGuard.readExact("ui/adaptive/AdaptivePaneScrollStates.kt")
        assertFalse(
            "chrome remember 冻住第一份引用，禁止按 epoch 换新滚动对象（到不了 Host）",
            panes.hasCode("remember(key, epoch)"),
        )
        assertTrue(panes.hasCode("remember(key)"))
        assertTrue(
            "再进子页须对同一 LazyListState 回顶",
            panes.hasCode("requestScrollToItem(0)"),
        )
        assertTrue(
            "栏目 ScrollState 同样对同一实例回顶",
            panes.hasCode("state.resetToStartWithoutObserving()") &&
                SourceGuard.read("ui/unified/UnifiedListScroll.kt").hasCode("dispatchRawDelta(-current.toFloat())"),
        )
        assertFalse("禁止 Idle 单例冻进 chrome，设置 L2 会永远记位置", panes.hasCode("IdleSettings"))
        assertFalse("禁止 needed 短路，首页首帧会把 Idle 冻进 chrome", panes.hasCode("needed: Boolean"))
        assertTrue(
            "回顶判定须读 Store 现场 epoch，禁止只用滞后的 collectAsState",
            panes.hasCode("fun liveScrollEpoch") && panes.hasCode("store.epoch(key)"),
        )
        val chrome = SourceGuard.readRaw("LightSpotAppChrome.kt")
        assertTrue(
            "chrome 装配须写明滚动对象按第一份引用冻住",
            chrome.contains("滚动对象") && chrome.contains("同一"),
        )
        val settingsFn = panes.let { KotlinAst.functionTail(it, "rememberSettingsSubPageScrollStates") }
        assertEquals(
            "设置 L2 滚动只订一次 epochs，禁止每页一份 collectAsState 拖冷启动",
            1,
            Regex("store\\.epochs\\.collectAsState").findAll(settingsFn).count(),
        )
    }

    @Test
    fun inferenceDetail_usesChildStackLikeOtherL3() {
        val pane = SourceGuard.readExact("ui/screens/InferenceTaskDetailPane.kt")
        assertTrue(pane.hasCode("rememberShellColumnScroll"))
        assertFalse("推理详情滚动不得再写 Preserver.scrollPx", pane.hasCode("scrollMem.scrollPx"))
        assertFalse("禁止 dashboard 私有滚动键", pane.hasCode("inference:dashboard"))
        assertFalse(
            "切走 TAB 不得整页 return 空 Box 卸栏目（会先闪默认位再跳记忆位）",
            Regex("""if\s*\(\s*!isPaneActive\s*\)\s*\{[^}]*return""").containsMatchIn(pane),
        )
        val list = SourceGuard.readExact("ui/screens/InferenceTaskListScreen.kt")
        assertFalse("竖屏推理详情不得 rememberSaveable 滚动", list.hasCode("rememberSaveable"))
        assertFalse("竖屏详情不得另起滚动键", list.hasCode("settings:inference_portrait"))
        assertFalse("禁止列表内再叠一层竖屏详情", list.hasCode("showPortraitDetail"))
        assertFalse("禁止列表内私有 dismiss", list.hasCode("dismissPortraitInferenceDetail"))
        assertFalse("列表不得再挂 InferenceTaskDetailDashboard", list.hasCode("InferenceTaskDetailDashboard"))
        assertFalse("禁止导航 VM 私有进详情入口", list.hasCode("enterInferenceTaskDetail"))
        assertTrue(
            "进详情须走宿主 onOpenTaskDetail（子栈 Push）",
            list.hasCode("onOpenTaskDetail(taskId)"),
        )
        assertTrue(
            "推理列表回顶须按筛选/编辑身份换高度账本",
            list.hasCode("itemSizeLedgerKey = filterPrefs to isEditMode"),
        )
        val policy = SourceGuard.readExact("ui/screens/InferenceTaskListScrollPolicy.kt")
        assertFalse(
            "切走 TAB 不得因 !isPaneActive 卸推理列表",
            policy.hasCode("!isPaneActive && !settingsChildOverlayActive"),
        )
        assertFalse(
            "全局面板盖住不得卸推理列表",
            policy.hasCode("return globalPanel"),
        )
        assertTrue(
            "策略须显式覆盖全局面板盖住",
            policy.hasCode("globalPanelCoversList"),
        )
        assertFalse(
            "推理列表不得因全局面板卸空 Box",
            list.hasCode("pauseHeavyListComposition") || list.hasCode("globalPanelFreezesList"),
        )
        assertFalse(
            "推理列表不得为卸栏去订全局面板 fraction",
            list.hasCode("panelDisplayFraction"),
        )
        assertTrue(
            "覆盖态只许 OverlayCompositionFreezeHost，不许空 Box 卸树",
            list.hasCode("OverlayCompositionFreezeHost("),
        )
        val portraitHost = SourceGuard.readExact("ui/adaptive/PortraitSettingsL2Host.kt")
        assertTrue(
            "竖屏宿主须与横屏一样 pushInferenceTaskDetail",
            portraitHost.hasCode("settingsChildStack.pushInferenceTaskDetail(taskId)"),
        )
        val landscape = SourceGuard.readExact("ui/adaptive/SettingsL2Content.kt")
        assertTrue(
            "横屏 L2 回调须 pushInferenceTaskDetail",
            landscape.hasCode("settingsChildStack.pushInferenceTaskDetail(taskId)"),
        )
        val keys = SourceGuard.readExact("ui/shell/AppShellScrollKeys.kt")
        assertTrue(keys.hasCode("fun inferenceDetail(namespace: String, taskId: String)"))
        val nav = SourceGuard.readExact("ui/shell/AppShellNavigationViewModel.kt")
        assertFalse(
            "禁止 enterInferenceTaskDetail 旁路；详情只走子栈 Push",
            nav.hasCode("fun enterInferenceTaskDetail"),
        )
        val overlays = SourceGuard.readExact("LightSpotAppPortraitOverlays.kt")
        assertTrue(
            "竖屏详情须走与 HDR 同一套 ChildPaneStackOverlay",
            overlays.hasCode("visible = settingsPortraitChildOverlayActive") &&
                overlays.hasCode("ChildPaneStackOverlay("),
        )
    }

    @Test
    fun settingsL3Scroll_verificationScreensUseStore() {
        val article = SourceGuard.readExact("ui/screens/ArticleScreen.kt")
        assertFalse(
            "切走 TAB 不得因 !transitionReady 卸重正文（会 overlay_enter_hold 闪顶再跳记忆位置）",
            article.hasCode("if (!transitionReady || link.isNullOrBlank())"),
        )
        val screens = SourceGuard.listUnder("ui/screens/debug")
            .filter { it.name.endsWith("VerificationScreen.kt") }
        assertTrue("至少要有 HDR / 实况两张验证页", screens.size >= 2)
        for (file in screens) {
            val rel = file.relativeTo(SourceGuard.mainJavaRoot()).path.replace('\\', '/')
            val text = file.readCode()
            assertTrue(
                "$rel 滚动须 rememberShellColumnScroll 或 rememberShellLazyScroll",
                text.hasCode("rememberShellColumnScroll(") || text.hasCode("rememberShellLazyScroll("),
            )
            assertTrue("$rel 须订 navVm.scrollStore", text.hasCode("navVm.scrollStore"))
            assertFalse(
                "$rel 禁止 rememberLazyListState() 当生产滚动",
                text.hasCode("rememberLazyListState()"),
            )
            assertFalse(
                "$rel 禁止 rememberScrollState() 当生产滚动",
                text.hasCode("rememberScrollState()"),
            )
        }
        val keys = SourceGuard.readExact("ui/shell/AppShellScrollKeys.kt")
        assertTrue(keys.hasCode("HDR_VERIFICATION = \"debug:hdr_verification\""))
        assertTrue(keys.hasCode("LIVE_VERIFICATION = \"debug:live_verification\""))
        assertTrue(keys.hasCode("ChildPaneRoute.HdrVerification -> listOf(HDR_VERIFICATION)"))
        assertTrue(keys.hasCode("ChildPaneRoute.LiveVerification -> listOf(LIVE_VERIFICATION)"))
        val panes = SourceGuard.readExact("ui/adaptive/AdaptivePaneScrollStates.kt")
        assertTrue(panes.hasCode("fun rememberShellColumnScroll"))
        assertTrue(panes.hasCode("fun rememberShellLazyScroll"))
        val hdr = SourceGuard.readExact("ui/screens/debug/HdrVerificationScreen.kt")
        assertTrue("HDR 须用 AppShellScrollKeys.HDR_VERIFICATION，禁止平行私有 key", hdr.hasCode("AppShellScrollKeys.HDR_VERIFICATION"))
        assertFalse(hdr.hasCode("HdrVerificationScrollKey"))
        val scaffold = SourceGuard.readExact("ui/unified/SettingsSubpageScaffold.kt")
        assertFalse("Scaffold 禁止本地 rememberScrollState() 兜底", scaffold.hasCode("rememberScrollState()"))
        assertFalse("Scaffold 禁止本地 rememberLazyListState() 兜底", scaffold.hasCode("rememberLazyListState()"))
        val home = SourceGuard.readExact("ui/screens/HomeScreen.kt")
        assertTrue(home.hasCode("listState: LazyListState,"))
        assertFalse("首页 Feed 禁止默认 rememberLazyListState()", home.hasCode("= rememberLazyListState()"))
        val settingsL2 = SourceGuard.readExact("ui/adaptive/SettingsL2Content.kt")
        assertTrue("L2 分流须走 SubPageRoute", settingsL2.hasCode("when (SubPageRoute.fromId(subPage))"))
        val newsL2 = SourceGuard.readExact("ui/HomeNewsL2Overlay.kt")
        assertTrue(
            "资讯 AI 搜索 L2 须走 Store",
            newsL2.hasCode("rememberShellLazyScroll(AppShellScrollKeys.AI_SEARCH"),
        )
        val homeVm = SourceGuard.readExact("ui/screens/HomeViewModel.kt")
        assertFalse(
            "搜索入口不得再经 Home 转发",
            homeVm.hasCode("fun search(keyword: String) = homeSearch.search(keyword)"),
        )
        val insight = SourceGuard.readExact("ui/business/UnifiedInsightComponents.kt")
        assertFalse("洞察卡禁止 displayCopyForUi + Material Text", insight.hasCode("displayCopyForUi"))
        assertTrue(insight.hasCode("DisplayText("))
    }

    @Test
    fun settingsL3_usesChildStack_noPrivateOverlay() {
        val settingsL2 = SourceGuard.readExact("ui/adaptive/SettingsL2Content.kt")
        assertTrue("横竖屏共享 L2 须 pushHdrVerification", settingsL2.hasCode("pushHdrVerification()"))
        assertTrue("横竖屏共享 L2 须 pushLiveVerification", settingsL2.hasCode("pushLiveVerification()"))
        assertTrue("横竖屏共享 L2 须 pushInferenceTaskDetail", settingsL2.hasCode("pushInferenceTaskDetail(taskId)"))
        val portrait = SourceGuard.readExact("ui/adaptive/PortraitSettingsL2Host.kt")
        assertTrue(
            "竖屏须经 SettingsL2PageStore 走共享 SettingsL2Content，不得另写 L3",
            portrait.hasCode("pages.page(") && !portrait.hasCode("InferenceTaskDetailPane(") &&
                settingsL2.hasCode("movableContentOf"),
        )
        assertTrue(
            "竖屏推理详情须 pushInferenceTaskDetail",
            portrait.hasCode("pushInferenceTaskDetail(taskId)"),
        )

        val overlay = SourceGuard.readExact("ui/adaptive/ChildPaneStackOverlay.kt")
        assertTrue(overlay.hasCode("InferenceTaskDetailPane("))
        assertTrue(overlay.hasCode("DebugHdrVerificationPage("))
        assertTrue(overlay.hasCode("DebugLiveVerificationPage("))
        val debugPages = SourceGuard.readSourceSetEntry("debug:debugpack/DebugOnlyRuntime.kt")
        assertTrue(debugPages.hasCode("HdrVerificationScreen("))
        assertTrue(debugPages.hasCode("LiveVerificationScreen("))
        assertTrue(overlay.hasCode("ArticlePaneHost("))
        assertTrue(
            SourceGuard.readExact("LightSpotAppPortraitOverlays.kt").hasCode("ChildPaneStackOverlay("),
        )
        assertTrue(
            SourceGuard.readExact("ui/LightSpotHomeTabSettingsDetail.kt")
                .hasCode("LandscapeChildPaneStackAnimatedOverlay("),
        )

        SourceGuard.allowlistEqualsExact(
            callSites("HdrVerificationScreen("),
            setOf(
                "debug:debugpack/DebugOnlyRuntime.kt",
                "debug:ui/screens/debug/HdrVerificationActivity.kt",
            ),
            "HdrVerificationScreen( 调用点",
        )
        SourceGuard.allowlistEqualsExact(
            callSites("LiveVerificationScreen("),
            setOf("debug:debugpack/DebugOnlyRuntime.kt"),
            "LiveVerificationScreen( 调用点",
        )
        SourceGuard.allowlistEqualsExact(
            callSites("InferenceTaskDetailPane("),
            setOf("ui/adaptive/ChildPaneStackOverlay.kt"),
            "InferenceTaskDetailPane( 调用点",
        )
        SourceGuard.allowlistEqualsExact(
            callSites("InferenceTaskDetailDashboard("),
            setOf("ui/screens/InferenceTaskDetailPane.kt"),
            "InferenceTaskDetailDashboard( 调用点",
        )

        val more = SourceGuard.readExact("ui/screens/MoreSettingsScreen.kt")
        assertFalse("更多设置不得组合 HDR 验证页", hasCall(more, "HdrVerificationScreen("))
        assertFalse("更多设置不得组合实况验证页", hasCall(more, "LiveVerificationScreen("))
        assertFalse("更多设置不得 startActivity 验证 Activity", hasCall(more, "startActivity("))
        val list = SourceGuard.readExact("ui/screens/InferenceTaskListScreen.kt")
        assertFalse("推理列表不得私有竖屏详情旗", list.hasCode("showPortraitDetail"))
        assertFalse("推理列表不得挂 InferenceTaskDetailDashboard", hasCall(list, "InferenceTaskDetailDashboard("))
        assertFalse("推理列表不得挂 InferenceTaskDetailPane", hasCall(list, "InferenceTaskDetailPane("))
    }

    @Test
    fun inactivePane_doesNotUnloadColumnWithEmptyBox() {
        val allowSurfaceOrMedia = setOf(
            "ui/unified/hdr/HdrImageSurfaceView.kt",
            "ui/article/video/VideoBlockInlineDirectStream.kt",
        )
        val emptyBoxUnload = Regex(
            """if\s*\(\s*!(?:isPaneActive|paneActive)\s*\)\s*\{[\s\S]{0,600}?Box\s*\([\s\S]{0,400}?fillMaxSize""",
        )
        val hits = SourceGuard.listUnder("ui").mapNotNull { file ->
            val rel = file.relativeTo(SourceGuard.mainJavaRoot()).path.replace('\\', '/')
            if (rel in allowSurfaceOrMedia) return@mapNotNull null
            val text = file.readCode()
            if (emptyBoxUnload.containsMatchIn(text)) rel else null
        }.toSet()
        assertEquals(
            "切走 TAB 不得用空 Box 卸栏目（HDR Surface / 视频除外）",
            emptySet<String>(),
            hits,
        )
        val readLater = SourceGuard.readExact("ui/screens/ReadLaterScreen.kt")
        assertFalse(
            "稍后读不得在 !isPaneActive 时整页空 Box",
            Regex(
                """if\s*\(\s*!isPaneActive\s*\)\s*\{[\s\S]{0,400}?Box\s*\([\s\S]{0,300}?fillMaxSize""",
            ).containsMatchIn(readLater),
        )
        assertTrue(
            "稍后读切走 TAB 只让位返回键",
            readLater.hasCode("if (isPaneActive) {") &&
                readLater.hasCode("SettingsSubpageSystemBack(onBack = onBack)"),
        )
        val inferenceList = SourceGuard.readExact("ui/screens/InferenceTaskListScreen.kt")
        assertFalse(
            "推理列表不得因覆盖态卸空 Box",
            inferenceList.hasCode("pauseHeavyListComposition"),
        )
        assertFalse(
            "推理列表不得再为卸栏订全局面板",
            inferenceList.hasCode("panelDisplayFraction") || inferenceList.hasCode("LocalPanelCoordinator"),
        )
    }

    private fun callSites(token: String): Set<String> =
        SourceGuard.relativePathsAcrossSourceSets { _, text -> hasCall(text, token) }

    private fun hasCall(text: String, token: String): Boolean {
        // 允许 FQCN（`.HdrVerificationScreen(`），禁止标识符后缀误匹配。
        val pattern = Regex("""(?<!\w)${Regex.escape(token)}""")
        return text.lineSequence().any { raw ->
            val line = raw.trim()
            !line.startsWith("*") && !line.startsWith("//") && !line.startsWith("/*") &&
                !line.hasCode("fun $token") &&
                pattern.containsMatchIn(line)
        }
    }
}
