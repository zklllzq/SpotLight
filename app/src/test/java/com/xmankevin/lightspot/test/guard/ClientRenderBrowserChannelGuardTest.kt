package com.xmankevin.lightspot.test.guard

import com.xmankevin.lightspot.data.article.ArticleClientRenderResolveTimeoutMs
import com.xmankevin.lightspot.data.article.ArticleWafResolveTimeoutMs
import com.xmankevin.lightspot.data.article.ArticleWafUnlockCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 客户端渲染空壳页（OkHttp 只拿到 `<div id="root">`）收口：
 * - 认空壳只看这次响应（Policy），不记 host；先取壳里现成的文章数据，取不到才渲染。
 * - 渲染复用唯一的同窗隐形 WebView 通道（WAF 协调器 + Host + WebView），只在用户打开这一篇时触发；
 *   不拿 token、不拉同站、不进自动缓存、不写 SummaryOnly 的 WAF 摘要态。
 * - 渲染失败只按精确 link 冷却，用户点重新加载解除。
 * - WebView 仍不落库，落盘只走 ArticleContentEngine。
 */
class ClientRenderBrowserChannelGuardTest {

    @Test
    fun reasonTimeouts_clientRenderShorterThanWaf() {
        assertEquals(ArticleWafResolveTimeoutMs, ArticleWafUnlockCoordinator.Reason.Waf.resolveTimeoutMs)
        assertEquals(
            ArticleClientRenderResolveTimeoutMs,
            ArticleWafUnlockCoordinator.Reason.ClientRender.resolveTimeoutMs,
        )
        assertTrue(ArticleClientRenderResolveTimeoutMs < ArticleWafResolveTimeoutMs)
    }

    @Test
    fun scraper_inspectsFullDocumentBeforeHeadIsDropped() {
        val scraper = SourceGuard.read("data/article/WebScraper.kt")
        assertTrue(scraper.hasCode("ClientRenderedShellPolicy.inspect("))
        assertTrue(
            "直接 PDF 须进文件正文面，禁止当 HTML body.string / 浏览器 tip",
            scraper.hasCode("isPdfArticleUrl(") && scraper.hasCode("FileResource(ArticleFileKind.PDF)"),
        )
        assertTrue(
            "其它文件链接须标应用内不支持，禁止当 HTML body.string 或进浏览器通道",
            scraper.hasCode("isDirectNonHtmlArticleUrl(") && scraper.hasCode("FileResource(ArticleFileKind.UNSUPPORTED)"),
        )
        assertFalse("文件不得冒充浏览器状态码", scraper.hasCode("BrowserOnly(200)"))
        assertTrue(scraper.hasCode("response.isSuccessful && ArticleWafUnlockPolicy.isNonHtmlContentType(contentType)"))
        assertTrue(scraper.hasCode("isPdfContentType("))
        assertTrue(scraper.hasCode("clientRendered"))
        val policy = SourceGuard.read("data/article/ClientRenderedShellPolicy.kt")
        assertFalse("空壳判定不得按域名/host 记忆", policy.hasCode("hostOf"))
        assertFalse("空壳判定不得读 host", policy.hasCode("URI("))
    }

    @Test
    fun engine_returnsNeedsBrowserRender_andOnlyThere() {
        val engine = SourceGuard.read("data/article/ArticleContentEngine.kt")
        assertTrue(engine.hasCode("NeedsBrowserRender"))
        assertTrue(engine.hasCode("needsBrowserRender = true"))
        assertTrue(engine.hasCode("NetworkFetchAttempt.FileResource(htmlOutcome.kind)"))
        assertTrue(engine.hasCode("fileKind = network.kind"))
        val normalize = KotlinAst.functionTail(engine, "normalizeFetchedPage")
        assertTrue("空壳只认壳内现成正文", normalize.hasCode("shell.embeddedBodyHtml"))
        assertTrue("规范化走共用入口", normalize.hasCode("normalizeHtml(link, html)"))
        assertTrue("基址走 <base>", KotlinAst.functionTail(engine, "normalizeHtml").hasCode("htmlDocumentBase("))
        assertTrue("壳内正文须过质量门", normalize.hasCode("ArticleContentQualityGate.evaluate("))
        assertFalse("Engine 不得直触协调器", engine.hasCode("ArticleWafUnlockCoordinator"))
        val persistBrowser = KotlinAst.functionTail(engine, "mergeAndPersistBrowserResolvedFullText")
        assertTrue(
            "浏览器落盘须拒诊断壳，禁止 BootError 类 HTML saved=true",
            persistBrowser.hasCode("isClientRenderDiagnosticShell("),
        )
    }

    @Test
    fun autoCacheProbe_normalizesThroughEngineEntry() {
        val autoCache = SourceGuard.read("data/article/autocache/ArticleContentAutoCache.kt")
        val probe = KotlinAst.functionTail(autoCache, "processOneArticle")
        assertTrue("自动缓存抓到的页面须走 Engine 同一规范化入口", probe.hasCode("articleContentEngine.normalizeFetchedPage("))
        assertFalse("自动缓存不得拿原始页面另起规范化", probe.hasCode("bodyHtml"))
    }

    @Test
    fun onlyUserOpenPaths_enqueueClientRender() {
        val router = SourceGuard.read("data/article/ArticleUserOpenFullTextRouting.kt")
        val route = KotlinAst.functionTail(router, "routeUserOpenFullTextAttempt")
        assertTrue("文件先进文件正文面，不进浏览器通道", route.hasCode("attempt.fileKind?.let { kind -> openFileBody(kind) return }"))
        assertTrue(
            "当前正文已完整时不得再动用浏览器通道",
            route.hasCode("val escalate = ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel("),
        )
        assertTrue(route.hasCode("if (attempt.needsBrowserRender && escalate)"))
        assertTrue(route.hasCode("enqueueClientRender("))
        val callers = SourceGuard.listMainKotlin()
            .filter { KotlinAst.codeOnly(it).hasCode("routeUserOpenFullTextAttempt(") }
            .map { it.name }
            .toSet()
        assertEquals(
            "只有打开文章与补全文两条用户路径能升浏览器通道",
            setOf("ArticleUserOpenFullTextRouting.kt", "ArticleSessionCoordinator.kt", "ArticleSessionViewModel.kt"),
            callers,
        )
        val enqueuers = SourceGuard.listMainKotlin()
            .filter { KotlinAst.codeOnly(it).hasCode("enqueueClientRender(") }
            .map { it.name }
            .toSet()
        assertEquals(
            "渲染入队只在路由与协调器自身",
            setOf("ArticleUserOpenFullTextRouting.kt", "ArticleWafUnlockCoordinator.kt"),
            enqueuers,
        )
        val sessionCoord = SourceGuard.read("data/article/ArticleSessionCoordinator.kt")
        assertTrue(
            "early 空块时须与 Screen 同源补齐 RSS/块缓存再判定，禁止空块误升渲染原网页",
            sessionCoord.hasCode("resolveBlocksForBrowserChannelEscalate(feedRepo, item, opened)"),
        )
        assertTrue(
            KotlinAst.functionTail(router, "resolveBlocksForBrowserChannelEscalate").hasCode("descriptionHtmlOf("),
        )
        val vm = SourceGuard.read("ui/article/ArticleSessionViewModel.kt")
        assertTrue("文件正文面只有协调器一个所有者", vm.hasCode("articleHelper.openArticleFileBody(link, kind)"))
        assertFalse(vm.hasCode("launchArticleFileBody("))
        assertTrue(sessionCoord.hasCode("fileBodyJob = launchArticleFileBody("))
        val fileBody = SourceGuard.read("data/article/pdf/ArticleFileBodyOpen.kt")
        assertFalse("文件正文面不得入队浏览器通道", fileBody.hasCode("ArticleWafUnlockCoordinator"))
        assertTrue("文件正文面须结束渲染进度态", fileBody.hasCode("wafUnlockClientRender = false"))
    }

    @Test
    fun engine_reusesOnlySettledNetworkAttempts() {
        val engine = SourceGuard.read("data/article/ArticleContentEngine.kt")
        assertTrue("同链接排队者先看最近结果", engine.hasCode("recentNetworkAttempts.get(link)"))
        assertTrue(
            "只复用正文与文件结论；拦截、要浏览器渲染、失败必须重新联网",
            engine.hasCode(
                "if (attempt is NetworkFetchAttempt.Ready || attempt is NetworkFetchAttempt.FileResource)",
            ),
        )
        assertFalse(engine.hasCode("recentNetworkAttempts.put(link, NetworkFetchAttempt.WafBlocked"))
    }

    @Test
    fun pdfStore_cachesOnlyRealPdf_onInjectedDispatcher() {
        val store = SourceGuard.read("data/article/pdf/ArticlePdfDocumentStore.kt")
        assertTrue("PDF 放系统可回收的缓存目录", store.hasCode("File(context.cacheDir, DIR)"))
        assertTrue("文件头不是 %PDF 不落盘", store.hasText("%PDF") && store.hasCode("head.contentEquals(PDF_MAGIC)"))
        assertTrue("先写临时文件校验后再改名", store.hasCode("tmp.renameTo(target)"))
        assertTrue(store.hasCode("withContext(ioDispatcher)"))
        assertFalse(store.hasCode("Dispatchers."))
        val host = SourceGuard.read("ui/business/ArticlePdfViewerHost.kt")
        assertFalse("阅读宿主不自带提示条，加载与失败画面由文章页统一给", host.hasCode("UnifiedTip("))
        assertTrue(
            "横竖屏沿用已打开的文档，文章关掉才释放",
            host.hasCode("openedDocument(pdfUri)") && host.hasCode("holdDocument(pdfUri, opened)") && host.hasCode("releaseDocument()"),
        )
        assertFalse("宿主离开不得关掉文档，否则切换会先闪标题页再重新打开", host.hasCode("opened?.close()"))
        assertTrue(
            "文章关掉时退场动画还在画阅读器，等最后一个阅读器拆掉再关文档；关掉的会话整份移除",
            host.hasCode("scrollStore.attachHost()") &&
                host.hasCode("onDispose { scrollStore.detachHost() }") &&
                host.hasCode("if (attachedHosts == 0) retire()") &&
                host.hasCode("articlePdfScrollStores.remove(link, this)"),
        )
        assertFalse(
            "切换时不得把阅读器透明度打成 0：会先空白，竖屏还不重绘，要摸一下才出现",
            host.hasCode("graphicsLayer") || host.hasCode("alpha ="),
        )
        assertTrue("打开文档只走仓库入口，开始/结果/久等都进会话日志", host.hasCode("ArticlePdfDocumentStore.openDocument(context, pdfUri)"))
        assertFalse(host.hasCode("SandboxedPdfLoader("))
        assertTrue("下载前把托管站预览页换成原始文件", store.hasCode("val downloadUrl = articleFileDownloadUrl(articleUrl)"))
        assertTrue("沙箱库连不上服务时无限等，须限时转失败", store.hasCode("withTimeoutOrNull(OPEN_TIMEOUT_MS)"))
        val app = SourceGuard.read("LightSpotApp.kt")
        assertTrue("PDF 沙箱跑在隔离进程，应用级初始化会让它启动即崩", app.hasCode("if (android.os.Process.isIsolated()) return"))
    }

    @Test
    fun pdfReader_immersiveScroll_backToTop_andThumb() {
        val host = SourceGuard.read("ui/business/ArticlePdfViewerHost.kt")
        assertTrue("内边距交给阅读器内部，内容才能从顶栏下、导航条下穿过", host.hasCode("contentPadding = contentPadding"))
        assertFalse("外层不得再按内边距裁掉阅读面", host.hasCode(".padding(contentPadding)"))
        assertTrue(
            "阅读器自带滑块与页码底不画，改由页面浮层的统一组件画",
            host.hasCode("fastScrollVerticalThumbDrawableRes = R.drawable.pdf_fast_scroll_hidden") &&
                host.hasCode("fastScrollPageIndicatorBackgroundDrawableRes = R.drawable.pdf_fast_scroll_hidden"),
        )
        val overrides = SourceGuard.repoFile("app/src/main/res/values/pdf_reader_overrides.xml").readCode()
        assertTrue(
            "阅读器自带页码字号归零：库显示/收起时重设文字透明度，靠颜色透明藏不住，会在胶囊下重复一份",
            Regex("""<dimen name="page_indicator_text_size"[^>]*>0dp</dimen>""").containsMatchIn(overrides),
        )
        assertTrue("回到顶部走统一组件", host.hasCode("UnifiedBackToTop("))
        assertTrue("页码与滑块走统一组件", host.hasCode("UnifiedScrollIndicator("))
        assertTrue(
            "短页贴顶：库默认垂直居中，横屏回顶会停在中间",
            host.hasCode("verticalAlignment = PdfView.VERTICAL_ALIGNMENT_TOP"),
        )
        assertTrue("回顶先停惯性再滚到内容顶", host.hasCode("forceFinished(true)") && host.hasCode("Int.MIN_VALUE"))
        assertTrue(
            "回顶滚动和正文列表同一段时长",
            host.hasCode("durationMillis = BackToTopScrollDurationMs"),
        )
        assertTrue(
            "横竖屏等首屏画出来再用阅读器自己的跳页恢复，拆掉时的回顶不能覆盖旧位置",
            host.hasCode("viewer.scrollToPage(target.page)") &&
                host.hasCode("onFirstContentLoad = {") &&
                host.hasCode("articlePdfNextAnchor(") &&
                host.hasCode("snapshotFlow {") &&
                host.hasCode("scrollStore.viewer.firstVisiblePage"),
        )
        val activity = SourceGuard.read("MainActivity.kt")
        assertTrue(
            "关掉文章才清阅读位置，旋转同一帧换入口不清；只在提交后同步，不在组合里改状态",
            activity.hasCode("SideEffect { syncArticlePdfScrollSessions(pdfArticleSurfaces) }"),
        )
        assertTrue("拖动以起点为基准补差，不读滚动后当帧的可见页", host.hasCode("base.scrollDeltaPx(fraction) - dragAppliedPx"))
        val indicator = SourceGuard.read("ui/unified/UnifiedScrollIndicator.kt")
        assertTrue("页码胶囊是统一胶囊按钮", indicator.hasCode("UnifiedCapsuleButton("))
        assertTrue("页码胶囊不画浮动投影，玻璃仍走顶栏胶囊那条路径", indicator.hasCode("useShadow = false"))
        assertTrue(
            "出现/收起只渐显渐隐",
            indicator.hasCode("enter = fadeIn(ScrollIndicatorFadeSpec)") && indicator.hasCode("exit = fadeOut(ScrollIndicatorFadeSpec)"),
        )
        assertFalse(indicator.hasCode("UnifiedAnimatedVisibility(") || indicator.hasCode("expandVertically") || indicator.hasCode("shrinkVertically"))
        assertFalse("采样走页面已有采样层，不另起", indicator.hasCode("layerBackdrop") || indicator.hasCode("rememberLayerBackdrop"))
        val screen = SourceGuard.read("ui/screens/ArticleScreen.kt")
        assertTrue(screen.hasCode("state.article.fileBody is ArticleFileBody.PdfReady"))
        assertTrue("PDF 回到顶部沿用文章页命令编号", screen.hasCode("ArticlePdfBackToTop(") && screen.hasText("list.top.article"))
        assertTrue("快速定位放页面浮层，玻璃才能采到 PDF", screen.hasCode("ArticlePdfFastScroller("))
        assertTrue("PDF 离开顶部即显示顶栏标题", screen.hasCode("resolveArticlePdfTopBarTitleVisible(pdfScrollStore.scrolledPx)"))
        val body = SourceGuard.read("ui/screens/ArticleScreenAnimatedBody.kt")
        assertTrue("阅读面与回到顶部共用同一份滚动状态", body.hasCode("scrollStore = pdfScrollStore"))
    }

    @Test
    fun coordinator_renderReason_skipsTokenSameHostAndSeeds() {
        val c = SourceGuard.read("data/article/ArticleWafUnlockCoordinator.kt")
        assertTrue(c.hasCode("fun enqueueClientRender"))
        assertTrue(c.hasCode("ClientRenderFailureCache.isCoolingDown("))
        assertTrue(c.hasCode("ClientRenderFailureCache.record("))
        assertTrue(c.hasCode("reasonOf(job.link) == Reason.Waf"))
        assertTrue(c.hasCode("reasonOf(link) == Reason.Waf"))
        assertTrue(c.hasCode("activeResolveTimeoutMs"))
        assertTrue(c.hasCode("reasonOf(link).resolveTimeoutMs"))
        val seed = KotlinAst.functionTail(c, "enqueueHostUnlockSeed")
        assertTrue("自动缓存种子只能是验证任务", seed.hasCode("reasons[normalized] = Reason.Waf"))
        assertFalse("渲染任务不得走自动缓存种子入口", seed.hasCode("Reason.ClientRender"))
        val enqueue = KotlinAst.functionTail(c, "enqueueUserJob")
        assertTrue("排队中再入队须按这次原因覆盖", enqueue.hasCode("reasons[normalized] = reason"))
        val rebudget = KotlinAst.functionTail(c, "switchToHumanChallengeBudgetLocked")
        assertTrue("升人工验证改按验证预算", rebudget.hasCode("reasons[link] = Reason.Waf"))
        assertTrue(rebudget.hasCode("_activeResolveTimeoutMs.value = resolveTimeoutMs"))
        assertTrue(rebudget.hasCode("scheduleWatchdog(link)"))
        assertTrue(
            "弹窗可见前先换预算",
            KotlinAst.functionTail(c, "requestVisibleHumanChallenge").hasCode("switchToHumanChallengeBudgetLocked("),
        )
    }

    @Test
    fun webViewAndHost_shareReasonTimeout_andStillDoNotPersist() {
        val webView = SourceGuard.read("ui/business/ArticleWafChallengeWebView.kt")
        val host = SourceGuard.read("ui/business/ArticleWafUnlockHost.kt")
        assertTrue(webView.hasCode("resolveTimeoutMs"))
        assertTrue(host.hasCode("activeResolveTimeoutMs"))
        assertTrue(host.hasCode("resolveTimeoutMs = resolveTimeoutMs"))
        assertFalse("WebView 不得直写块缓存", webView.hasCode("saveArticleBlockCache"))
    }

    @Test
    fun failure_usesDistinctToast_andNeverMarksWafSummaryOnly() {
        val vm = SourceGuard.read("ui/article/ArticleSessionViewModel.kt")
        assertTrue(vm.hasCode("clientRenderUnavailableToast"))
        assertTrue(vm.hasCode("wafBlockedPartialToast"))
        val reload = SourceGuard.read("data/article/ArticleSessionReload.kt")
        assertTrue("重新加载必须解除渲染失败冷却", reload.hasCode("ClientRenderFailureCache.clear("))
        assertFalse("禁止按 host 记渲染失败", SourceGuard.read("data/article/ClientRenderFailureCache.kt").hasCode("host"))
    }

    @Test
    fun clientRejectedStatus_goesToBrowserChannel_butNeverFromBackgroundPaths() {
        val scraper = SourceGuard.read("data/article/WebScraper.kt")
        assertTrue(scraper.hasCode("ArticleHtmlFetchOutcome.BrowserOnly("))
        assertTrue(scraper.hasCode("isBrowserOnlyHttpStatus("))
        assertTrue("Cloudflare 质询头并入 WAF 动作头", scraper.hasCode("WafChallengeDetector.HEADER_CF_MITIGATED"))
        val engine = SourceGuard.read("data/article/ArticleContentEngine.kt")
        assertTrue(engine.hasCode("is ArticleHtmlFetchOutcome.BrowserOnly"))
        val autoCache = SourceGuard.read("data/article/autocache/ArticleContentAutoCache.kt")
        assertTrue(autoCache.hasCode("is ArticleHtmlFetchOutcome.BrowserOnly -> Unit"))
    }
}
