package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import java.util.concurrent.atomic.AtomicInteger

/**
 * 分割线松手代际（来源 [AdaptivePaneDragSession.idleEpoch]），由 `ProvideHomeTabPagerLocals` 下发。
 * 资讯/播客卡订阅本值做宽高 flush，禁止每张卡在 Lazy 进出时登记/注销松手回调。
 */
val LocalPaneDragIdleEpoch = compositionLocalOf { 0 }

@Composable
internal fun FlushLiveSizeAfterPaneDragIdle(
    liveWidthPx: AtomicInteger,
    liveHeightPx: AtomicInteger,
    apply: (widthPx: Int, heightPx: Int) -> Unit,
) {
    val epoch = LocalPaneDragIdleEpoch.current
    // 竖屏资讯列表 epoch 恒为 0：禁止每张卡进 Lazy 都启 LaunchedEffect 协程。
    if (epoch <= 0) return
    LaunchedEffect(epoch) {
        val widthPx = liveWidthPx.get()
        val heightPx = liveHeightPx.get()
        if (widthPx > 0 || heightPx > 0) apply(widthPx, heightPx)
    }
}
