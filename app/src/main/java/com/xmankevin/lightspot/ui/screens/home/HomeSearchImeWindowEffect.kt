package com.xmankevin.lightspot.ui.screens.home

import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/**
 * 顶栏搜索获焦时禁止窗口随 IME 缩短，避免资讯列表被垫高跳动。
 * 列表跟手改由 [HomeFeedLazySection] 的 IME 底 inset。
 */
@Composable
fun HomeSearchImeWindowEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        if (!enabled) {
            return@DisposableEffect onDispose { }
        }
        val window = run {
            var ctx = view.context
            while (ctx is ContextWrapper) {
                if (ctx is android.app.Activity) return@run ctx.window
                ctx = ctx.baseContext
            }
            null
        }
        if (window == null) {
            return@DisposableEffect onDispose { }
        }
        val previous = window.attributes.softInputMode
        window.setSoftInputMode(
            (previous and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
        )
        onDispose { window.setSoftInputMode(previous) }
    }
}
