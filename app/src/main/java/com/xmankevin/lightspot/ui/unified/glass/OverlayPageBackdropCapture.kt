package com.xmankevin.lightspot.ui.unified.glass

import com.xmankevin.lightspot.ui.unified.UnifiedHostHookStore
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.shellChromeMatchingOrientation

/**
 * 面板打开瞬间在调用方 CompositionLocal 树内捕获页 Backdrop（与 Dialog 同源优先级）。
 */
@Composable
internal fun resolvePanelPageBackdropCaptureAtCallSite(): LayerBackdrop? =
    resolveDialogPageBackdropCaptureAtCallSite()

/**
 * 弹窗在打开瞬间捕获的页 Backdrop（纯函数，供单测）。
 *
 * **铁律**：
 * 1. 竖屏前台 overlay（[activeForegroundPageContentBackdrop] / Host 注入的 local）优先——
 *    否则会采到 Scaffold 里被盖住的「上一级」Tab。
 * 2. 无前台时：local（Scaffold 内）→ shell Scaffold 全页——横屏父子级正确路径。
 * 3. **禁止** TopBar / MenuSample。
 */
internal fun resolveDialogPageBackdropCapture(
    foregroundPageBackdrop: LayerBackdrop?,
    localPageBackdrop: LayerBackdrop?,
    shellPageBackdrop: LayerBackdrop?,
    /** 前台层预挂着但没盖住页面时为假：这时跳过它。 */
    foregroundCoversPage: Boolean = foregroundPageBackdrop != null,
): LayerBackdrop? = selectMenuPageBackdrop(
    foreground = foregroundPageBackdrop,
    foregroundCoversPage = foregroundCoversPage,
    localPage = localPageBackdrop,
    shellPage = shellPageBackdrop,
)

/**
 * 预挂层可以继续录，但没盖住页面时菜单不得采它。
 * [recordsSource] 为真表示这层采样源仍在；[coversPage] 为真才把它登记成前台页。
 */
internal fun shouldPublishForegroundPageBackdrop(
    recordsSource: Boolean,
    coversPage: Boolean,
): Boolean = recordsSource && coversPage

internal fun <T> selectMenuPageBackdrop(
    foreground: T?,
    foregroundCoversPage: Boolean,
    localPage: T?,
    shellPage: T?,
): T? {
    val front = if (foregroundCoversPage) foreground else null
    return front ?: localPage ?: shellPage
}

/**
 * 无前台字段时的双参形式：local（当前树）优先于 shell Scaffold，避免 shell 盖住 Host local。
 */
internal fun resolveDialogPageBackdropCapture(
    shellPageBackdrop: LayerBackdrop?,
    localPageBackdrop: LayerBackdrop?,
): LayerBackdrop? = resolveDialogPageBackdropCapture(
    foregroundPageBackdrop = null,
    localPageBackdrop = localPageBackdrop,
    shellPageBackdrop = shellPageBackdrop,
)

/**
 * 弹窗打开瞬间在调用方 CompositionLocal 树内捕获页 Backdrop。
 */
@Composable
internal fun resolveDialogPageBackdropCaptureAtCallSite(): LayerBackdrop? {
    val orientation = LocalConfiguration.current.orientation
    val shell = LocalAdaptiveShellChromeState.current
        ?.shellChromeMatchingOrientation(orientation)
    val foreground = shell?.activeForegroundPageContentBackdrop
    val localPage = LocalPageContentBackdrop.current
    val shellPage = shell?.activePageContentBackdrop
    val captured = resolveDialogPageBackdropCapture(
        foregroundPageBackdrop = foreground,
        localPageBackdrop = localPage,
        shellPageBackdrop = shellPage,
        foregroundCoversPage = shell?.foregroundPageCoversContent == true,
    )
    if (UnifiedHostHookStore.debugDiagnostics) {
        android.util.Log.d(
            "UniDialogFix",
            "backdropCapture orientation=$orientation " +
                "foreground=${foreground != null} localPage=${localPage != null} " +
                "shellPage=${shellPage != null} " +
                "picked=${when {
                    captured === foreground -> "foreground"
                    captured === localPage -> "localPage"
                    captured === shellPage -> "shellPage"
                    captured == null -> "null"
                    else -> "other"
                }} shellOrientMatch=${shell != null}",
        )
    }
    return captured
}
