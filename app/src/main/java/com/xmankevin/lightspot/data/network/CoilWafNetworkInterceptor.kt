package com.xmankevin.lightspot.data.network
import android.util.Log
import coil3.intercept.Interceptor
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageResult

import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
internal const val IMAGE_REQUEST_ACCEPT =
    "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"

/**
 * 正文图走 Coil 默认 OkHttp，原先不带 [WafTokenCookieStore] / 浏览器 UA。
 * Technode 等 AWS WAF 站 HTML 解锁后正文仍 403/一直 loading。
 */
internal fun mergeCoilImageNetworkHeaders(
    imageUrl: String,
    existing: NetworkHeaders,
): NetworkHeaders {
    val builder = existing.newBuilder()
    if (existing["User-Agent"].isNullOrBlank()) {
        builder["User-Agent"] = ARTICLE_BROWSER_USER_AGENT
    }
    if (existing["Accept"].isNullOrBlank()) {
        builder["Accept"] = IMAGE_REQUEST_ACCEPT
    }
    if (existing["Accept-Language"].isNullOrBlank()) {
        builder["Accept-Language"] = "en-US,en;q=0.9"
    }
    val wafCookie = WafTokenCookieStore.cookieHeaderFor(imageUrl)
    if (wafCookie != null) {
        val existingCookie = existing["Cookie"]
        val alreadyHasWaf = existingCookie
            ?.split(';')
            ?.any { it.substringBefore('=').trim().equals("aws-waf-token", ignoreCase = true) } == true
        if (!alreadyHasWaf) {
            builder["Cookie"] = if (existingCookie.isNullOrBlank()) {
                wafCookie
            } else {
                "$existingCookie; $wafCookie"
            }
        }
    }
    return builder.build()
}

internal object CoilWafNetworkInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String
        if (url.isNullOrBlank() || !url.startsWith("http", ignoreCase = true)) {
            return chain.proceed()
        }
        val merged = mergeCoilImageNetworkHeaders(url, request.httpHeaders)
        if (merged["Cookie"] != request.httpHeaders["Cookie"]) {
            Log.w("UniImgFix", "waf cookie attached host=${android.net.Uri.parse(url).host}")
        }
        return chain.withRequest(request.newBuilder().httpHeaders(merged).build()).proceed()
    }
}
