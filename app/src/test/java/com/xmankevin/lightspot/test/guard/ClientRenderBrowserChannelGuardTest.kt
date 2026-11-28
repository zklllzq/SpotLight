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
        val normalize = KotlinAst.functionTail(engine, "normalizeFetchedPage")
        assertTrue("空壳只认壳内现成正文", normalize.hasCode("shell.embeddedBodyHtml"))
        assertTrue("规范化走共用入口", normalize.hasCode("normalizeHtml(link, html)"))
        assertTrue("基址走 <base>", KotlinAst.functionTail(engine, "normalizeHtml").hasCode("htmlDocumentBase("))
        assertTrue("壳内正文须过质量门", normalize.hasCode("ArticleContentQualityGate.evaluate("))
        assertFalse("Engine 不得直触协调器", engine.hasCode("ArticleWafUnlockCoordinator"))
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
        val sessionCoord = SourceGuard.read("data/article/ArticleSessionCoordinator.kt")
        val vm = SourceGuard.read("ui/article/ArticleSessionViewModel.kt")
        assertTrue(sessionCoord.hasCode("if (fullTextAttempt.needsBrowserRender && escalate)"))
        assertTrue(sessionCoord.hasCode("enqueueClientRender("))
        assertTrue(vm.hasCode("if (attempt.needsBrowserRender && escalate)"))
        for (owner in listOf(sessionCoord, vm)) {
            assertTrue(
                "当前正文已完整时不得再动用浏览器通道",
                owner.hasCode("val escalate = ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel("),
            )
        }
        assertTrue(vm.hasCode("enqueueClientRender("))
        val autoCache = SourceGuard.read("data/article/autocache/ArticleContentAutoCache.kt")
        assertFalse("自动缓存不得触发客户端渲染", autoCache.hasCode("enqueueClientRender"))
        val podcast = SourceGuard.listUnder("data/podcast").filter { KotlinAst.codeOnly(it).hasCode("enqueueClientRender") }
        assertTrue("播客生成不得触发客户端渲染：$podcast", podcast.isEmpty())
        for (ui in listOf("ui/screens/ArticleScreen.kt", "ui/screens/ArticleScreenAnimatedBody.kt", "ui/screens/ArticleScreenState.kt")) {
            assertFalse("$ui 不得入队渲染", SourceGuard.read(ui).hasCode("enqueueClientRender"))
        }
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
