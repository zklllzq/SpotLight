package com.xmankevin.lightspot.data.article

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import java.net.URI
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

/**
 * 进程级 WAF 解锁队列：WebView 挂在 MainActivity 同窗隐形层，不依赖当前文章页存活。
 *
 * - 用户打开文章 → [enqueue]（可抢占自动缓存种子的唯一 WebView 槽）
 * - 用户打开的文章是客户端渲染空壳 → [enqueueClientRender]（同一条 WebView 通道，只渲染不解锁：
 *   超时更短、不拿 token、不拉同站、不进自动缓存；失败按 link 冷却，见 [ClientRenderFailureCache]）
 * - 自动缓存 → [enqueueHostUnlockSeed]（同 host 一条；人机验证直接失败，禁止弹窗盖首页）
 * - 同精确 host 串行；有可复用 token 时优先 OkHttp
 * - 文章会话 VM 订阅 [observe]，离页不取消（tip A：回页续显）；Screen 不得直订
 * - 人机验证由 Host 用同窗 Unified 弹窗展示，落盘只走 [ArticleContentEngine]
 */
object ArticleWafUnlockCoordinator {
    private val rt get() = ArticleWafUnlockGraph.require()
    private const val TAG = "ArticleWafUnlock"

    enum class Phase {
        Queued,
        Running,
        Succeeded,
        Failed,
    }

    /** 这条任务为什么要拉起浏览器通道；决定超时、失败文案，以及要不要走 token / 同站预热。 */
    enum class Reason(val resolveTimeoutMs: Long) {
        Waf(ArticleWafResolveTimeoutMs),
        ClientRender(ArticleClientRenderResolveTimeoutMs),
    }

    data class LinkState(
        val phase: Phase,
        /** [Phase.Running] 且走 WebView 时与 [Reason.resolveTimeoutMs] 同源的截止 uptime。 */
        val deadlineUptimeMs: Long? = null,
        /** 只在 [publishLocked] 统一补上；协调器内部各处构造状态不必逐个带。 */
        val reason: Reason = Reason.Waf,
    ) {
        val inProgress: Boolean get() = phase == Phase.Queued || phase == Phase.Running
    }

    private data class Job(
        val link: String,
        val title: String,
    )

    private val mutex = Mutex()
    private val queue = ArrayDeque<Job>()
    private val states = linkedMapOf<String, LinkState>()
    private val titles = ConcurrentHashMap<String, String>()
    private val userInitiated = ConcurrentHashMap<String, Boolean>()
    private val reasons = ConcurrentHashMap<String, Reason>()
    private var activeLink: String? = null
    private var pumping = false

    private val _snapshot = MutableStateFlow<Map<String, LinkState>>(emptyMap())
    val snapshot: StateFlow<Map<String, LinkState>> = _snapshot.asStateFlow()

    private val _activeChallengeUrl = MutableStateFlow<String?>(null)
    /** MainActivity 同窗层当前应挂载的 WebView URL。 */
    val activeChallengeUrl: StateFlow<String?> = _activeChallengeUrl.asStateFlow()

    private val _activeResolveTimeoutMs = MutableStateFlow(ArticleWafResolveTimeoutMs)
    /** 当前挂载 WebView 的任务总预算；Host 用它驱动轮询超时，先于 [activeChallengeUrl] 更新。 */
    val activeResolveTimeoutMs: StateFlow<Long> = _activeResolveTimeoutMs.asStateFlow()

    private val _presentingPage = MutableStateFlow(false)
    /**
     * 浏览器页已经打开，但抽不出可当文章读的段落。
     * 这时把这一页留在正文区，不再收成标签文字，也不把源站错误页留在屏幕上。
     */
    val presentingPage: StateFlow<Boolean> = _presentingPage.asStateFlow()

    private val _visibleHumanChallenge = MutableStateFlow(false)
    /** 仅用户任务且探测到人机验证时为 true；自动缓存种子不得置真。 */
    val visibleHumanChallenge: StateFlow<Boolean> = _visibleHumanChallenge.asStateFlow()

    private val _visibleChallengeHtml = MutableStateFlow<String?>(null)
    /** OkHttp 已经认成 captcha 的插页 HTML；弹窗 WebView 直接上屏，禁止再猜。 */
    val visibleChallengeHtml: StateFlow<String?> = _visibleChallengeHtml.asStateFlow()

    private val interstitialHtmlByLink = ConcurrentHashMap<String, String>()

    fun observe(link: String): Flow<LinkState?> =
        _snapshot.map { snap ->
            ArticleWafUnlockPolicy.resolveObservedState(link, snap, ::hostOf)
        }.distinctUntilChanged()

    /** 当前挂载的 WebView 是否用户打开文章触发（供 ChallengeWebView 跳过 Turnstile 静默宽限）。 */
    fun isActiveUserInitiated(): Boolean =
        ArticleWafUnlockPolicy.userInitiatedFlag(activeLink, userInitiated)

    fun enqueue(
        link: String,
        title: String,
        visibleCaptcha: Boolean = false,
        interstitialHtml: String? = null,
    ) = enqueueUserJob(link, title, Reason.Waf, visibleCaptcha, interstitialHtml)

    /**
     * 用户打开的文章是客户端渲染空壳：交同窗隐形 WebView 渲染出正文再落盘。
     * 同一篇近期渲染失败过则不再拉起（用户点「重新加载」会解除冷却）。
     */
    fun enqueueClientRender(link: String, title: String, onAccepted: () -> Unit) {
        val normalized = link.trim()
        if (normalized.isEmpty()) return
        if (ClientRenderFailureCache.isCoolingDown(normalized)) {
            Log.d(TAG, "enqueueClientRender skip cooldown host=${hostOf(normalized)}")
            return
        }
        onAccepted()
        enqueueUserJob(normalized, title, Reason.ClientRender, visibleCaptcha = false, interstitialHtml = null)
    }

    private fun enqueueUserJob(
        link: String,
        title: String,
        reason: Reason,
        visibleCaptcha: Boolean,
        interstitialHtml: String?,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.enqueue") {
        val normalized = link.trim()
        if (normalized.isEmpty()) return
        rt.appScope.launch(Dispatchers.Default) {
            var shouldPump = false
            mutex.withLock {
                when (states[normalized]?.phase) {
                    Phase.Succeeded -> {
                        Log.d(TAG, "enqueue skip phase=Succeeded link=$normalized")
                        return@withLock
                    }
                    Phase.Queued, Phase.Running -> {
                        if (states[normalized]?.phase == Phase.Queued) reasons[normalized] = reason
                        if (visibleCaptcha) WafHumanCaptchaHostStore.mark(normalized)
                        rememberInterstitialHtml(normalized, interstitialHtml)
                        promoteUserLocked(normalized, title)
                        shouldPump = true
                        return@withLock
                    }
                    Phase.Failed, null -> Unit
                }
                titles[normalized] = title
                userInitiated[normalized] = true
                reasons[normalized] = reason
                if (visibleCaptcha) WafHumanCaptchaHostStore.mark(normalized)
                rememberInterstitialHtml(normalized, interstitialHtml)
                states[normalized] = LinkState(Phase.Queued)
                moveJobToFrontLocked(normalized, title)
                if (ArticleWafUnlockPolicy.shouldPreemptActive(
                        activeLink = activeLink,
                        incomingLink = normalized,
                        incomingUserInitiated = true,
                        activeUserInitiated = ArticleWafUnlockPolicy.userInitiatedFlag(activeLink, userInitiated),
                    )
                ) {
                    preemptActiveSeedLocked()
                }
                publishLocked()
                shouldPump = true
                Log.i(TAG, "enqueued user host=${hostOf(normalized)} queue=${queue.size}")
            }
            if (shouldPump) pump()
        }
    }

    /**
     * 自动缓存：已知 WAF host 且尚无 token 时，同 host 只入队一条种子解锁，避免每篇都打 202。
     */
    fun enqueueHostUnlockSeed(link: String, title: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.enqueueHostUnlockSeed") {
        val normalized = link.trim()
        if (normalized.isEmpty()) return
        val host = hostOf(normalized) ?: return
        if (!ArticleWafUnlockPolicy.shouldEnqueueHostUnlockSeed(
                WafHumanCaptchaHostStore.isMarked(normalized),
            )
        ) {
            Log.d(TAG, "enqueueHostUnlockSeed skip known human captcha host=$host")
            return
        }
        rt.appScope.launch(Dispatchers.Default) {
            var shouldPump = false
            mutex.withLock {
                if (isHostUnlockInFlightLocked(host)) {
                    Log.d(TAG, "enqueueHostUnlockSeed skip host=$host already in flight")
                    return@withLock
                }
                when (states[normalized]?.phase) {
                    Phase.Queued, Phase.Running, Phase.Succeeded -> {
                        Log.d(TAG, "enqueueHostUnlockSeed skip phase=${states[normalized]?.phase} link=$normalized")
                        return@withLock
                    }
                    Phase.Failed, null -> Unit
                }
                titles[normalized] = title
                userInitiated[normalized] = false
                reasons[normalized] = Reason.Waf
                states[normalized] = LinkState(Phase.Queued)
                queue.addLast(Job(normalized, title))
                publishLocked()
                shouldPump = true
                Log.i(TAG, "enqueued host seed host=$host queue=${queue.size}")
            }
            if (shouldPump) pump()
        }
    }

    private fun isHostUnlockInFlightLocked(host: String): Boolean {
        if (activeLink?.let { hostOf(it) == host } == true) return true
        return states.any { (link, state) ->
            hostOf(link) == host && (state.phase == Phase.Queued || state.phase == Phase.Running)
        }
    }

    /** 文章页已消费终态后清除，避免 tip 常驻。 */
    fun acknowledge(link: String) {
        rt.appScope.launch(Dispatchers.Default) {
            mutex.withLock {
                val phase = states[link]?.phase ?: return@withLock
                if (phase == Phase.Succeeded || phase == Phase.Failed) {
                    states.remove(link)
                    titles.remove(link)
                    userInitiated.remove(link)
                    reasons.remove(link)
                    interstitialHtmlByLink.remove(link)
                    publishLocked()
                }
            }
        }
    }

    fun onWebViewResolved(articleUrl: String, html: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.onWebViewResolved") {
        rt.appScope.launch(Dispatchers.IO) {
            val link = mutex.withLock { activeLink }
            if (link == null || link != articleUrl) {
                Log.w(TAG, "onWebViewResolved ignored active=$link url=$articleUrl")
                return@launch
            }
            val title = titles[link].orEmpty()
            val ok = persistBrowserHtml(link, title, html)
            val humanKnown = WafHumanCaptchaHostStore.isMarked(link) ||
                _visibleHumanChallenge.value
            val diagnosticOrNonArticle = ArticleWafUnlockPolicy.isClientRenderDiagnosticShell(html)
            val originError = ArticleWafUnlockPolicy.isOriginErrorDocument(html)
            val keepVisible = ArticleWafUnlockPolicy.shouldKeepVisibleChallengeAfterPersistMiss(
                persistOk = ok,
                humanCaptchaKnown = humanKnown,
                nonHtmlOrDiagnosticFailure = diagnosticOrNonArticle,
            )
            val renderedPage = !ok && !originError && !diagnosticOrNonArticle &&
                !ArticleWafUnlockPolicy.isWafInterstitialDocument(html) &&
                html.isNotBlank()
            mutex.withLock {
                if (activeLink != articleUrl) return@withLock
                val presentPage = renderedPage &&
                    ArticleWafUnlockPolicy.userInitiatedFlag(activeLink, userInitiated)
                if (ok) {
                    states[link] = LinkState(Phase.Succeeded)
                    _presentingPage.value = false
                    clearActiveLocked()
                } else if (presentPage) {
                    Log.i(TAG, "present rendered page host=${hostOf(link)}")
                    states[link] = LinkState(Phase.Succeeded)
                    _presentingPage.value = true
                } else if (keepVisible) {
                    Log.w(TAG, "persist miss keep visible captcha host=${hostOf(link)}")
                } else {
                    states[link] = LinkState(Phase.Failed)
                    noteClientRenderFailureLocked(link)
                    _presentingPage.value = false
                    clearActiveLocked()
                }
                publishLocked()
            }
            if (ok && reasonOf(link) == Reason.Waf) {
                drainSameHostWithToken(link)
                scheduleSameHostAutoCache(link)
            }
            if (!keepVisible) pump()
        }
    }

    fun onWebViewFailed(articleUrl: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.onWebViewFailed") {
        rt.appScope.launch(Dispatchers.Default) {
            mutex.withLock {
                if (activeLink != articleUrl) return@withLock
                states[articleUrl] = LinkState(Phase.Failed)
                noteClientRenderFailureLocked(articleUrl)
                clearActiveLocked()
                publishLocked()
            }
            pump()
        }
    }

    /**
     * 可见验证弹窗关闭：先收 Cookie 再走 Engine。
     * 有 token 则当解锁成功，禁止再标 Failed 误报「源站反爬拦截」。
     */
    fun onVisibleChallengeClosed(articleUrl: String, webViewCookieHeader: String?): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.onVisibleChallengeClosed") {
        rt.appScope.launch(Dispatchers.IO) {
            val link = mutex.withLock { activeLink }
            if (link == null || link != articleUrl) return@launch
            val title = titles[link].orEmpty()
            val imported = WafTokenCookieStore.importFromWebView(articleUrl, webViewCookieHeader)
            val hasToken = imported || WafTokenCookieStore.cookieHeaderFor(articleUrl) != null
            if (!hasToken) {
                // 用户未完成验证就关弹窗：静默收口，禁止 Failed →「反爬」toast。
                mutex.withLock {
                    if (activeLink != articleUrl) return@withLock
                    states.remove(articleUrl)
                    titles.remove(articleUrl)
                    userInitiated.remove(articleUrl)
                    reasons.remove(articleUrl)
                    interstitialHtmlByLink.remove(articleUrl)
                    clearActiveLocked()
                    publishLocked()
                }
                pump()
                return@launch
            }
            val ok = persistViaEngineOkHttp(link, title)
            mutex.withLock {
                if (activeLink != articleUrl) return@withLock
                states[articleUrl] = LinkState(if (ok) Phase.Succeeded else Phase.Failed)
                clearActiveLocked()
                publishLocked()
            }
            if (ok) {
                drainSameHostWithToken(link)
                scheduleSameHostAutoCache(link)
            }
            pump()
        }
    }

    /**
     * 1dp 通道探到人机验证：用户任务升同窗弹窗；种子立刻失败，不盖首页。
     * 人机已确认，决策只有 ShowOverlay / FailSeed。
     */
    fun requestVisibleHumanChallenge(articleUrl: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleWafUnlockCoordinator.requestVisibleHumanChallenge") {
        rt.appScope.launch(Dispatchers.Default) {
            WafChallengeHostRegistry.markHumanCaptcha(articleUrl)
            var shouldPump = false
            mutex.withLock {
                if (activeLink != articleUrl) return@withLock
                val decision = ArticleWafUnlockPolicy.visibleCaptchaDecision(
                    userInitiated = ArticleWafUnlockPolicy.userInitiatedFlag(articleUrl, userInitiated),
                    humanCaptcha = true,
                )
                if (decision == ArticleWafUnlockPolicy.VisibleCaptchaDecision.ShowOverlay) {
                    val rebudgeted = switchToHumanChallengeBudgetLocked(articleUrl)
                    _visibleHumanChallenge.value = true
                    _visibleChallengeHtml.value = interstitialHtmlByLink[articleUrl]
                    if (rebudgeted) publishLocked()
                    Log.i(TAG, "visible captcha host=${hostOf(articleUrl)} rebudgeted=$rebudgeted")
                } else {
                    Log.w(TAG, "seed human captcha fail host=${hostOf(articleUrl)}")
                    states[articleUrl] = LinkState(Phase.Failed)
                    clearActiveLocked()
                    publishLocked()
                    shouldPump = true
                }
            }
            if (shouldPump) pump()
        }
    }

    private suspend fun pump() {
        mutex.withLock {
            if (pumping) return
            pumping = true
        }
        try {
            while (true) {
                val job = mutex.withLock {
                    if (activeLink != null) return@withLock null
                    while (queue.isNotEmpty()) {
                        val candidate = queue.removeFirst()
                        val phase = states[candidate.link]?.phase
                        if (phase == Phase.Succeeded || phase == Phase.Running) continue
                        states[candidate.link] = LinkState(Phase.Running, deadlineUptimeMs = null)
                        activeLink = candidate.link
                        publishLocked()
                        return@withLock candidate
                    }
                    null
                } ?: break

                val humanKnown = WafHumanCaptchaHostStore.isMarked(job.link)
                val hasToken = WafTokenCookieStore.cookieHeaderFor(job.link) != null
                if (
                    reasonOf(job.link) == Reason.Waf &&
                    ArticleWafUnlockPolicy.shouldTryTokenBeforeWebView(
                        hasToken = hasToken,
                        humanCaptchaKnown = humanKnown,
                    ) && persistViaEngineOkHttp(job.link, job.title)
                ) {
                    mutex.withLock {
                        states[job.link] = LinkState(Phase.Succeeded)
                        if (activeLink == job.link) clearActiveLocked()
                        publishLocked()
                    }
                    drainSameHostWithToken(job.link)
                    scheduleSameHostAutoCache(job.link)
                    continue
                }

                val attached = mutex.withLock {
                    if (activeLink != job.link) return@withLock false
                    val user = ArticleWafUnlockPolicy.userInitiatedFlag(job.link, userInitiated)
                    val decision = ArticleWafUnlockPolicy.visibleCaptchaDecision(
                        userInitiated = user,
                        humanCaptcha = humanKnown,
                    )
                    if (decision == ArticleWafUnlockPolicy.VisibleCaptchaDecision.FailSeed) {
                        Log.w(TAG, "seed skip webview known captcha host=${hostOf(job.link)}")
                        states[job.link] = LinkState(Phase.Failed)
                        clearActiveLocked()
                        publishLocked()
                        return@withLock false
                    }
                    val startVisible =
                        decision == ArticleWafUnlockPolicy.VisibleCaptchaDecision.ShowOverlay
                    // 一开始就要人手验证：按验证任务给预算，渲染任务的 30 秒不够人做完。
                    if (startVisible) reasons[job.link] = Reason.Waf
                    val resolveTimeoutMs = reasonOf(job.link).resolveTimeoutMs
                    states[job.link] = LinkState(
                        Phase.Running,
                        deadlineUptimeMs = SystemClock.uptimeMillis() + resolveTimeoutMs,
                    )
                    _activeResolveTimeoutMs.value = resolveTimeoutMs
                    if (startVisible) {
                        _visibleHumanChallenge.value = true
                        _visibleChallengeHtml.value = interstitialHtmlByLink[job.link]
                    }
                    _activeChallengeUrl.value = job.link
                    publishLocked()
                    Log.i(
                        TAG,
                        "webview active host=${hostOf(job.link)} user=$user visible=$startVisible",
                    )
                    true
                }
                if (!attached) continue
                scheduleWatchdog(job.link)
                // WebView 回调会再调 pump；此处退出循环等回调。
                break
            }
        } finally {
            mutex.withLock { pumping = false }
        }
    }

    /** 正文关闭或换篇：收起不属于 [keepLink] 的原网页，清掉那篇的完成记录（下次打开重新渲染），队列继续。 */
    fun dismissPresentedPage(keepLink: String?) {
        if (!_presentingPage.value) return
        rt.appScope.launch(rt.queueDispatcher) {
            val dismissed = mutex.withLock {
                if (!_presentingPage.value || activeLink == keepLink) return@withLock false
                activeLink?.let { link ->
                    if (states[link]?.phase == Phase.Succeeded) {
                        states.remove(link)
                    }
                }
                clearActiveLocked()
                publishLocked()
                true
            }
            if (dismissed) pump()
        }
    }

    private fun clearActiveLocked() {
        activeLink?.let { interstitialHtmlByLink.remove(it) }
        activeLink = null
        _activeChallengeUrl.value = null
        _presentingPage.value = false
        _visibleHumanChallenge.value = false
        _visibleChallengeHtml.value = null
    }

    private fun promoteUserLocked(link: String, title: String) {
        titles[link] = title
        userInitiated[link] = true
        if (states[link]?.phase == Phase.Queued) {
            moveJobToFrontLocked(link, title)
        }
        if (ArticleWafUnlockPolicy.shouldPreemptActive(
                activeLink = activeLink,
                incomingLink = link,
                incomingUserInitiated = true,
                activeUserInitiated = ArticleWafUnlockPolicy.userInitiatedFlag(activeLink, userInitiated),
            )
        ) {
            preemptActiveSeedLocked()
        }
        publishLocked()
        Log.i(TAG, "promoted user host=${hostOf(link)} phase=${states[link]?.phase}")
    }

    private fun rememberInterstitialHtml(link: String, html: String?) {
        if (!html.isNullOrBlank()) {
            interstitialHtmlByLink[link] = html
        }
    }

    private fun moveJobToFrontLocked(link: String, title: String) {
        val rest = ArrayDeque<Job>()
        while (queue.isNotEmpty()) {
            val job = queue.removeFirst()
            if (job.link != link) rest.addLast(job)
        }
        queue.addFirst(Job(link, title))
        queue.addAll(rest)
    }

    private fun preemptActiveSeedLocked() {
        val active = activeLink ?: return
        val title = titles[active].orEmpty()
        states[active] = LinkState(Phase.Queued)
        queue.addLast(Job(active, title))
        Log.i(TAG, "preempted seed host=${hostOf(active)}")
        clearActiveLocked()
    }

    private fun scheduleWatchdog(link: String) {
        rt.appScope.launch {
            delay(reasonOf(link).resolveTimeoutMs + WATCHDOG_SLACK_MS)
            var timedOut = false
            mutex.withLock {
                val state = states[link] ?: return@withLock
                if (activeLink != link) return@withLock
                if (!ArticleWafUnlockPolicy.isDeadlineExpired(
                        nowUptimeMs = SystemClock.uptimeMillis(),
                        deadlineUptimeMs = state.deadlineUptimeMs,
                        phase = state.phase,
                    )
                ) {
                    return@withLock
                }
                Log.w(TAG, "watchdog timeout host=${hostOf(link)}")
                states[link] = LinkState(Phase.Failed)
                noteClientRenderFailureLocked(link)
                clearActiveLocked()
                publishLocked()
                timedOut = true
            }
            if (timedOut) pump()
        }
    }

    private fun publishLocked() {
        _snapshot.value = states.mapValues { (link, state) -> state.copy(reason = reasonOf(link)) }
    }

    private fun reasonOf(link: String): Reason = reasons[link] ?: Reason.Waf

    /**
     * 渲染任务半路撞上人机验证：改按验证任务算，截止时间与预算从现在起重给（弹窗里的 WebView 是新实例，按新预算轮询），
     * 失败文案与冷却也跟着按验证处理。原看门狗到点会看到截止未到而放过。
     */
    private fun switchToHumanChallengeBudgetLocked(link: String): Boolean {
        if (reasonOf(link) == Reason.Waf) return false
        reasons[link] = Reason.Waf
        val resolveTimeoutMs = Reason.Waf.resolveTimeoutMs
        states[link] = LinkState(Phase.Running, deadlineUptimeMs = SystemClock.uptimeMillis() + resolveTimeoutMs)
        _activeResolveTimeoutMs.value = resolveTimeoutMs
        scheduleWatchdog(link)
        return true
    }

    /** 客户端渲染任务没出正文：记 link 冷却，下次打开不再空等一轮。WAF 任务不记。 */
    private fun noteClientRenderFailureLocked(link: String) {
        if (reasonOf(link) == Reason.ClientRender) ClientRenderFailureCache.record(link)
    }

    private suspend fun persistBrowserHtml(link: String, title: String, html: String): Boolean =
        runCatchingCancellable {
            val engine = rt.articleContentEngine
            val current = currentBlocks(link)
            val outcome = engine.mergeAndPersistBrowserResolvedFullText(
                link = link,
                title = title,
                currentBlocks = current,
                html = html,
            )
            if (outcome != null) return@runCatchingCancellable true
            if (WafTokenCookieStore.cookieHeaderFor(link) != null) {
                ArticleWafObservability.recordTokenFallbackAttempt(link)
                val retry = engine.mergeAndPersistFullTextIfBetter(link, title, current)
                // DOM 质量拒写后，只要 OkHttp+cookie 已拿到正文，即视为解锁成功（可 drain / 同站预热）。
                if (retry.outcome != null || retry.networkContentReady) {
                    if (retry.outcome == null && retry.networkContentReady) {
                        // 相对摘要未覆盖时再合一次，尽量落盘全文供打开秒出
                        engine.mergeAndPersistFullTextIfBetter(link, title, emptyList())
                    }
                    ArticleWafObservability.recordTokenFallbackSuccess(link)
                    return@runCatchingCancellable true
                }
                ArticleWafObservability.recordTokenFallbackFailure(link)
            } else {
                ArticleWafObservability.recordTokenFallbackFailure(link)
            }
            false
        }.getOrElse {
            Log.w(TAG, "persistBrowserHtml failed link=$link", it)
            false
        }

    private suspend fun persistViaEngineOkHttp(link: String, title: String): Boolean =
        runCatchingCancellable {
            val attempt = rt.articleContentEngine.mergeAndPersistFullTextIfBetter(
                link = link,
                title = title,
                currentBlocks = currentBlocks(link),
            )
            (attempt.outcome != null || attempt.networkContentReady) && !attempt.blockedByWaf
        }.getOrDefault(false)

    private suspend fun currentBlocks(link: String) = withContext(Dispatchers.IO) {
        rt.feedRepository.getArticleBlockCache(link)
            ?.takeIf { ArticleBlockCachePolicy.isReadable(it.blockVersion, it.blockJson) }
            ?.let { ArticleBlockJson.fromJson(it.blockJson) }
            .orEmpty()
    }

    private suspend fun drainSameHostWithToken(seedLink: String) {
        val host = hostOf(seedLink) ?: return
        if (WafTokenCookieStore.cookieHeaderFor(seedLink) == null) return
        val sameHost = mutex.withLock {
            val taken = mutableListOf<Job>()
            val remain = ArrayDeque<Job>()
            while (queue.isNotEmpty()) {
                val j = queue.removeFirst()
                if (hostOf(j.link) == host && states[j.link]?.phase == Phase.Queued) {
                    taken += j
                } else {
                    remain.addLast(j)
                }
            }
            queue.addAll(remain)
            taken
        }
        for (job in sameHost) {
            mutex.withLock {
                states[job.link] = LinkState(Phase.Running, deadlineUptimeMs = null)
                publishLocked()
            }
            val ok = persistViaEngineOkHttp(job.link, job.title)
            mutex.withLock {
                if (ok) {
                    states[job.link] = LinkState(Phase.Succeeded)
                } else {
                    states[job.link] = LinkState(Phase.Queued)
                    queue.addLast(job)
                }
                publishLocked()
            }
        }
    }

    /** 解锁成功后拉同站未全文条目进自动缓存，用 token 批量预热（不依赖全站最新 50 条碰巧含 Ars）。 */
    private fun scheduleSameHostAutoCache(seedLink: String) {
        val host = hostOf(seedLink) ?: return
        rt.appScope.launch(Dispatchers.IO) {
            val ctx = runCatching { rt.appContext }.getOrNull() ?: return@launch
            val sameHost = runCatchingCancellable {
                rt.feedRepository.getCachedOnly().filter { hostOf(it.link) == host }
            }.getOrDefault(emptyList())
            if (sameHost.isEmpty()) return@launch
            com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCache.schedule(
                ctx,
                sameHost,
                reason = "waf_unlock_same_host",
            )
            Log.i(TAG, "scheduled AutoCache sameHost=$host n=${sameHost.size}")
        }
    }

    private fun hostOf(link: String): String? =
        runCatching { URI(link).host?.lowercase()?.takeIf { it.isNotEmpty() } }.getOrNull()

    internal fun resetForTests() {
        queue.clear()
        states.clear()
        titles.clear()
        userInitiated.clear()
        reasons.clear()
        interstitialHtmlByLink.clear()
        activeLink = null
        pumping = false
        _activeChallengeUrl.value = null
        _activeResolveTimeoutMs.value = ArticleWafResolveTimeoutMs
        _visibleHumanChallenge.value = false
        _visibleChallengeHtml.value = null
        _snapshot.value = emptyMap()
    }
}

/**
 * WAF 浏览器解锁总预算（毫秒）。解锁协调器与进度提示按同一预算倒计时，避免两处各写一份时长。
 */
const val ArticleWafResolveTimeoutMs = 90_000L

/**
 * 客户端渲染空壳页的浏览器渲染预算（毫秒）：只等页面自己渲染出正文，不含验证，比 WAF 短。
 * 与 [ArticleWafResolveTimeoutMs] 同样由协调器、WebView、进度提示共用一份。
 */
const val ArticleClientRenderResolveTimeoutMs = 30_000L

/** 协调器看门狗略晚于 WebView 轮询预算，避免和轮询终态抢回调。 */
private const val WATCHDOG_SLACK_MS = 1_500L
