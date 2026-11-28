package com.xmankevin.lightspot.data.article

import android.util.Log
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/**
 * 文章 WAF 链路进程内埋点。
 *
 * 统计 WAF 命中、持久化登记表跳过、WebView 解锁、token 导入、OkHttp Cookie 复用，
 * 以及浏览器 DOM 不合格与 token 兜底重试结果。
 * 每次终态输出一条 [TAG] 汇总，便于通过 logcat 判断命中率；日志仅含精确 host，不含文章路径、
 * Cookie 内容或其它用户数据。
 */
object ArticleWafObservability {
    private const val TAG = "ArticleWafObs"

    val challengeDetectedCount = AtomicInteger(0)
    val registryBypassCount = AtomicInteger(0)
    val webViewAttemptCount = AtomicInteger(0)
    val webViewSuccessCount = AtomicInteger(0)
    val webViewFailureCount = AtomicInteger(0)
    val tokenImportedCount = AtomicInteger(0)
    val tokenMissingCount = AtomicInteger(0)
    val cookieReuseAttemptCount = AtomicInteger(0)
    val cookieReuseSuccessCount = AtomicInteger(0)
    val cookieReuseRejectedCount = AtomicInteger(0)
    val cookieReuseOtherFailureCount = AtomicInteger(0)
    /** WebView 已解锁，但 DOM 空白/无块/质量门控拒写导致无法入库。 */
    val browserDomInadequateCount = AtomicInteger(0)
    /** 因 DOM 不合格而发起的带 token OkHttp 兜底次数。 */
    val tokenFallbackAttemptCount = AtomicInteger(0)
    val tokenFallbackSuccessCount = AtomicInteger(0)
    val tokenFallbackFailureCount = AtomicInteger(0)

    fun recordChallengeDetected(link: String) {
        challengeDetectedCount.incrementAndGet()
        logSummary("challenge", link)
    }

    fun recordRegistryBypass(link: String) {
        registryBypassCount.incrementAndGet()
        logSummary("registry_bypass", link)
    }

    fun recordWebViewAttempt(link: String) {
        webViewAttemptCount.incrementAndGet()
        logSummary("webview_attempt", link)
    }

    fun recordWebViewResolved(link: String, tokenImported: Boolean) {
        webViewSuccessCount.incrementAndGet()
        if (tokenImported) tokenImportedCount.incrementAndGet() else tokenMissingCount.incrementAndGet()
        logSummary(if (tokenImported) "webview_success_token" else "webview_success_no_token", link)
    }

    fun recordWebViewFailed(link: String) {
        webViewFailureCount.incrementAndGet()
        logSummary("webview_failure", link)
    }

    fun recordCookieReuseAttempt(link: String) {
        cookieReuseAttemptCount.incrementAndGet()
        logSummary("cookie_attempt", link)
    }

    fun recordCookieReuseSuccess(link: String) {
        cookieReuseSuccessCount.incrementAndGet()
        logSummary("cookie_success", link)
    }

    fun recordCookieReuseRejected(link: String) {
        cookieReuseRejectedCount.incrementAndGet()
        logSummary("cookie_rejected", link)
    }

    fun recordCookieReuseOtherFailure(link: String) {
        cookieReuseOtherFailureCount.incrementAndGet()
        logSummary("cookie_other_failure", link)
    }

    /**
     * @param reason `challenge_blank` | `no_blocks` | `quality_rejected`
     */
    fun recordBrowserDomInadequate(link: String, reason: String) {
        browserDomInadequateCount.incrementAndGet()
        logSummary("dom_inadequate_$reason", link)
    }

    fun recordTokenFallbackAttempt(link: String) {
        tokenFallbackAttemptCount.incrementAndGet()
        logSummary("token_fallback_attempt", link)
    }

    fun recordTokenFallbackSuccess(link: String) {
        tokenFallbackSuccessCount.incrementAndGet()
        logSummary("token_fallback_success", link)
    }

    fun recordTokenFallbackFailure(link: String) {
        tokenFallbackFailureCount.incrementAndGet()
        logSummary("token_fallback_failure", link)
    }

    /** 有明确源站结论的复用命中率；网络异常/空响应不把 token 判成失效。 */
    fun cookieReuseHitRatePercent(): Double? {
        val decided = cookieReuseSuccessCount.get() + cookieReuseRejectedCount.get()
        if (decided == 0) return null
        return cookieReuseSuccessCount.get() * 100.0 / decided
    }

    fun webViewSuccessRatePercent(): Double? {
        val completed = webViewSuccessCount.get() + webViewFailureCount.get()
        if (completed == 0) return null
        return webViewSuccessCount.get() * 100.0 / completed
    }

    /** token 兜底终态命中率；无成功/失败样本时返回 null。 */
    fun tokenFallbackHitRatePercent(): Double? {
        val decided = tokenFallbackSuccessCount.get() + tokenFallbackFailureCount.get()
        if (decided == 0) return null
        return tokenFallbackSuccessCount.get() * 100.0 / decided
    }

    internal fun resetForTests() {
        challengeDetectedCount.set(0)
        registryBypassCount.set(0)
        webViewAttemptCount.set(0)
        webViewSuccessCount.set(0)
        webViewFailureCount.set(0)
        tokenImportedCount.set(0)
        tokenMissingCount.set(0)
        cookieReuseAttemptCount.set(0)
        cookieReuseSuccessCount.set(0)
        cookieReuseRejectedCount.set(0)
        cookieReuseOtherFailureCount.set(0)
        browserDomInadequateCount.set(0)
        tokenFallbackAttemptCount.set(0)
        tokenFallbackSuccessCount.set(0)
        tokenFallbackFailureCount.set(0)
    }

    private fun logSummary(event: String, link: String) {
        val host = runCatching { URI(link).host?.lowercase() }.getOrNull() ?: "unknown"
        val cookieRate = cookieReuseHitRatePercent()?.roundToInt()?.let { "$it%" } ?: "—"
        val webViewRate = webViewSuccessRatePercent()?.roundToInt()?.let { "$it%" } ?: "—"
        val tokenFallbackRate = tokenFallbackHitRatePercent()?.roundToInt()?.let { "$it%" } ?: "—"
        runCatching {
            Log.i(
                TAG,
                "event=$event host=$host challenge=${challengeDetectedCount.get()} " +
                    "registryBypass=${registryBypassCount.get()} " +
                    "webView=${webViewSuccessCount.get()}/${webViewAttemptCount.get()} " +
                    "webViewFail=${webViewFailureCount.get()} webViewRate=$webViewRate " +
                    "tokenImported=${tokenImportedCount.get()} tokenMissing=${tokenMissingCount.get()} " +
                    "cookie=${cookieReuseSuccessCount.get()}/${cookieReuseAttemptCount.get()} " +
                    "cookieRejected=${cookieReuseRejectedCount.get()} " +
                    "cookieOtherFail=${cookieReuseOtherFailureCount.get()} cookieRate=$cookieRate " +
                    "domInadequate=${browserDomInadequateCount.get()} " +
                    "tokenFallback=${tokenFallbackSuccessCount.get()}/${tokenFallbackAttemptCount.get()} " +
                    "tokenFallbackFail=${tokenFallbackFailureCount.get()} tokenFallbackRate=$tokenFallbackRate",
            )
        }
    }
}
