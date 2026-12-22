package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.parser.ArticleBodyContentSelectors
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate

/**
 * WAF 解锁决策核：队列抢占、人机验证可见性、观察态、超时，以及浏览器轮询解释。
 * 协调器只执行；WebView 只采样/上屏；Engine 只落盘。禁止再写第二套判定。
 *
 * 两条门控，禁止混成一个布尔：
 * - 浏览器门控（[WafChallengeHostRegistry] entries）：这个精确 host 近 24h 被 WAF 拦过。
 * - 人机门控（同表 `human_captcha_hosts` + 热缓存 [WafHumanCaptchaHostStore]）：必须人手点；无 token 才 skip OkHttp。
 *
 * 用户打开一篇被拦截的文章（弹窗决策，只这一条）：
 * - 用户打开 + OkHttp/登记表认成 **人机验证（captcha）** → 立刻 UnifiedDialog。
 * - 用户打开 + 只是静默 JS challenge → 1dp WebView，不弹窗。
 * - 自动缓存种子 + 人机验证 → 失败，禁止弹窗盖首页。
 * 禁止用隐形 WebView 空转几十秒再给正文。验证页 HTML 用这次 405 的响应体，不让 WebView 再猜。
 *
 * 1. Engine/OkHttp：有可复用 token 就带着打。人机已确认才 skip 探测。
 *    只有浏览器门控、没有人机标记时禁止 skip——否则吃不到 `wafAction=captcha`。
 * 2. Coordinator：用户 + 人机 → 立刻 visible=true；把插页 HTML 交给 Host。
 * 3. WebView：可见通道等 overlay 进场到位才创建 Surface；先丢掉过期 aws-waf-token，再 load 插页 HTML。
 * 4. 轮询：还在验证页不得用过期 token 收口。点完并开始进正文后，有新 token 立刻交 Engine，不等 WebView 水合全文。
 *    落盘失败且仍停在验证页不得 Failed 拆窗。
 */
object ArticleWafUnlockPolicy {

    /**
     * 当前已显示正文的质量分（[ArticleContentQualityGate] 打分）达到这个值就算完整正文，
     * 不再为它动用浏览器通道（隐形 WebView、加载提示、失败 toast）；RSS 自带全文的源走这里。
     * 凑分方式不止一种：≥400 字、≥5 段再带一张图且命中标题的长摘要也能到 85 分，同样不再升级——已按产品确认接受。
     *
     * 升级判定**只认分数**，禁止再叠字数硬阈值或单独用 [ArticleContentQualityReport.rejectReason]
     * 强行 escalate（rejectReason 是合并/落盘质量门用语，不是浏览器通道开关）。
     */
    const val CurrentFullBodyMinScore = 80

    fun shouldEscalateToBrowserChannel(currentBlocks: List<ArticleBlock>, title: String?): Boolean {
        val quality = ArticleContentQualityGate.evaluate(currentBlocks, title)
        return quality.score < CurrentFullBodyMinScore
    }

    /** 达到 [CurrentFullBodyMinScore] 才算已经在看全文。短预览即使被标成全文，开篇也要继续补。 */
    fun isCompleteDisplayedBody(blocks: List<ArticleBlock>, title: String?): Boolean =
        ArticleContentQualityGate.evaluate(blocks, title).score >= CurrentFullBodyMinScore

    enum class VisibleCaptchaDecision {
        /** 静默 JS challenge，继续隐形 WebView。 */
        StayInvisible,
        /** 用户打开的文章：同窗 Unified 弹窗里解人机验证。 */
        ShowOverlay,
        /** 自动缓存种子解不了可见验证码，立刻失败，禁止弹窗盖住首页。 */
        FailSeed,
    }

    fun visibleCaptchaDecision(
        userInitiated: Boolean,
        humanCaptcha: Boolean,
    ): VisibleCaptchaDecision = when {
        !humanCaptcha -> VisibleCaptchaDecision.StayInvisible
        userInitiated -> VisibleCaptchaDecision.ShowOverlay
        else -> VisibleCaptchaDecision.FailSeed
    }

    /**
     * 查用户发起标记。link 为空（尚无 active 槽）必须当 false，
     * 禁止把 null 丢进 ConcurrentHashMap.get（会 NPE 闪退）。
     */
    fun userInitiatedFlag(link: String?, flags: Map<String, Boolean>): Boolean {
        val key = link ?: return false
        return flags[key] == true
    }

    /**
     * 用户打开的文章可以打断自动缓存种子占用的唯一 WebView 槽。
     * 禁止打断另一篇用户文章。
     */
    fun shouldPreemptActive(
        activeLink: String?,
        incomingLink: String,
        incomingUserInitiated: Boolean,
        activeUserInitiated: Boolean,
    ): Boolean {
        if (!incomingUserInitiated) return false
        val active = activeLink ?: return false
        if (active == incomingLink) return false
        return !activeUserInitiated
    }

    /**
     * 文章页订阅：精确 link 优先；若本篇还在排队，则露出同 host 正在跑的 Running（含倒计时）。
     * 不把别人的 Succeeded/Failed 别名过来，避免 tip 误报或 acknowledge 清错槽。
     */
    fun resolveObservedState(
        link: String,
        snapshot: Map<String, ArticleWafUnlockCoordinator.LinkState>,
        hostOf: (String) -> String?,
    ): ArticleWafUnlockCoordinator.LinkState? {
        val exact = snapshot[link]
        if (exact != null && exact.phase != ArticleWafUnlockCoordinator.Phase.Queued) {
            return exact
        }
        val host = hostOf(link) ?: return exact
        val sameHostRunning = snapshot.entries.firstOrNull { (other, state) ->
            other != link &&
                hostOf(other) == host &&
                state.phase == ArticleWafUnlockCoordinator.Phase.Running
        }?.value
        return sameHostRunning ?: exact
    }

    /**
     * 人机验证任务禁止先拿过期 token 走 OkHttp：那会 Failed toast 并把尚未升起的弹窗拆掉。
     * 静默 JS 才允许 token 预热。
     */
    fun shouldTryTokenBeforeWebView(
        hasToken: Boolean,
        humanCaptchaKnown: Boolean,
    ): Boolean = hasToken && !humanCaptchaKnown

    const val VisibleChallengeHtmlMaxChars = 64_000

    /**
     * 人机验证弹窗要上屏的插页 HTML：只用这次 OkHttp 已经认成 captcha 的响应体。
     * 真文 DOM 不得塞进弹窗。
     */
    fun interstitialHtmlForVisibleChallenge(
        humanCaptcha: Boolean,
        rawBody: String?,
    ): String? {
        if (!humanCaptcha) return null
        val body = rawBody?.takeIf { it.isNotBlank() } ?: return null
        if (ArticleBodyContentSelectors.htmlContainsBodyMarker(body) && body.length >= 2_000) {
            return null
        }
        return if (body.length <= VisibleChallengeHtmlMaxChars) body else body.take(VisibleChallengeHtmlMaxChars)
    }

    /**
     * 自动缓存不得给人机验证 host 再入队种子。
     * 种子解不了可见验证码，挂 WebView 只会在首页/文章页先闪一帧。
     */
    fun shouldEnqueueHostUnlockSeed(humanCaptchaKnown: Boolean): Boolean = !humanCaptchaKnown

    /**
     * Chromium WebView 是窗口级 Surface，不吃 Compose `graphicsLayer` alpha / scale。
     * 弹窗进场未到位时禁止上屏，也禁止创建 Surface，否则会先全屏闪白再看到验证弹窗。
     */
    const val VisibleWebViewRevealOverlayAlpha = 0.99f

    fun shouldPaintChallengeWebView(
        visible: Boolean,
        overlayHostAlpha: Float,
    ): Boolean = visible && overlayHostAlpha >= VisibleWebViewRevealOverlayAlpha

    /**
     * 静默 1dp：立刻建 WebView（Host 已裁在 1dp 盒内）。
     * 可见弹窗：等 overlay 进场到位再创建，禁止进场期就按视口铺一层 Chromium Surface。
     */
    fun shouldCreateChallengeWebView(
        visible: Boolean,
        overlayHostAlpha: Float,
    ): Boolean = !visible || shouldPaintChallengeWebView(visible, overlayHostAlpha)

    /**
     * 静默 JS：主文档已分类且有 token、不是人机验证页，即可交 Engine（不必等 1500 字探针）。
     * 人机验证：还停在验证页时，过期 token 不得收口。
     * 用户已点完并开始进正文（[leftChallengeDocument]）：有新 token 立刻交 Engine 拉全文，
     * 禁止在 WebView 里空等大页 hydration。
     */
    fun shouldCompleteFromBrowser(
        tokenImported: Boolean,
        articleHtmlReady: Boolean,
        stillHumanCaptcha: Boolean,
        documentClassified: Boolean,
        humanCaptchaKnown: Boolean = false,
        leftChallengeDocument: Boolean = false,
        textLength: Int = ArticleReadyTextLength,
    ): Boolean = when {
        stillHumanCaptcha && !leftChallengeDocument -> false
        articleHtmlReady && textLength >= ArticleReadyTextLength -> true
        tokenImported && leftChallengeDocument -> true
        !documentClassified -> false
        humanCaptchaKnown -> false
        tokenImported -> true
        else -> false
    }

    /** 主框架已加载，或已经采到正文，才允许用 token / DOM 做收口判定。 */
    fun isDocumentClassified(
        mainDocumentLoaded: Boolean,
        textLength: Int,
        snippet: String?,
        html: String?,
    ): Boolean {
        // 源站正文常因视频/长轮询迟迟不 onPageFinished；有正文就视为已分类。
        if (isBrowserResolvedArticleHtml(html) || textLength >= ArticleStableTextLength) return true
        if (!mainDocumentLoaded) return false
        if (textLength > 0) return true
        if (!snippet.isNullOrBlank() && snippet.trim().isNotEmpty()) return true
        if (!html.isNullOrBlank() && html.length >= 500) return true
        return false
    }

    /**
     * 还停在 WAF 插页（静默 JS / 人机验证），没有正文容器。
     * 真文页头常驻 challenge.js / gokuProps 不得当成插页。
     */
    fun isWafInterstitialDocument(html: String?): Boolean {
        if (html.isNullOrBlank()) return false
        if (ArticleBodyContentSelectors.htmlContainsBodyMarker(html)) return false
        return WafChallengeDetector.looksLikeChallengeHtml(html)
    }

    /**
     * 网络响应是否仍是 WAF 拦截。响应头 captcha/challenge 一律算。
     * 200 且已有正文容器：即使 HTML 里有 awswaf 脚本也算过关。
     */
    fun isNetworkChallengeResponse(
        statusCode: Int?,
        wafActionHeader: String?,
        rawBody: String?,
    ): Boolean {
        if (WafChallengeDetector.isChallengeWafActionHeader(wafActionHeader)) return true
        if (ArticleBodyContentSelectors.htmlContainsBodyMarker(rawBody.orEmpty())) return false
        return WafChallengeDetector.isChallengeResponse(statusCode, wafActionHeader, rawBody)
    }

    /**
     * 人机验证弹窗还在时，DOM/token 落盘失败不得标 Failed，否则 toast 反爬并把弹窗拆掉。
     * 非 HTML / 诊断壳失败不得 keepVisible 空转。
     */
    fun shouldKeepVisibleChallengeAfterPersistMiss(
        persistOk: Boolean,
        humanCaptchaKnown: Boolean,
        nonHtmlOrDiagnosticFailure: Boolean = false,
    ): Boolean = !persistOk && humanCaptchaKnown && !nonHtmlOrDiagnosticFailure

    fun isDeadlineExpired(
        nowUptimeMs: Long,
        deadlineUptimeMs: Long?,
        phase: ArticleWafUnlockCoordinator.Phase,
    ): Boolean =
        phase == ArticleWafUnlockCoordinator.Phase.Running &&
            deadlineUptimeMs != null &&
            nowUptimeMs >= deadlineUptimeMs

    /** 正文文本量达到该长度即认为渐进渲染已填充完毕，可直接取整份 DOM。 */
    const val ArticleReadyTextLength = 1_500

    /** 短文章兜底：文本量达到该长度且连续两轮不再增长，视为 hydration 已稳定。 */
    const val ArticleStableTextLength = 400

    const val POLL_INTERVAL_MS = 900L
    const val WEBVIEW_ATTACH_WAIT_MS = 8_000L

    const val DOCUMENT_HTML_SCRIPT =
        "(function(){var parts=[];function absorb(root){if(!root||!root.querySelectorAll)return;var nodes=root.querySelectorAll('*');for(var i=0;i<nodes.length;i++){var sr=nodes[i].shadowRoot;if(sr){parts.push(sr.innerHTML);absorb(sr);}if(nodes[i].tagName==='IFRAME'){try{var doc=nodes[i].contentDocument;if(doc&&doc.body)parts.push(doc.body.innerHTML);}catch(e){}}}}absorb(document);var html=document.documentElement?document.documentElement.outerHTML:'';if(!parts.length)return html;var extra='<div>'+parts.join('')+'</div>';var end=html.lastIndexOf('</body>');return end<0?html+extra:html.slice(0,end)+extra+html.slice(end);})()"

    const val CAPTCHA_SNIPPET_SCRIPT =
        "(function(){var t=document.title||'';var b=document.body?(document.body.innerHTML||'').slice(0,1200):'';" +
            "var w=document.querySelector('iframe[src*=\"challenges.cloudflare.com\"],input[name=\"cf-turnstile-response\"],.cf-turnstile')" +
            "?'\\n${WafChallengeDetector.CLOUDFLARE_TURNSTILE_MARKER}':'';" +
            "var c=document.querySelector('iframe[src*=\"${WafChallengeDetector.DATADOME_CHALLENGE_HOST}/captcha\"]')" +
            "?'\\n${WafChallengeDetector.HUMAN_CAPTCHA_WIDGET_MARKER}':'';return t+'\\n'+b+w+c;})()"

    /**
     * Cloudflare 托管质询多数几秒内静默通过；Turnstile 控件持续停在页面超过这段时间，说明要人手点，升可见弹窗。
     * 页面已有正文时不算：评论区、登录框、订阅框里也会嵌 Turnstile。
     */
    const val CloudflareAutoSolveGraceMs = 6_000L

    val ARTICLE_TEXT_LENGTH_SCRIPT: String = ArticleBodyContentSelectors.textLengthProbeScript()

    fun isBrowserResolvedArticleHtml(html: String?): Boolean {
        if (html.isNullOrBlank() || html.length < 2_000) return false
        if (isWafInterstitialDocument(html)) return false
        if (isClientRenderDiagnosticShell(html)) return false
        return ArticleBodyContentSelectors.htmlContainsBodyMarker(html)
    }

    /**
     * 资讯链接本身就是 PDF/音视频等非 HTML 资源：OkHttp 不得当网页正文抓取（禁止 body.string 吃二进制）。
     * PDF 走应用内阅读面；其它非 HTML 仍可交浏览器通道 escalate。
     */
    fun isDirectNonHtmlArticleUrl(url: String): Boolean {
        val path = url.lowercase().substringBefore('?').substringBefore('#')
        return path.endsWith(".pdf") || path.endsWith(".mp4") || path.endsWith(".mp3") ||
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
            path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".zip") ||
            path.endsWith(".doc") || path.endsWith(".docx") || path.endsWith(".xls") ||
            path.endsWith(".xlsx") || path.endsWith(".ppt") || path.endsWith(".pptx")
    }

    /** 链接路径指向 PDF（忽略 query/fragment）。 */
    fun isPdfArticleUrl(url: String): Boolean {
        val path = url.lowercase().substringBefore('?').substringBefore('#')
        return path.endsWith(".pdf")
    }

    /** Content-Type 标明非 HTML 文档时同 [isDirectNonHtmlArticleUrl]。 */
    fun isNonHtmlContentType(contentType: String?): Boolean {
        val mime = contentType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (mime.isEmpty()) return false
        if (mime == "text/html" || mime == "application/xhtml+xml" || mime.startsWith("text/")) return false
        return mime == "application/pdf" || mime.startsWith("image/") || mime.startsWith("audio/") ||
            mime.startsWith("video/") || mime == "application/octet-stream" ||
            mime == "application/msword" || mime.startsWith("application/vnd.")
    }

    fun isPdfContentType(contentType: String?): Boolean {
        val mime = contentType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        return mime == "application/pdf"
    }

    /**
     * 主框资源非 HTML（PDF 等）：禁止继续 DOM/`keepVisible` 空转。
     * [mimeType] 优先；URL 后缀仅辅助。
     */
    fun shouldEndVisibleChallengeForNonHtml(
        mimeType: String?,
        mainResourceUrl: String?,
    ): Boolean {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (mime == "text/html" || mime == "application/xhtml+xml" || mime.startsWith("text/")) return false
        if (isNonHtmlContentType(mime)) return true
        return isDirectNonHtmlArticleUrl(mainResourceUrl.orEmpty())
    }

    /** Cloudflare 源站错误页（520 等）不是正文，不能写进文章。 */
    fun isOriginErrorDocument(html: String?): Boolean {
        if (html.isNullOrBlank()) return false
        val lower = html.lowercase()
        if (!lower.contains("cloudflare")) return false
        return lower.contains("error code 52") ||
            lower.contains("web server is returning an unknown error") ||
            lower.contains("unknown connection issue between cloudflare")
    }

    /**
     * 浏览器渲染出的应用诊断壳（BootError / wasm 下载失败等）：不得当正文 ready，也不得成功落盘。
     */
    fun isClientRenderDiagnosticShell(html: String?): Boolean {
        if (html.isNullOrBlank()) return false
        val lower = html.lowercase()
        // 硬标记：产品壳/内核错误页，即使外包营销正文也不得当文章落盘（unkernel BootError）。
        val hardMarkers = listOf(
            "booterror",
            "boot error",
            "unkernel-up.wasm",
            "the kernel could not be downloaded",
            "copy diagnostics",
            "chunkloaderror",
            "diagnostics stage",
        )
        if (hardMarkers.any { it in lower }) return true
        val softMarkers = listOf(
            "wasm.gz failed",
            "failed to download",
            "download failed",
            "application error:",
        )
        if (softMarkers.none { it in lower }) return false
        // 软标记：有可读正文结构时不当诊断壳（评论区偶发错误文案）
        if (ArticleBodyContentSelectors.htmlContainsBodyMarker(html) &&
            html.length >= 4_000
        ) {
            return false
        }
        return true
    }

    fun isArticleTextReady(textLength: Int, previousTextLength: Int): Boolean = when {
        textLength >= ArticleReadyTextLength -> true
        textLength >= ArticleStableTextLength && textLength == previousTextLength -> true
        else -> false
    }

    fun shouldSampleDocumentHtml(
        tokenImported: Boolean,
        snippet: String?,
        textLength: Int,
        previousTextLength: Int,
    ): Boolean {
        val stillCaptcha = WafChallengeDetector.looksLikeHumanCaptcha(snippet)
        return (tokenImported && !stillCaptcha) ||
            isArticleTextReady(textLength, previousTextLength)
    }

    data class PollRoundInput(
        val articleUrl: String,
        val textLength: Int,
        val snippet: String?,
        val html: String?,
        val tokenImported: Boolean,
        val alreadyRequestedVisible: Boolean,
        val mainDocumentLoaded: Boolean = false,
        val leftChallengeDocument: Boolean = false,
        /** 本次 WebView 任务已轮询的时长，用于判断 Cloudflare Turnstile 是否静默通不过。 */
        val elapsedMs: Long = 0L,
        val mainResourceMimeType: String? = null,
        val mainResourceUrl: String? = null,
        /** 用户打开的文章：Turnstile 不经静默宽限，尽快升可见弹窗，减少 1dp→弹窗重挂丢进度。 */
        val userInitiated: Boolean = false,
    )

    data class PollRoundResult(
        val complete: Boolean,
        val htmlToDeliver: String,
        val requestVisible: Boolean,
        val nextPreviousTextLength: Int,
        val tokenImportedForComplete: Boolean,
        /** 诊断壳 / 非 HTML：调用方须走失败路径，禁止当正文 persist。 */
        val failAsClientRender: Boolean = false,
        /** 非 HTML：结束可见 keepVisible 空转。 */
        val endForNonHtml: Boolean = false,
    )

    suspend fun interpretPollRound(input: PollRoundInput): PollRoundResult {
        if (shouldEndVisibleChallengeForNonHtml(input.mainResourceMimeType, input.mainResourceUrl)) {
            return PollRoundResult(
                complete = false,
                htmlToDeliver = "",
                requestVisible = false,
                nextPreviousTextLength = input.textLength,
                tokenImportedForComplete = false,
                endForNonHtml = true,
            )
        }
        if (isClientRenderDiagnosticShell(input.html) || isClientRenderDiagnosticShell(input.snippet)) {
            return PollRoundResult(
                complete = false,
                htmlToDeliver = "",
                requestVisible = false,
                nextPreviousTextLength = input.textLength,
                tokenImportedForComplete = false,
                failAsClientRender = true,
            )
        }
        val stillCaptcha = if (input.leftChallengeDocument) {
            false
        } else {
            val turnstile = WafChallengeDetector.looksLikeCloudflareTurnstile(input.snippet) &&
                input.textLength < ArticleStableTextLength
            val turnstilePastGrace = turnstile &&
                (input.userInitiated || input.elapsedMs >= CloudflareAutoSolveGraceMs)
            WafChallengeDetector.looksLikeHumanCaptcha(input.snippet) ||
                WafChallengeDetector.looksLikeHumanCaptcha(input.html) ||
                turnstilePastGrace
        }
        val requestVisible = stillCaptcha && !input.alreadyRequestedVisible
        if (stillCaptcha) {
            WafChallengeHostRegistry.markHumanCaptcha(input.articleUrl)
        }
        val articleReady = isBrowserResolvedArticleHtml(input.html)
        val documentClassified = isDocumentClassified(
            mainDocumentLoaded = input.mainDocumentLoaded,
            textLength = input.textLength,
            snippet = input.snippet,
            html = input.html,
        )
        val humanCaptchaKnown = WafHumanCaptchaHostStore.isMarked(input.articleUrl) || stillCaptcha
        val complete = shouldCompleteFromBrowser(
            tokenImported = input.tokenImported,
            articleHtmlReady = articleReady,
            stillHumanCaptcha = stillCaptcha,
            documentClassified = documentClassified,
            humanCaptchaKnown = humanCaptchaKnown,
            leftChallengeDocument = input.leftChallengeDocument,
            textLength = input.textLength,
        )
        if (complete && input.tokenImported) {
            WafChallengeHostRegistry.markBrowserResolutionRequired(input.articleUrl)
        }
        return PollRoundResult(
            complete = complete,
            htmlToDeliver = if (complete) input.html.orEmpty() else "",
            requestVisible = requestVisible,
            nextPreviousTextLength = input.textLength,
            tokenImportedForComplete = complete && input.tokenImported,
        )
    }
}
