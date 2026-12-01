package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收口：Ars 等人机验证不得再靠隐形 1dp WebView 空转到 90s。
 *
 * 谁干了不该干的事：隐形 Resolver 越权解可见 captcha；AutoCache 种子占唯一 WebView。
 * 哪里在打架：用户 enqueue 排在种子后面、三套时钟只有 Resolver 会 fail。
 *         怎么收口：Detector 识别人机验证；Policy 决策；用户抢占种子；Host 用 UnifiedDialog contentFillViewport
 * 在完整视口新建 WebView（禁止 1dp 挪进弹窗）；落盘仍只走 ArticleContentEngine。
 * 禁止新抓取通道、禁止 Haze、禁止拆玻璃。
 */
class ArticleWafHumanCaptchaUnlockGuardTest {

    @Test
    fun detector_splitsSilentChallengeFromHumanCaptcha() {
        val detector = SourceGuard.read("data/article/WafChallengeDetector.kt")
        assertTrue(detector.hasCode("fun looksLikeHumanCaptcha"))
        assertTrue(detector.hasText("human verification"))
        assertTrue(detector.hasCode("looksLikeHumanCaptcha(html)"))
        assertTrue(detector.hasCode("fun looksLikeHumanCaptchaResponse"))
    }

    @Test
    fun policy_ownsPreemptVisibleAndDeadline() {
        val policy = SourceGuard.read("data/article/ArticleWafUnlockPolicy.kt")
        assertTrue(policy.hasCode("fun shouldPreemptActive"))
        assertTrue(policy.hasCode("fun visibleCaptchaDecision"))
        assertTrue(policy.hasCode("FailSeed"))
        assertTrue(policy.hasCode("ShowOverlay"))
        assertTrue(policy.hasCode("fun resolveObservedState"))
        assertTrue(policy.hasCode("fun isDeadlineExpired"))
        assertTrue(policy.hasCode("fun userInitiatedFlag"))
        assertTrue(policy.hasCode("humanCaptchaKnown"))
        assertTrue(policy.hasCode("fun interstitialHtmlForVisibleChallenge"))
        assertTrue(policy.hasCode("fun isWafInterstitialDocument"))
        assertTrue(policy.hasCode("fun isNetworkChallengeResponse"))
        assertFalse("用户打开路径不再 skip OkHttp，bypass 决策已删", policy.hasCode("fun shouldBypassNetworkForKnownWafHost"))
        assertTrue(policy.hasCode("fun shouldTryTokenBeforeWebView"))
        assertTrue(policy.hasCode("fun shouldCompleteFromBrowser"))
        assertTrue(policy.hasCode("leftChallengeDocument"))
        assertTrue(policy.hasCode("fun shouldKeepVisibleChallengeAfterPersistMiss"))
        assertTrue(policy.hasCode("fun shouldEnqueueHostUnlockSeed"))
        assertTrue(policy.hasCode("fun shouldPaintChallengeWebView"))
        assertTrue(policy.hasCode("fun shouldCreateChallengeWebView"))
        assertFalse("可见验证复用 token，不设清 token 决策", policy.hasCode("fun shouldExpireWafTokenBeforeChallengeLoad"))
        assertTrue(policy.hasCode("fun shouldEndVisibleChallengeForNonHtml"))
        assertTrue(policy.hasCode("fun isClientRenderDiagnosticShell"))
        assertFalse("弹窗决策只留 visibleCaptchaDecision", policy.hasCode("fun shouldStartVisible"))
        assertFalse("挂 WebView 决策只留 visibleCaptchaDecision", policy.hasCode("fun shouldAttachChallengeWebView"))
        assertFalse("禁止恒等 expire 包装", policy.hasCode("fun shouldExpireWebViewWafTokenBeforeLoad"))
        assertFalse("禁止恒等 load 包装", policy.hasCode("fun shouldLoadInterstitialHtml"))
        assertFalse("禁止恒真 snippet 采样包装", policy.hasCode("fun shouldSampleCaptchaSnippet"))
        assertFalse("Detector 已有 looksLikeHumanCaptcha", policy.hasCode("fun looksLikeHumanCaptchaSnippet"))
    }

    @Test
    fun coordinator_userPreemptsSeed_andWatchdogFails() {
        val coordinator = SourceGuard.read("data/article/ArticleWafUnlockCoordinator.kt")
        assertTrue(coordinator.hasCode("promoteUserLocked"))
        assertTrue(coordinator.hasCode("preemptActiveSeedLocked"))
        assertTrue(coordinator.hasCode("requestVisibleHumanChallenge"))
        assertTrue(coordinator.hasCode("scheduleWatchdog"))
        assertTrue(coordinator.hasCode("visibleHumanChallenge"))
        assertTrue(coordinator.hasCode("ArticleWafUnlockPolicy"))
        assertTrue(coordinator.hasCode("userInitiatedFlag"))
        assertTrue(coordinator.hasCode("mergeAndPersistBrowserResolvedFullText"))
        assertTrue(coordinator.hasCode("onVisibleChallengeClosed"))
        assertTrue(coordinator.hasCode("visibleCaptchaDecision"))
        assertTrue(coordinator.hasText("persist miss keep visible captcha"))
        assertTrue(coordinator.hasText("seed skip webview known captcha"))
        assertTrue(coordinator.hasCode("visibleChallengeHtml"))
        assertTrue(coordinator.hasCode("interstitialHtmlByLink"))
        assertTrue(coordinator.hasCode("WafChallengeHostRegistry.markHumanCaptcha"))
        assertFalse(
            "人机标记只走 Store，禁止 Coordinator 再维护一份 ConcurrentHashMap",
            coordinator.hasCode("requiresVisibleCaptcha"),
        )
        assertFalse(
            "人机已确认后 StayInvisible 不得再当 requestVisible 分支",
            coordinator.hasCode("StayInvisible -> Unit"),
        )
        assertFalse(
            "队列 Job 不得再带未读的 userInitiated 字段",
            coordinator.hasCode("val userInitiated: Boolean"),
        )
        assertFalse(
            "禁止 userInitiated[activeLink]：activeLink 为空时 ConcurrentHashMap.get(null) 闪退",
            coordinator.hasCode("userInitiated[activeLink]"),
        )
    }

    @Test
    fun host_visibleCaptchaUsesUnifiedDialog_fillViewport_newWebView() {
        val host = SourceGuard.read("ui/business/ArticleWafUnlockHost.kt")
        assertTrue(host.hasCode("UnifiedDialog("))
        assertTrue(host.hasCode("contentFillViewport = true"))
        assertTrue(host.hasCode("onVisibleChallengeClosed"))
        assertTrue(host.hasCode("ArticleWafChallengeWebView("))
        assertTrue(host.hasCode("visibleChallengeHtml"))
        assertTrue(host.hasCode("interstitialHtml"))
        assertTrue(host.hasCode("clip(RectangleShape)"))
        assertFalse("禁止把 1dp WebView 挪进弹窗（残缺 viewport）", host.hasCode("movableContentOf"))
        assertFalse("禁止再引入 Haze", host.contains("haze", ignoreCase = true))
        assertFalse("WebView 不得包进 layerBackdrop 源", host.hasCode("layerBackdrop"))
        assertFalse("禁止第二套抓取", host.hasCode("android.webkit.WebView"))
    }

    @Test
    fun policy_ownsPollKernel_withoutComposeOrWebViewOrResolverFile() {
        val policy = SourceGuard.read("data/article/ArticleWafUnlockPolicy.kt")
        assertTrue(policy.hasCode("fun interpretPollRound"))
        assertTrue(policy.hasCode("fun isBrowserResolvedArticleHtml"))
        assertTrue(policy.hasCode("fun isArticleTextReady"))
        assertTrue(policy.hasCode("fun shouldSampleDocumentHtml"))
        assertTrue(policy.hasCode("shouldCompleteFromBrowser"))
        assertTrue(policy.hasCode("fun isDocumentClassified"))
        assertTrue(policy.hasCode("WafChallengeHostRegistry.markHumanCaptcha"))
        assertTrue(policy.hasCode("WafHumanCaptchaHostStore.isMarked"))
        assertFalse("决策核禁止 Compose", policy.hasCode("androidx.compose"))
        assertFalse("决策核禁止 WebView", policy.hasCode("android.webkit.WebView"))
        assertFalse("禁止再留 Resolver 文件", SourceGuard.exists("data/article/ArticleWafChallengeResolver.kt"))
        assertFalse(
            "旧路径不得还在 business",
            SourceGuard.exists("ui/business/ArticleWafChallengeResolver.kt"),
        )
    }

    @Test
    fun webView_onlyPaintsAndSamples_decisionsGoToPolicy() {
        val webView = SourceGuard.read("ui/business/ArticleWafChallengeWebView.kt")
        assertTrue(webView.hasCode("visible: Boolean"))
        assertTrue(webView.hasCode("onNeedsVisible"))
        assertTrue(webView.hasCode("ArticleWafUnlockPolicy.interpretPollRound"))
        assertTrue(webView.hasText("WebView not attached"))
        assertTrue(webView.hasCode("fillMaxSize()"))
        assertTrue(webView.hasCode("size(1.dp)"))
        assertTrue(webView.hasCode("shouldCreateChallengeWebView"))
        assertTrue(webView.hasCode("clip(RectangleShape)"))
        assertTrue(webView.hasCode("onReceivedHttpError"))
        assertTrue(webView.hasCode("setAcceptThirdPartyCookies"))
        assertTrue(webView.hasCode("loadDataWithBaseURL"))
        assertFalse("可见验证不得清 aws-waf-token，避免解一半被刷成新验证", webView.hasText("aws-waf-token=; Max-Age=0"))
        assertFalse(webView.hasCode("expireAwsWafTokenCookie"))
        assertTrue(webView.hasCode("endForNonHtml"))
        assertTrue(webView.hasCode("failAsClientRender"))
        assertTrue(webView.hasCode("interstitialHtml"))
        assertTrue(webView.hasCode("leftChallengeDocument"))
        assertTrue(webView.hasText("left challenge document"))
        assertTrue(webView.hasCode("visible || requestedVisible"))
        assertFalse("可见验证不得再限高 420", webView.hasCode("VisibleWebViewMaxHeight"))
        assertFalse("禁止 Haze", webView.contains("haze", ignoreCase = true))
        assertFalse("禁止 tint-only 降级开关", webView.contains("tint-only", ignoreCase = true))
        assertFalse("上屏层不得再写 captcha 判定", webView.hasCode("WafChallengeDetector"))
        assertFalse("上屏层不得再写完成判定", webView.hasCode("ArticleWafUnlockPolicy.shouldCompleteFromBrowser"))
        assertFalse("禁止再订 Resolver", webView.hasCode("ArticleWafChallengeResolver"))
        assertFalse("可见通道不得再绕 Policy 预判 stillCaptcha", webView.hasCode("looksLikeHumanCaptchaSnippet"))
        assertFalse("禁止恒真采样包装", webView.hasCode("shouldSampleCaptchaSnippet"))
    }

    @Test
    fun sessionOwner_enqueuesWaf_screenDoesNot() {
        val router = SourceGuard.read("data/article/ArticleUserOpenFullTextRouting.kt")
        assertTrue(router.hasCode("if (attempt.blockedByWaf && escalate)"))
        assertTrue(router.hasCode("ArticleWafUnlockCoordinator.enqueue("))
        assertTrue(router.hasCode("interstitialHtml = attempt.interstitialHtml"))
        val session = SourceGuard.read("ui/article/ArticleSessionViewModel.kt")
        val sessionCoord = SourceGuard.read("data/article/ArticleSessionCoordinator.kt")
        for (owner in listOf(session, sessionCoord)) {
            assertTrue("会话所有者经同一路由入队人机验证", owner.hasCode("routeUserOpenFullTextAttempt("))
            assertFalse("会话所有者不得绕过路由直接入队", owner.hasCode("ArticleWafUnlockCoordinator.enqueue("))
        }
        val screenState = SourceGuard.read("ui/screens/ArticleScreenState.kt")
        assertFalse("文章页状态不得直订 WAF 协调器", screenState.hasCode("ArticleWafUnlockCoordinator"))
        assertFalse("文章页状态不得直读人机验证 Store", screenState.hasCode("WafHumanCaptchaHostStore"))
        assertFalse("禁止残留 Memory 后缀", screenState.hasCode("WafHumanCaptchaHostMemory"))
        val screen = SourceGuard.read("ui/screens/ArticleScreen.kt")
        val animatedBody = SourceGuard.read("ui/screens/ArticleScreenAnimatedBody.kt")
        assertFalse("文章画面不得直订 WAF 协调器", screen.hasCode("ArticleWafUnlockCoordinator"))
        assertFalse("正文动画层不得直订 WAF 协调器", animatedBody.hasCode("ArticleWafUnlockCoordinator"))
        assertFalse("文章画面不得 enqueue", screen.hasCode("enqueue("))
        assertFalse("正文动画层不得 enqueue", animatedBody.hasCode("enqueue("))
        assertTrue(session.hasCode("observeWafUnlockForOpenArticle"))
        assertTrue(session.hasCode("applyObservedWafUnlock"))
    }

    @Test
    fun humanCaptchaHost_isStore_notMemory() {
        assertTrue(SourceGuard.exists("data/article/WafHumanCaptchaHostStore.kt"))
        assertFalse(SourceGuard.exists("data/article/WafHumanCaptchaHostMemory.kt"))
        val store = SourceGuard.read("data/article/WafHumanCaptchaHostStore.kt")
        assertTrue(store.hasCode("object WafHumanCaptchaHostStore"))
    }

    @Test
    fun autocache_doesNotSeedKnownHumanCaptcha() {
        val autoCache = SourceGuard.read("data/article/autocache/ArticleContentAutoCache.kt")
        assertTrue(autoCache.hasCode("enqueueUnlockSeedIfSilentChallenge"))
        assertTrue(autoCache.hasCode("shouldEnqueueHostUnlockSeed"))
        assertTrue(autoCache.hasText("skip seed, host needs human captcha"))
    }

    @Test
    fun engine_stillRejectsChallengeHtml() {
        val engine = SourceGuard.read("data/article/ArticleContentEngine.kt")
        assertTrue(engine.hasCode("mergeAndPersistBrowserResolvedFullText"))
        assertTrue(engine.hasCode("isWafInterstitialDocument"))
        assertFalse(
            "真文页头 awswaf 不得再当插页拒写",
            engine.hasCode("looksLikeChallengeHtml"),
        )
        // 用户打开路径禁止 skip OkHttp：必须再探测才能拿到人机插页 HTML（否则弹窗空白）。
        // 自动缓存对已知人机 host 在 AutoCache 上游禁入队，不经 Engine bypass。
        assertFalse(
            "Engine 用户路径禁止再 skip OkHttp known captcha（会丢 interstitialHtml）",
            engine.hasText("skip OkHttp known captcha"),
        )
        assertFalse(
            "Engine 禁止再调 shouldBypassNetworkForKnownWafHost",
            engine.hasCode("ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost"),
        )
        assertFalse(
            "禁止 Engine 顶层再转发一份 bypass",
            engine.hasCode("internal fun shouldBypassNetworkForKnownWafHost"),
        )
        assertFalse(
            "未知人机类型禁止再 skip 探测",
            engine.hasCode("host known WAF-gated, skip OkHttp"),
        )
        val autoCache = SourceGuard.read("data/article/autocache/ArticleContentAutoCache.kt")
        assertTrue(
            "自动缓存仍须对已知人机 host skip OkHttp/seed",
            autoCache.hasText("skip OkHttp, WAF host pending unlock") ||
                autoCache.hasText("skip seed, host needs human captcha"),
        )
    }

    @Test
    fun registry_persistsHumanCaptchaHosts() {
        val registry = SourceGuard.read("data/article/WafChallengeHostRegistry.kt")
        assertTrue(registry.hasCode("fun markHumanCaptcha"))
        assertTrue(registry.hasCode("readHumanCaptchaHosts"))
        assertTrue(registry.hasCode("writeHumanCaptchaHosts"))
        assertTrue(registry.hasCode("WafHumanCaptchaHostStore.replaceAll"))
        val dataStore = SourceGuard.read("data/prefs/WafChallengeRegistryDataStore.kt")
        assertTrue(dataStore.hasText("human_captcha_hosts_json"))
    }
}
