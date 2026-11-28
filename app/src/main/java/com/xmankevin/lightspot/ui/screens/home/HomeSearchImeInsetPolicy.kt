package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.ui.unit.Dp

/**
 * 首页搜索框在顶栏：IME 不得靠整窗 adjustResize 把列表垫高跳动（CUJ 80/81）。
 * 获焦后窗口 ADJUST_NOTHING，列表用 [WindowInsets.ime] 底 inset 跟手；
 * IME 出现时 navigationBars 掉 0 不得抽走列表 chrome 底留白。
 */
object HomeSearchImeInsetPolicy {
    fun shouldFollowImeBottomInset(searchFieldFocused: Boolean): Boolean = searchFieldFocused

    fun chromeBottomWhileIme(
        following: Boolean,
        current: Dp,
        frozen: Dp?,
    ): Dp {
        if (!following) return current
        val hold = frozen ?: current
        return if (current > hold) current else hold
    }
}
