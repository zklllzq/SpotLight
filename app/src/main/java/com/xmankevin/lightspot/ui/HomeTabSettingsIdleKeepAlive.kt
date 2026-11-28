package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import kotlinx.coroutines.delay

/**
 * 资讯 TAB 空闲后预挂设置层，把 first_compose 挪出点击当帧。
 * 不得在 Displayed / 首页首帧跑。禁止 skip-C、禁止离屏 rasterize 进首页 Backdrop。
 */
@Composable
fun HomeTabSettingsIdleKeepAlive(
    selectedTab: Int,
    settingsTabKeepAlive: Boolean,
    onKeepAlive: () -> Unit,
) {
    LaunchedEffect(selectedTab, settingsTabKeepAlive) {
        if (settingsTabKeepAlive || selectedTab != 0) return@LaunchedEffect
        if (!ColdStartWorkPolicy.shouldIdleKeepAliveSettingsTabLayer()) return@LaunchedEffect
        val frames = ColdStartWorkPolicy.idleKeepAliveSettingsTabDeferFrames()
        val delayMs = ColdStartWorkPolicy.idleKeepAliveSettingsTabDelayMs()
        HomeTabTrace.i("settings_layer idle_keepalive_arm frames=$frames delayMs=$delayMs")
        repeat(frames) { withFrameNanos { } }
        delay(delayMs)
        if (selectedTab != 0 || settingsTabKeepAlive) return@LaunchedEffect
        onKeepAlive()
        HomeTabTrace.i("settings_layer idle_keepalive")
    }
}
