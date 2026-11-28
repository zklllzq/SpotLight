package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.xmankevin.lightspot.ui.unified.LocalHomeFeedSkipInitialListAnimations

internal const val HomeTabFirstMountSnapFrames = 3

/**
 * 播客 / 设置首次进树：真正选中并开始绘制前，跳过列表高度/位移动画。
 * 空闲预挂若在 skip-draw 下提前打开 [animateContentSize]，设置卡会被收成 0 高，只剩组标签。
 * 不关玻璃、不关按压形变。换页本身由底栏当帧 [onItemSelected]，不在这里推迟。
 */
@Composable
fun ProvideFirstTabMountSnap(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    var skip by remember { mutableStateOf(true) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        HomeTabTrace.i("first_mount_snap start frames=$HomeTabFirstMountSnapFrames")
        repeat(HomeTabFirstMountSnapFrames) { withFrameNanos { } }
        skip = false
        HomeTabTrace.i("first_mount_snap end")
    }
    CompositionLocalProvider(LocalHomeFeedSkipInitialListAnimations provides skip) {
        content()
    }
}
