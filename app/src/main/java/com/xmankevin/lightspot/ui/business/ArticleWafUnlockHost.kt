package com.xmankevin.lightspot.ui.business

import android.webkit.CookieManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalConfiguration
import com.xmankevin.lightspot.ui.unified.unifiedOverlayBelowTopBarDeadZone
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.article.ArticleWafUnlockCoordinator
import com.xmankevin.lightspot.ui.unified.UnifiedDialog

/**
 * MainActivity 同窗 WAF 宿主：订阅 [ArticleWafUnlockCoordinator.activeChallengeUrl]。
 *
 * 已知人机验证时直接升 [UnifiedDialog] contentFillViewport，禁止先挂 1dp 再拆挂。
 * 后台解锁仍裁在 1dp 盒内，禁止作为 overlay 兄弟铺满 Activity。
 * 用户打开的原文要按真实视口排版后再抽正文，WebView 铺满后移出屏幕，不盖住当前页。
 * 关闭弹窗走 [ArticleWafUnlockCoordinator.onVisibleChallengeClosed] 收 token 再交 Engine。
 */
@Composable
fun ArticleWafUnlockHost(modifier: Modifier = Modifier) {
    val activeUrl by ArticleWafUnlockCoordinator.activeChallengeUrl.collectAsStateWithLifecycle()
    val presentingPage by ArticleWafUnlockCoordinator.presentingPage.collectAsStateWithLifecycle()
    val visible by ArticleWafUnlockCoordinator.visibleHumanChallenge.collectAsStateWithLifecycle()
    val interstitialHtml by ArticleWafUnlockCoordinator.visibleChallengeHtml.collectAsStateWithLifecycle()
    val resolveTimeoutMs by ArticleWafUnlockCoordinator.activeResolveTimeoutMs.collectAsStateWithLifecycle()
    val url = activeUrl
    if (url == null) return

    fun closeVisibleChallenge() {
        val cookies = CookieManager.getInstance().getCookie(url)
        ArticleWafUnlockCoordinator.onVisibleChallengeClosed(url, cookies)
    }

    if (visible) {
        UnifiedDialog(
            onDismissRequest = { closeVisibleChallenge() },
            title = "完成源站验证",
            confirmText = "关闭",
            confirmIcon = Icons.Default.Close,
            showDismissButton = false,
            contentFillViewport = true,
            onConfirm = { closeVisibleChallenge() },
        ) {
            ArticleWafChallengeWebView(
                articleUrl = url,
                visible = true,
                interstitialHtml = interstitialHtml,
                resolveTimeoutMs = resolveTimeoutMs,
                userInitiated = true,
                onResolved = { html -> ArticleWafUnlockCoordinator.onWebViewResolved(url, html) },
                onFailed = { ArticleWafUnlockCoordinator.onWebViewFailed(url) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        val userOpened = ArticleWafUnlockCoordinator.isActiveUserInitiated()
        if (userOpened) {
            val screen = LocalConfiguration.current
            val pageModifier = if (presentingPage) {
                Modifier
                    .fillMaxSize()
                    .unifiedOverlayBelowTopBarDeadZone()
            } else {
                Modifier
                    .fillMaxSize()
                    .offset(y = screen.screenHeightDp.dp)
                    .alpha(0f)
            }
            Box(modifier.fillMaxSize()) {
                ArticleWafChallengeWebView(
                    articleUrl = url,
                    visible = presentingPage,
                    resolveTimeoutMs = resolveTimeoutMs,
                    userInitiated = true,
                    presentPage = presentingPage,
                    onNeedsVisible = { ArticleWafUnlockCoordinator.requestVisibleHumanChallenge(url) },
                    onResolved = { html -> ArticleWafUnlockCoordinator.onWebViewResolved(url, html) },
                    onFailed = { ArticleWafUnlockCoordinator.onWebViewFailed(url) },
                    modifier = pageModifier,
                )
            }
        } else {
            Box(
                modifier
                    .size(1.dp)
                    .clip(RectangleShape)
                    .alpha(0f),
            ) {
                ArticleWafChallengeWebView(
                    articleUrl = url,
                    visible = false,
                    resolveTimeoutMs = resolveTimeoutMs,
                    userInitiated = false,
                    onNeedsVisible = { ArticleWafUnlockCoordinator.requestVisibleHumanChallenge(url) },
                    onResolved = { html -> ArticleWafUnlockCoordinator.onWebViewResolved(url, html) },
                    onFailed = { ArticleWafUnlockCoordinator.onWebViewFailed(url) },
                    modifier = Modifier.size(1.dp),
                )
            }
        }
    }
}
