package com.xmankevin.lightspot.ui.unified.glass
/**
 * 独立 VRI 浮层（Dialog / Panel / Menu）方案 C Backdrop 解析：显式捕获 → 页内容 → shell 全页，
 * 独立浮层不按页内自采样规则丢弃注入的页 Backdrop。页内 chrome 采样解析见 [LiquidGlassBackdrop.kt]。
 */

import androidx.compose.runtime.Composable
import com.kyant.backdrop.Backdrop
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.hdr.withHdrGlassSampleBackdrops

/**
 * 独立 VRI 浮层（Dialog / Panel）方案 C Backdrop 解析（纯逻辑，供单测）。
 *
 * - Dialog/Panel：**必须**走 Backdrop（显式页捕获 / [pageContent] / [shellPage]），**禁止**为逼对齐 B 而返回 null 再回落 Haze。
 * - Menu 等：显式优先，再 pageContent / shell。
 */
internal fun resolveIndependentOverlayBackdropFrom(
    style: LiquidGlassSolutionCStyle,
    explicit: Backdrop?,
    pageContent: Backdrop?,
    shellPage: Backdrop?,
): Backdrop? {
    if (style == LiquidGlassSolutionCStyle.Dialog ||
        style == LiquidGlassSolutionCStyle.Panel
    ) {
        return explicit ?: pageContent ?: shellPage
    }
    return explicit ?: pageContent ?: shellPage
}

/**
 * 独立 VRI 浮层（Dialog / Panel）方案 C Backdrop 解析。
 *
 * Kyant [LayerBackdrop] 不能在独立 VRI 内「凭空」采到 Activity 像素；须由调用方传入
 * Activity 侧已捕获的页 [LayerBackdrop]（Panel 的 rootPageContentBackdrop /
 * DialogWindowHost 注入的 [LocalPageContentBackdrop]）。
 *
 * **铁律**：方案 C 背板 blur **禁止**回落 Haze；无 Backdrop 时由绘制层走纯 tint，不得 [hazeEffect]。
 *
 * **跨 VRI 采样**：Dialog/Panel 的 CompositionLocal 常仍继承 Activity 的
 * [LocalInsidePageBackdropSource]=true，但绘制已不在 page [layerBackdrop] 子树。
 * 此时必须保留注入的页 Backdrop，禁止 [sanitizeBackdropAgainstSelfSample] 当自采样清掉
 * （否则方案 C 背板无 blur，仅剩 tint）。
 */
@Composable
internal fun resolveIndependentOverlayBackdrop(
    explicit: Backdrop? = null,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Dialog,
): Backdrop? {
    val independentOverlay = isIndependentOverlayBackdropContext(
        overlayChromeHost = LocalOverlayChromeHost.current,
        style = style,
    )
    val safeExplicit = if (independentOverlay) {
        explicit
    } else {
        sanitizeBackdropAgainstSelfSample(explicit)
    }
    if (!independentOverlay &&
        LocalInsidePageBackdropSource.current &&
        safeExplicit == null
    ) {
        // 页源内且非独立浮层：禁止硬采 page（自采样）
        return null
    }
    val page = if (independentOverlay) {
        LocalPageContentBackdrop.current
    } else {
        LocalPageContentBackdrop.current?.let { sanitizeBackdropAgainstSelfSample(it) }
    }
    val shellPage = if (independentOverlay) {
        LocalAdaptiveShellChromeState.current?.activePageContentBackdrop
    } else {
        LocalAdaptiveShellChromeState.current?.activePageContentBackdrop
            ?.let { sanitizeBackdropAgainstSelfSample(it) }
    }
    return withHdrGlassSampleBackdrops(
        resolveIndependentOverlayBackdropFrom(
            style = style,
            explicit = safeExplicit,
            pageContent = page,
            shellPage = shellPage,
        ),
    )
}

/** Dialog/Panel 独立浮层：不按页内自采样规则丢弃注入的页 Backdrop。 */
internal fun isIndependentOverlayBackdropContext(
    overlayChromeHost: Boolean,
    style: LiquidGlassSolutionCStyle,
): Boolean = overlayChromeHost ||
    style == LiquidGlassSolutionCStyle.Dialog ||
    style == LiquidGlassSolutionCStyle.Panel
