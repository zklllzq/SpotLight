package com.xmankevin.lightspot.ui.business

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.article.ArticleWafObservability
import com.xmankevin.lightspot.data.article.ArticleWafResolveTimeoutMs
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeHostAlpha
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import java.net.URI
import kotlin.coroutines.resume

/**
 * 同窗 WebView 槽：只执行脚本、上屏与销毁。轮询判定全部走 [ArticleWafUnlockPolicy]。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArticleWafChallengeWebView(
    articleUrl: String,
    onResolved: (String) -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = false,
    interstitialHtml: String? = null,
    onNeedsVisible: () -> Unit = {},
    resolveTimeoutMs: Long = ArticleWafResolveTimeoutMs,
    userInitiated: Boolean = false,
    /** 抽不出文章时把已经打开的原网页留在正文区。 */
    presentPage: Boolean = false,
) {
    val expectedHost = remember(articleUrl) {
        runCatching { URI(articleUrl).host?.lowercase() }.getOrNull()
    }
    val resolvedCallback by rememberUpdatedState(onResolved)
    val failedCallback by rememberUpdatedState(onFailed)
    val needsVisibleCallback by rememberUpdatedState(onNeedsVisible)
    var webView by remember(articleUrl) { mutableStateOf<WebView?>(null) }
    var completed by remember(articleUrl) { mutableStateOf(false) }
    var mainFrameFailed by remember(articleUrl) { mutableStateOf(false) }
    var requestedVisible by remember(articleUrl) { mutableStateOf(false) }
    var mainDocumentLoaded by remember(articleUrl) { mutableStateOf(false) }
    var mainResourceMimeType by remember(articleUrl) { mutableStateOf<String?>(null) }
    var mainResourceUrl by remember(articleUrl) { mutableStateOf<String?>(null) }
    val navigation = remember(articleUrl) { ChallengeNavigationState() }

    LaunchedEffect(articleUrl) {
        ArticleWafObservability.recordWebViewAttempt(articleUrl)
    }

    LaunchedEffect(articleUrl) {
        val deadline = SystemClock.uptimeMillis() + resolveTimeoutMs
        val remainMs = (deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L)
        val view = withTimeoutOrNull(remainMs.coerceAtMost(ArticleWafUnlockPolicy.WEBVIEW_ATTACH_WAIT_MS)) {
            snapshotFlow { webView }.first { it != null }
        }
        if (view == null) {
            if (!completed) {
                completed = true
                Log.w(TAG, "resolve failed: WebView not attached url=$articleUrl")
                ArticleWafObservability.recordWebViewFailed(articleUrl)
                failedCallback()
            }
            return@LaunchedEffect
        }
        var attempt = 0
        var previousTextLength = -1
        var lastHtml: String? = null
        var lastTextLength = -1
        val startedAtUptimeMs = SystemClock.uptimeMillis()
        while (!completed && !mainFrameFailed && SystemClock.uptimeMillis() < deadline) {
            delay(ArticleWafUnlockPolicy.POLL_INTERVAL_MS)
            if (completed || mainFrameFailed) break
            val textLength = view.awaitJsResult(ArticleWafUnlockPolicy.ARTICLE_TEXT_LENGTH_SCRIPT)
                ?.toIntOrNull() ?: -1
            attempt += 1
            val snippet = view.awaitJsResult(ArticleWafUnlockPolicy.CAPTCHA_SNIPPET_SCRIPT)
            val webViewCookies = CookieManager.getInstance().getCookie(articleUrl)
            val imported = WafTokenCookieStore.importFromWebView(articleUrl, webViewCookies)
            lastTextLength = textLength
            val html = if (
                ArticleWafUnlockPolicy.shouldSampleDocumentHtml(
                    tokenImported = imported,
                    snippet = snippet,
                    textLength = textLength,
                    previousTextLength = previousTextLength,
                )
            ) {
                view.awaitJsResult(ArticleWafUnlockPolicy.DOCUMENT_HTML_SCRIPT)?.also { lastHtml = it }
            } else {
                null
            }
            val round = ArticleWafUnlockPolicy.interpretPollRound(
                ArticleWafUnlockPolicy.PollRoundInput(
                    articleUrl = articleUrl,
                    textLength = textLength,
                    snippet = snippet,
                    html = html,
                    tokenImported = imported,
                    alreadyRequestedVisible = visible || requestedVisible,
                    mainDocumentLoaded = mainDocumentLoaded,
                    leftChallengeDocument = navigation.leftChallengeDocument,
                    elapsedMs = SystemClock.uptimeMillis() - startedAtUptimeMs,
                    mainResourceMimeType = mainResourceMimeType,
                    mainResourceUrl = mainResourceUrl,
                    userInitiated = userInitiated || visible,
                ),
            )
            if (round.endForNonHtml || round.failAsClientRender) {
                completed = true
                Log.w(
                    TAG,
                    "resolve fail policy endForNonHtml=${round.endForNonHtml} " +
                        "failAsClientRender=${round.failAsClientRender} mime=$mainResourceMimeType",
                )
                ArticleWafObservability.recordWebViewFailed(articleUrl)
                failedCallback()
                return@LaunchedEffect
            }
            if (round.requestVisible) {
                requestedVisible = true
                Log.i(TAG, "human captcha detected host=$expectedHost")
                needsVisibleCallback()
            }
            if (round.complete) {
                completed = true
                if (round.tokenImportedForComplete) {
                    Log.i(TAG, "imported aws-waf-token host=$expectedHost")
                }
                ArticleWafObservability.recordWebViewResolved(articleUrl, tokenImported = imported)
                resolvedCallback(round.htmlToDeliver)
                return@LaunchedEffect
            }
            if (!ArticleWafUnlockPolicy.isArticleTextReady(textLength, previousTextLength)) {
                Log.d(TAG, "domPoll attempt=$attempt textLen=$textLength prev=$previousTextLength")
            } else {
                Log.d(
                    TAG,
                    "domPoll attempt=$attempt textLen=$textLength len=${html?.length ?: -1}",
                )
            }
            previousTextLength = round.nextPreviousTextLength
        }
        if (!completed) {
            completed = true
            val pageHtml = lastHtml?.takeIf { it.isNotBlank() }
            val originError = ArticleWafUnlockPolicy.isOriginErrorDocument(pageHtml)
            if (pageHtml != null && !originError) {
                Log.i(TAG, "resolve deadline deliver htmlLen=${pageHtml.length} textLen=$lastTextLength url=$articleUrl")
                ArticleWafObservability.recordWebViewResolved(articleUrl, tokenImported = false)
                resolvedCallback(pageHtml)
            } else {
                Log.w(TAG, "resolve failed after ${attempt} polls mainFrameFailed=$mainFrameFailed url=$articleUrl")
                view.stopLoading()
                ArticleWafObservability.recordWebViewFailed(articleUrl)
                failedCallback()
            }
        }
    }

    DisposableEffect(articleUrl) {
        onDispose {
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
            webView?.destroy()
            webView = null
        }
    }

    // 宿主透明度逐帧变化；只在判断结果翻转时重组，不跟每帧透明度。
    val overlayHostAlpha = LocalUnifiedInteractiveChromeHostAlpha.current
    val paintWebView by remember(visible, presentPage, overlayHostAlpha) {
        derivedStateOf {
            presentPage || ArticleWafUnlockPolicy.shouldPaintChallengeWebView(
                visible = visible,
                overlayHostAlpha = overlayHostAlpha(),
            )
        }
    }
    val createWebView by remember(visible, presentPage, overlayHostAlpha) {
        derivedStateOf {
            presentPage || ArticleWafUnlockPolicy.shouldCreateChallengeWebView(
                visible = visible,
                overlayHostAlpha = overlayHostAlpha(),
            )
        }
    }
    val viewModifier = when {
        presentPage -> modifier
        visible -> modifier.fillMaxSize().clip(RectangleShape)
        userInitiated -> modifier.alpha(0f)
        else -> modifier.size(1.dp).alpha(0.01f)
    }

    if (!createWebView) {
        Box(modifier.fillMaxSize())
        return
    }

    AndroidView(
        modifier = viewModifier,
        factory = { context ->
            object : WebView(context) {
                override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
                    if (keyCode == android.view.KeyEvent.KEYCODE_BACK) return false
                    return super.onKeyDown(keyCode, event)
                }
            }.apply {
                visibility = if (paintWebView) View.VISIBLE else View.INVISIBLE
                setBackgroundColor(
                    if (paintWebView) AndroidColor.WHITE else AndroidColor.TRANSPARENT,
                )
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    allowFileAccess = false
                    allowContentAccess = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = ARTICLE_BROWSER_USER_AGENT
                }
                var retriedServerError = false
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        Log.d(TAG, "pageStarted url=$url")
                        if (!url.isNullOrBlank()) mainResourceUrl = url
                        if (navigation.firstDocumentFinished && !navigation.leftChallengeDocument) {
                            navigation.leftChallengeDocument = true
                            Log.i(TAG, "left challenge document host=$expectedHost")
                        }
                        mainDocumentLoaded = false
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        Log.d(TAG, "pageFinished url=$url")
                        if (!url.isNullOrBlank()) mainResourceUrl = url
                        navigation.firstDocumentFinished = true
                        mainDocumentLoaded = true
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        if (request.isForMainFrame) {
                            mainResourceUrl = request.url?.toString()
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onReceivedHttpError(
                        view: WebView,
                        request: WebResourceRequest,
                        errorResponse: WebResourceResponse,
                    ) {
                        if (!request.isForMainFrame) return
                        mainResourceMimeType = errorResponse.mimeType
                        mainResourceUrl = request.url?.toString()
                        Log.w(
                            TAG,
                            "mainFrame http ${errorResponse.statusCode} " +
                                "mime=${errorResponse.mimeType} url=${request.url}",
                        )
                        val status = errorResponse.statusCode
                        if (status in 500..599 && !retriedServerError) {
                            retriedServerError = true
                            view.post { view.loadUrl(articleUrl) }
                        }
                        // 405 captcha 仍要渲染响应体，禁止当导航失败拆掉。
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (!request.isForMainFrame) return
                        val host = runCatching { request.url.host?.lowercase() }.getOrNull()
                        if (host != null && host != expectedHost) return
                        Log.w(TAG, "mainFrame error code=${error.errorCode} url=${request.url}")
                        mainFrameFailed = true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        if (newProgress >= 100) {
                            mainDocumentLoaded = true
                        }
                    }
                }
                isFocusable = true
                isFocusableInTouchMode = true
                setOnTouchListener { v, event ->
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP) v.performClick()
                    false
                }
                val html = interstitialHtml
                if (!html.isNullOrBlank()) {
                    Log.i(TAG, "load interstitial html len=${html.length}")
                    loadDataWithBaseURL(articleUrl, html, "text/html", "UTF-8", articleUrl)
                } else {
                    loadUrl(articleUrl)
                }
                webView = this
            }
        },
        update = { view ->
            view.setBackgroundColor(
                if (paintWebView) AndroidColor.WHITE else AndroidColor.TRANSPARENT,
            )
            view.visibility = if (paintWebView) View.VISIBLE else View.INVISIBLE
            view.layoutParams = if (paintWebView) {
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            } else {
                ViewGroup.LayoutParams(1, 1)
            }
            view.requestLayout()
        },
    )
}

private class ChallengeNavigationState {
    @Volatile var firstDocumentFinished: Boolean = false
    @Volatile var leftChallengeDocument: Boolean = false
}

private suspend fun WebView.awaitJsResult(script: String): String? =
    suspendCancellableCoroutine { cont ->
        evaluateJavascript(script) { encoded ->
            val value = runCatching {
                when (val parsed = JSONTokener(encoded).nextValue()) {
                    is String -> parsed
                    is Number -> parsed.toString()
                    else -> null
                }
            }.getOrNull()
            if (cont.isActive) cont.resume(value) { _, _, _ -> }
        }
    }

private const val TAG = "ArticleWafUnlock"
