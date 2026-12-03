package com.xmankevin.lightspot.ui.business
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.os.Build
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 通用 iframe 内嵌视频播放器（WebView 封装）。
 *
 * 用途：YouTube / Vimeo / Bilibili / 通用 `iframe` 在 [com.xmankevin.lightspot.ui.VideoPlayerActivity]
 * 的 Fullscreen 呈现。WebView 启用 JS、DomStorage、MediaPlaybackRequiresUserGesture=false，
 * 以便 autoplay 生效；`WebChromeClient.onShowCustomView` 处理视频内部全屏
 * （YouTube / Vimeo 播放器自带的全屏按钮）。
 *
 * 生命周期：
 * - Activity 销毁时 [DisposableEffect] 自动释放 WebView
 * - 外部返回键处理优先级：Activity 的 onBackPressedDispatcher 先检查 `isCustomViewShown`，
 *   是则调用 [exitNativeFullscreen]（在 [WebChromeClientImpl.onHideCustomView]），否则 finish Activity
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnifiedWebVideoPlayer(
    embedHtml: String?,
    pageBaseUrl: String?,
    modifier: Modifier = Modifier,
    onCustomViewShownChange: (Boolean) -> Unit = {},
    /**
     * 可选：由外部持有的 mutable ref，用于 Activity 返回键优先级最高层调用以退出视频内嵌全屏。
     * WebChromeClient 进入 customView 时会把"退出 lambda"写入此 ref；退出后清 null。
     * 调用方：`exitFullscreenRef.value?.invoke()`；若 null 表示当前不在内嵌全屏态。
     */
    exitFullscreenRef: androidx.compose.runtime.MutableState<(() -> Unit)?>? = null,
    /**
     * 可选：直接让 WebView 加载 URL（跳过 iframe HTML wrapper）。
     *
     * 为何需要：对 YouTube / Vimeo 等严格校验 `origin` 的 provider，`loadDataWithBaseURL` + iframe 会
     * 让 Player 识别到的父级 origin 为空或非法（YouTube 常见错误码 150/152），直接 `loadUrl`
     * 加载官方 embed 页可让 WebView 作为真实的顶层导航，避免上述识别问题。
     *
     * 当 [directUrl] 非空时，忽略 [embedHtml] / [pageBaseUrl] 走直接加载路径。
     */
    directUrl: String? = null,
    /**
     * 可选：`loadUrl` 时附加的请求头（仅用于 [directUrl] 路径）。
     *
     * 为何需要：YouTube 嵌入式播放器在某些视频上会做 Referer 白名单校验，缺失合法 Referer 时
     * 回报 **错误码 153**（"This video is unavailable"）。Vimeo / Bilibili 同类策略也普遍存在。
     * 调用方按 provider 传入对应官方 Referer（如 `https://www.youtube.com/`）即可绕过。
     */
    extraHeaders: Map<String, String>? = null,
    /**
     * 可选：覆盖 WebView UA。B 站嵌入在 Mobile UA 下会跳转 mbplayer 且 WebView 内难拉流；
     * 传桌面 Chrome UA 可留在 player.html 的 nano 播放器链路。
     */
    userAgentOverride: String? = null,
    /**
     * 页面 [WebViewClient.onPageFinished] 后依次注入的 JS（须在目标页同源，如 B 站 directUrl 顶层）。
     */
    onPageFinishedScripts: List<String> = emptyList(),
    javascriptBridgeName: String? = null,
    javascriptBridge: Any? = null,
    /**
     * 登录弹窗要打开的视频页。播放器是 `loadDataWithBaseURL` 时 [WebView.getUrl] 为空，
     * 不能拿首页去顶；已登录时直接打开这一页，而不是 YouTube 首页。
     */
    loginContinueUrl: String? = null,
) {
    val customViewRef = remember { mutableStateOf<View?>(null) }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    isFocusable = true
                    isFocusableInTouchMode = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        @Suppress("DEPRECATION")
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        allowContentAccess = true
                        mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        val baseUa = userAgentOverride?.takeIf { it.isNotBlank() }
                            ?: stripWebViewToken(userAgentString)
                        userAgentString = baseUa
                        // 只有带登录续跳页的播放器（YouTube）才接新窗口；其它站的弹窗仍按原样拦掉。
                        val acceptsLoginWindow = !loginContinueUrl.isNullOrBlank()
                        setSupportMultipleWindows(acceptsLoginWindow)
                        javaScriptCanOpenWindowsAutomatically = acceptsLoginWindow
                    }
                    val navMode = when {
                        !directUrl.isNullOrBlank() -> WebVideoNavigationMode.directEmbed(directUrl)
                        !embedHtml.isNullOrBlank() -> WebVideoNavigationMode.IframeShell
                        else -> WebVideoNavigationMode.Permissive
                    }
                    webViewClient = EmbedNavigationWebViewClient(
                        mode = navMode,
                        onPageFinishedScripts = onPageFinishedScripts,
                    )
                    val activity = ctx as? Activity
                    if (!javascriptBridgeName.isNullOrBlank() && javascriptBridge != null) {
                        addJavascriptInterface(javascriptBridge, javascriptBridgeName)
                    }
                    webChromeClient = WebChromeClientImpl(
                        container = this,
                        activity = activity,
                        customViewRef = customViewRef,
                        onCustomViewShownChange = onCustomViewShownChange,
                        exitFullscreenRef = exitFullscreenRef,
                        loginContinueUrl = loginContinueUrl,
                    )
                    if (!directUrl.isNullOrBlank()) {
                        if (!extraHeaders.isNullOrEmpty()) {
                            loadUrl(directUrl, extraHeaders)
                        } else {
                            loadUrl(directUrl)
                        }
                    } else if (!embedHtml.isNullOrBlank()) {
                        loadDataWithBaseURL(
                            pageBaseUrl,
                            embedHtml,
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                    requestFocus()
                }
            },
            onRelease = { wv ->
                WebVideoLoginWindowStore.close()
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.clearHistory()
                    wv.destroy()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * 构造最小可播 iframe HTML：16:9 居中无滚动，autoplay 开启。
 */
fun buildIframeEmbedHtml(embedUrl: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<style>
  html, body { margin:0; padding:0; background:#000; height:100%; width:100%; overflow:hidden; }
  .wrap { position:absolute; inset:0; display:flex; align-items:center; justify-content:center; }
  iframe { width:100%; height:100%; border:0; background:#000; }
</style>
</head>
<body>
<div class="wrap">
<iframe src="${embedUrl.htmlEscape()}"
        allow="autoplay; encrypted-media; picture-in-picture; fullscreen; accelerometer; gyroscope"
        allowfullscreen="true"
        frameborder="0"
        referrerpolicy="strict-origin-when-cross-origin"></iframe>
</div>
</body>
</html>
""".trimIndent()

/**
 * B 站官方嵌入 iframe：不设 strict referrerpolicy，避免 playurl 请求缺 Referer。
 */
fun buildBilibiliIframeEmbedHtml(embedUrl: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<style>
  html, body { margin:0; padding:0; background:#000; height:100%; width:100%; overflow:hidden; }
  .wrap { position:absolute; inset:0; }
  iframe { width:100%; height:100%; border:0; background:#000; }
</style>
</head>
<body>
<div class="wrap">
<iframe src="${embedUrl.htmlEscape()}"
        scrolling="no"
        frameborder="0"
        allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
        allowfullscreen="true"></iframe>
</div>
</body>
</html>
""".trimIndent()

private fun String.htmlEscape(): String = this
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

/**
 * 去掉 Android WebView UA 里 `Version/x.y Chrome/x.y.z.w Mobile Safari/x.y` 之前的 `; wv)` 片段，
 * 让 UA 看起来与普通 Chrome Mobile 一致。
 *
 * 典型前后（真机示例）：
 * - 前：`Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/...; wv) AppleWebKit/...`
 * - 后：`Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/...) AppleWebKit/...`
 *
 * 用于规避 YouTube iframe 播放器对 WebView 的 `153` 风控。
 */
internal fun stripWebViewToken(ua: String?): String {
    if (ua.isNullOrBlank()) return ua ?: ""
    // 覆盖两种常见形态：
    //   "; wv)"  （Build 信息之后直接跟 wv 标记）
    //   " wv)"   （某些定制 ROM 省略了分号）
    return ua.replace("; wv)", ")").replace(" wv)", ")")
}

/**
 * 嵌入式 WebView 顶层导航策略。
 *
 * B 站等 iframe 播放器内点击标题/画面时，常通过 `window.top` 跳到站内视频页；
 * 若不拦截，全屏 Activity 内的 WebView 会载入完整 bilibili.com 网页。
 */
internal sealed class WebVideoNavigationMode {
    data object Permissive : WebVideoNavigationMode()
    /** [loadDataWithBaseURL] + iframe 外壳：顶层禁止离开 about:/data: */
    data object IframeShell : WebVideoNavigationMode()
    /** [loadUrl] 官方 embed 页：顶层仅允许留在初始 host（及子域） */
    data class DirectEmbedHost(val allowedHost: String) : WebVideoNavigationMode()

    companion object {
        fun directEmbed(url: String): WebVideoNavigationMode {
            val host = webVideoUrlHost(url)
            return if (host.isNullOrBlank()) Permissive else DirectEmbedHost(host)
        }
    }
}

internal fun shouldBlockWebVideoMainFrameNavigation(
    mode: WebVideoNavigationMode,
    url: String?
): Boolean {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return false
    val lower = raw.lowercase()
    if (lower.startsWith("about:") || lower.startsWith("data:")) return false
    return when (mode) {
        WebVideoNavigationMode.Permissive -> false
        WebVideoNavigationMode.IframeShell -> {
            val host = webVideoUrlHost(raw).orEmpty()
            val accountLogin = host == "accounts.google.com" ||
                host.endsWith(".google.com") ||
                host == "accounts.youtube.com"
            !accountLogin && (lower.startsWith("http://") || lower.startsWith("https://"))
        }
        is WebVideoNavigationMode.DirectEmbedHost -> {
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val host = webVideoUrlHost(raw) ?: return true
            !hostMatchesAllowedEmbedHost(mode.allowedHost, host)
        }
    }
}

internal fun webVideoUrlHost(url: String): String? =
    runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull()

/** 登录流程里站点用 window.open 打开的页面。返回键先关掉这一层。 */
internal object WebVideoLoginWindowStore {
    var popup: WebView? = null

    fun close(): Boolean {
        val window = popup ?: return false
        dismiss(window)
        return true
    }

    fun dismiss(window: WebView) {
        if (popup === window) popup = null
        (window.parent as? ViewGroup)?.removeView(window)
        runCatching { window.destroy() }
    }
}

private fun prepareLoginWebView(webView: WebView, userAgent: String?) {
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        @Suppress("DEPRECATION")
        databaseEnabled = true
        javaScriptCanOpenWindowsAutomatically = true
        setSupportMultipleWindows(true)
        useWideViewPort = true
        loadWithOverviewMode = true
        mediaPlaybackRequiresUserGesture = false
        mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (!userAgent.isNullOrBlank()) userAgentString = userAgent
    }
    webView.isFocusable = true
    webView.isFocusableInTouchMode = true
}

/**
 * 登录弹窗里 YouTube 首页、watch 整页都不是沉浸播放。
 * 换成这条视频的嵌入页；`intent:` 取 browser_fallback_url。没有视频号时不改写成首页。
 */
internal fun webVideoLoginReplacementUrl(raw: String?, continueUrl: String): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    if (trimmed.startsWith("intent:", ignoreCase = true)) {
        val fallback = intentBrowserFallbackUrl(trimmed) ?: return null
        return webVideoLoginReplacementUrl(fallback, continueUrl) ?: fallback
    }
    if (!isYoutubeBareHome(trimmed) && !isYoutubeWatchPage(trimmed)) return null
    val target = webVideoLoginPlaybackUrl(continueUrl) ?: return null
    if (target == trimmed) return null
    return target
}

/** 短链和 watch 整页都改成嵌入页，占满播放器，而不是网页上半截。首页不能当播放地址。 */
internal fun webVideoLoginPlaybackUrl(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    if (!value.startsWith("http://") && !value.startsWith("https://")) return null
    val id = youtubeVideoIdOf(value) ?: return if (isYoutubeBareHome(value)) null else value
    return com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy.embedPageUrl(id)
}

internal fun youtubeVideoIdOf(raw: String): String? {
    val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.rawPath.orEmpty()
    if (host == "youtu.be") {
        val id = path.trim('/')
        return id.takeIf { it.isNotEmpty() && !it.contains('/') }
    }
    if (!host.endsWith("youtube.com") || host.startsWith("accounts.")) return null
    val fromPath = when {
        path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/')
        path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/')
        else -> ""
    }
    if (fromPath.isNotEmpty()) return fromPath
    if (!path.startsWith("/watch")) return null
    return uri.rawQuery.orEmpty()
        .split('&')
        .firstOrNull { it.startsWith("v=") }
        ?.substringAfter("v=")
        ?.takeIf { it.isNotEmpty() }
}

internal fun isYoutubeWatchPage(raw: String): Boolean {
    val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    if (!host.endsWith("youtube.com") || host.startsWith("accounts.")) return false
    return uri.rawPath.orEmpty().startsWith("/watch")
}

/** YouTube 已登录时 Cookie 里会有这些键；没有就还要走登录页。 */
internal fun youtubeWebViewHasLoginSession(cookieHeader: String?): Boolean {
    val raw = cookieHeader.orEmpty()
    return raw.contains("LOGIN_INFO=") || raw.contains("SAPISID=") || raw.contains("__Secure-1PSID=")
}

internal fun webVideoLoginContinueTarget(explicitVideoUrl: String?, playerUrl: String?): String? =
    webVideoLoginPlaybackUrl(explicitVideoUrl) ?: webVideoLoginPlaybackUrl(playerUrl)

internal fun isYoutubeBareHome(raw: String): Boolean {
    val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    val youtube = host == "m.youtube.com" || host == "www.youtube.com" || host == "youtube.com"
    if (!youtube) return false
    val path = uri.rawPath.orEmpty()
    return path.isEmpty() || path == "/"
}

/** 登录跳回视频页才算完成；停在账号页或 noapp 空壳不算。 */
internal fun webVideoLoginFinished(url: String?): Boolean {
    val uri = runCatching { java.net.URI(url?.trim().orEmpty()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    if (host == "youtu.be") return uri.path.orEmpty().length > 1
    if (!host.endsWith("youtube.com") || host.startsWith("accounts.")) return false
    val path = uri.rawPath.orEmpty()
    return path.startsWith("/watch") || path.startsWith("/embed/") || path.startsWith("/shorts/")
}

private fun intentBrowserFallbackUrl(raw: String): String? {
    val marker = "browser_fallback_url="
    val start = raw.indexOf(marker)
    if (start < 0) return null
    val value = raw.substring(start + marker.length).substringBefore(';').substringBefore('#')
    return runCatching { java.net.URLDecoder.decode(value, Charsets.UTF_8) }.getOrNull()
        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}

/** `player.bilibili.com` 视为 `bilibili.com` 子域，允许留在 embed 域内。
 *  同注册域（最后两段）也允许：`www.tmtpost.com` 与 `m.tmtpost.com` 同根 `tmtpost.com`；
 *  跨注册域（`bilibili.com` vs `example.com`）仍 block。 */
internal fun hostMatchesAllowedEmbedHost(allowedHost: String, requestHost: String): Boolean {
    val allowed = allowedHost.lowercase()
    val host = requestHost.lowercase()
    if (host == allowed || host.endsWith(".$allowed")) return true
    val allowedRoot = registeredDomain(allowed)
    val requestRoot = registeredDomain(host)
    return allowedRoot.isNotEmpty() &&
        allowedRoot == requestRoot &&
        allowedRoot != allowed &&
        requestRoot != host
}

private fun registeredDomain(host: String): String {
    val parts = host.split('.').filter { it.isNotEmpty() }
    return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
}

private class EmbedNavigationWebViewClient(
    private val mode: WebVideoNavigationMode,
    private val onPageFinishedScripts: List<String> = emptyList(),
) : WebViewClient() {
    private var lastFinishedUrl: String? = null
    private var sameFinishCount = 0
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame) return false
        return shouldBlockWebVideoMainFrameNavigation(mode, request.url?.toString())
    }

    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
        return shouldBlockWebVideoMainFrameNavigation(mode, url)
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
        android.util.Log.d("UnifiedWebVideo", "onPageStarted url=$url")
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        android.util.Log.d("UnifiedWebVideo", "onPageFinished url=$url")
        val wv = view ?: return
        if (url != null && url == lastFinishedUrl) {
            sameFinishCount += 1
            if (sameFinishCount >= 4) {
                wv.stopLoading()
                return
            }
        } else {
            lastFinishedUrl = url
            sameFinishCount = 1
        }
        val host = url?.let { webVideoUrlHost(it) }.orEmpty()
        if (host.endsWith("google.com") || host.endsWith("youtube.com")) {
            CookieManager.getInstance().flush()
        }
        if (onPageFinishedScripts.isEmpty()) return
        for (script in onPageFinishedScripts) {
            if (script.isBlank()) continue
            wv.evaluateJavascript(script, null)
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest,
        error: android.webkit.WebResourceError,
    ) {
        android.util.Log.e(
            "UnifiedWebVideo",
            "onReceivedError req=${request.url} isMainFrame=${request.isForMainFrame} code=${error.errorCode} desc=${error.description}",
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onReceivedError(
        view: WebView?,
        errorCode: Int,
        description: String?,
        failingUrl: String?,
    ) {
        android.util.Log.e(
            "UnifiedWebVideo",
            "onReceivedError(legacy) code=$errorCode desc=$description url=$failingUrl",
        )
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest,
        errorResponse: android.webkit.WebResourceResponse,
    ) {
        android.util.Log.e(
            "UnifiedWebVideo",
            "onReceivedHttpError req=${request.url} isMainFrame=${request.isForMainFrame} code=${errorResponse.statusCode} reason=${errorResponse.reasonPhrase}",
        )
    }
}

/**
 * Fullscreen WebView 处理：将视频内 `<video>` 的 `requestFullscreen` 向上挂到 Activity DecorView。
 */
private class WebChromeClientImpl(
    private val container: WebView,
    private val activity: Activity?,
    private val customViewRef: androidx.compose.runtime.MutableState<View?>,
    private val onCustomViewShownChange: (Boolean) -> Unit,
    private val exitFullscreenRef: androidx.compose.runtime.MutableState<(() -> Unit)?>?,
    private val loginContinueUrl: String?,
) : WebChromeClient() {
    private var customViewCallback: CustomViewCallback? = null
    private var originalOrientation: Int? = null

    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        if (view == null || activity == null) {
            callback?.onCustomViewHidden()
            return
        }
        val decor = activity.window.decorView as? ViewGroup ?: run {
            callback?.onCustomViewHidden()
            return
        }
        if (customViewRef.value != null) {
            callback?.onCustomViewHidden()
            return
        }
        originalOrientation = activity.requestedOrientation
        val candybar = com.xmankevin.lightspot.ui.adaptive.isCandybarPhone(
            com.xmankevin.lightspot.ui.adaptive.shortestWindowDpOf(activity.resources.configuration),
        )
        customViewRef.value = view
        customViewCallback = callback
        decor.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        container.visibility = View.GONE
        if (!candybar) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }
        exitFullscreenRef?.value = { onHideCustomView() }
        onCustomViewShownChange(true)
    }

    override fun onHideCustomView() {
        val view = customViewRef.value ?: return
        val decor = activity?.window?.decorView as? ViewGroup
        decor?.removeView(view)
        customViewRef.value = null
        container.visibility = View.VISIBLE
        try {
            customViewCallback?.onCustomViewHidden()
        } catch (_: Exception) {
            // 某些 Web 实现会在 onHideCustomView 前主动调 callback，忽略重复调用的异常
        }
        customViewCallback = null
        originalOrientation?.let { activity?.requestedOrientation = it }
        originalOrientation = null
        exitFullscreenRef?.value = null
        onCustomViewShownChange(false)
    }

    override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            request.grant(request.resources)
        }
    }

    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: android.os.Message?
    ): Boolean {
        if (view == null || resultMsg == null || loginContinueUrl.isNullOrBlank()) return false
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        val player = view
        val loggedIn = youtubeWebViewHasLoginSession(
            CookieManager.getInstance().getCookie("https://www.youtube.com"),
        )
        if (loggedIn) {
            // 已登录：不打开登录页，也不打开 watch 整页。嵌入页占满当前播放器。
            player.post { player.reload() }
            return false
        }
        // 播放器 WebView 的父级是 Compose，多出来的子 View 没有尺寸，登录页会是一块空白。
        // 挂到 Activity 窗口上，和视频全屏同一层，才能布局、点击和输入。
        val host = (activity?.window?.decorView as? ViewGroup) ?: (view.parent as? ViewGroup) ?: return false
        WebVideoLoginWindowStore.close()
        val popup = WebView(view.context)
        prepareLoginWebView(popup, view.settings.userAgentString)
        popup.setBackgroundColor(android.graphics.Color.WHITE)
        val continueUrl = webVideoLoginContinueTarget(loginContinueUrl, view.url).orEmpty()
        popup.webViewClient = object : WebViewClient() {
            private var sentToVideo = false

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                return replace(view, request.url?.toString())
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = replace(view, url)

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                android.util.Log.d("UnifiedWebVideo", "login onPageStarted url=$url")
                replace(view, url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                android.util.Log.d("UnifiedWebVideo", "login onPageFinished url=$url")
                val loggedIn = youtubeWebViewHasLoginSession(
                    CookieManager.getInstance().getCookie("https://www.youtube.com"),
                )
                if (!loggedIn || !webVideoLoginFinished(url)) return
                CookieManager.getInstance().flush()
                player.post {
                    WebVideoLoginWindowStore.close()
                    player.reload()
                }
            }

            private fun replace(view: WebView?, url: String?): Boolean {
                val next = webVideoLoginReplacementUrl(url, continueUrl) ?: return false
                if (sentToVideo || view?.url == next) return true
                sentToVideo = true
                android.util.Log.d("UnifiedWebVideo", "login replace $url -> $next")
                view?.loadUrl(next)
                return true
            }
        }
        popup.webChromeClient = this
        popup.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        host.addView(popup)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(popup) { child, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            child.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(popup)
        WebVideoLoginWindowStore.popup = popup
        transport.webView = popup
        resultMsg.sendToTarget()
        popup.requestFocus()
        return true
    }

    override fun onCloseWindow(window: WebView) {
        WebVideoLoginWindowStore.dismiss(window)
    }

    override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
        val m = consoleMessage ?: return super.onConsoleMessage(consoleMessage)
        android.util.Log.d(
            "UnifiedWebVideo",
            "console[${m.messageLevel()}] ${m.message()} @${m.sourceId()}:${m.lineNumber()}",
        )
        return true
    }
}

