package com.xmankevin.lightspot.data.network
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * WebView 解锁后供 OkHttp 复用的 AWS WAF token。
 *
 * 以文章 URL 的精确 host 隔离，不向根域、兄弟子域或其它 RSS 源扩散。Cookie 仅驻留进程内，
 * 且带短 TTL；失效后 OkHttp 的 WAF 响应会清除它并回到既有 WebView 解锁通道。
 */
object WafTokenCookieStore {
    private const val TOKEN_NAME = "aws-waf-token"
    private const val ENTRY_TTL_MS = 30 * 60 * 1000L

    private data class Entry(
        val cookiePair: String,
        val importedAtMs: Long,
    )

    private val entriesByHost = ConcurrentHashMap<String, Entry>()

    /**
     * [webViewCookieHeader] 来自 CookieManager.getCookie(articleUrl)。
     * 只导入 aws-waf-token，其它登录态、偏好或追踪 Cookie 一律不回灌。
     */
    fun importFromWebView(
        articleUrl: String,
        webViewCookieHeader: String?,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val host = exactHostOf(articleUrl) ?: return false
        val tokenPair = extractWafTokenCookiePair(webViewCookieHeader) ?: return false
        entriesByHost[host] = Entry(tokenPair, nowMs)
        return true
    }

    fun cookieHeaderFor(
        articleUrl: String,
        nowMs: Long = System.currentTimeMillis(),
    ): String? {
        val host = exactHostOf(articleUrl) ?: return null
        val entry = entriesByHost[host] ?: return null
        if (nowMs - entry.importedAtMs in 0..ENTRY_TTL_MS) return entry.cookiePair
        entriesByHost.remove(host, entry)
        return null
    }

    fun clear(articleUrl: String) {
        exactHostOf(articleUrl)?.let(entriesByHost::remove)
    }

    internal fun clearForTests() {
        entriesByHost.clear()
    }
}

internal fun extractWafTokenCookiePair(cookieHeader: String?): String? =
    cookieHeader
        ?.split(';')
        ?.asSequence()
        ?.map(String::trim)
        ?.mapNotNull { pair ->
            val separator = pair.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val name = pair.substring(0, separator).trim()
            val value = pair.substring(separator + 1).trim()
            if (name.equals("aws-waf-token", ignoreCase = true) && value.isNotEmpty()) {
                "aws-waf-token=$value"
            } else {
                null
            }
        }
        ?.firstOrNull()

private fun exactHostOf(url: String?): String? {
    val value = url?.trim()?.takeIf(String::isNotEmpty) ?: return null
    return runCatching { URI(value).host?.lowercase()?.takeIf(String::isNotEmpty) }.getOrNull()
}
