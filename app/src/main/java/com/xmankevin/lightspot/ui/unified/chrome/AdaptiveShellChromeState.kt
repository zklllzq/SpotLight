package com.xmankevin.lightspot.ui.unified.chrome
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * 横屏 L 形顶栏 + Rail 的共享状态：由子页写入、由 [AdaptiveScaffold] 读取。
 * 不可用 CompositionLocal 自子向父传递（Compose 只向下），须用可变状态对象。
 *
 * 同步注册 [activeTopBarBackdrop] / [activePageContentBackdrop]，供根级
 * Menu / Panel overlay（不在 AdaptiveScaffold 子树内）采样。
 *
 * **方向戳**：所有采样源注册时写入 [chromeOrientation]；捕获方须
 * [shellChromeMatchingOrientation] 过滤，禁止横屏→竖屏后仍用旧 LayerBackdrop（坐标/子树已废）。
 */
class AdaptiveShellChromeState {
    var blendTopBarWithNavigationRail by mutableStateOf(false)
    var measuredTopBarHeight by mutableStateOf(0.dp)
    /** 当前已注册 chrome 对应的 [Configuration.orientation]。 */
    var chromeOrientation by mutableIntStateOf(Configuration.ORIENTATION_UNDEFINED)
    /**
     * 菜单采样源（页/本栏列表 + 顶栏 chrome）。可为 Combined。
     */
    var activeTopBarBackdrop by mutableStateOf<com.kyant.backdrop.Backdrop?>(null)
    /** 脚手架页内容 [LayerBackdrop]。 */
    var activePageContentBackdrop by mutableStateOf<LayerBackdrop?>(null)
    /**
     * 竖屏全屏 overlay（[PortraitForegroundPageCaptureHost]）注册的前台 Page 源。
     * 非空时 Dialog/Panel 须优先于此，禁止再采 [activePageContentBackdrop]（被盖住的 Tab 底层）。
     */
    var activeForegroundPageContentBackdrop by mutableStateOf<LayerBackdrop?>(null)
    /** 前台源正在盖住页面时才为真。预挂但没盖住时菜单不得采它。 */
    var foregroundPageCoversContent by mutableStateOf(false)
}

/** shell 注册源与当前方向一致时才返回，否则 null（防旋转后采到废节点）。 */
internal fun AdaptiveShellChromeState.shellChromeMatchingOrientation(
    currentOrientation: Int,
): AdaptiveShellChromeState? =
    takeIf { chromeOrientation == currentOrientation }

val LocalAdaptiveShellChromeState = staticCompositionLocalOf<AdaptiveShellChromeState?> { null }
