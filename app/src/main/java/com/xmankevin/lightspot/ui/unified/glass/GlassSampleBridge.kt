package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.runtime.Composable
import com.kyant.backdrop.backdrops.LayerBackdrop

import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
/**
 * L1 GlassSampleSession 的 @Composable 桥接层。
 *
 * 读 CompositionLocal + shell 注册表，调 [GlassSampleSession.resolveHandles] 纯函数。
 */

/**
 * 经 Session 角色解析 LayerBackdrop。
 */
@Composable
internal fun resolveGlassSampleBackdrop(
    role: GlassSampleRole,
    insidePageSource: Boolean = LocalInsidePageHazeSource.current,
    overlayChromeHost: Boolean = LocalOverlayChromeHost.current,
    galleryBackdrop: LayerBackdrop? = null,
): LayerBackdrop? {
    val shell = LocalAdaptiveShellChromeState.current
    return GlassSampleSession.resolveHandles(
        role = role,
        marks = GlassSampleMarks(
            insidePageSource = insidePageSource,
            overlayChromeHost = overlayChromeHost,
        ),
        pageBackdrop = LocalPageContentBackdrop.current
            ?: shell?.activePageContentBackdrop,
        topBarBackdrop = LocalTopBarBackdrop.current
            ?: shell?.activeTopBarBackdrop as? LayerBackdrop,
        overlayBackdrop = LocalOverlayBackdrop.current,
        galleryBackdrop = galleryBackdrop,
    ).backdrop
}
