package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember

/**
 * 冻结窗内重录一帧：[trigger] 每翻 true 一次（正文开始收回）就要一帧重录，
 * 收回落到卡片当前静止态（点开那帧录的是按下态）。已录到第几次只在 draw 里记，不是 Snapshot state。
 */
class HomeSnapshotReseedGate {
    private val requested = mutableIntStateOf(0)
    private val seeded = intArrayOf(0)

    fun request() {
        requested.intValue++
    }

    /** draw 里读：读了就订阅重绘。 */
    fun pending(): Boolean = requested.intValue != seeded[0]

    /** 本帧已录（或无需冻结）：请求作数。 */
    fun consume() {
        seeded[0] = requested.intValue
    }
}

@Composable
fun rememberHomeSnapshotReseedGate(trigger: Boolean): HomeSnapshotReseedGate {
    val gate = remember { HomeSnapshotReseedGate() }
    LaunchedEffect(trigger) { if (trigger) gate.request() }
    return gate
}

/**
 * MainActivity [homeSnapshotLayer] 绘制模式。
 *
 * 正常列表滚动须 [DirectDraw]（禁止每帧 record+drawLayer 双次全屏离屏绘制）。
 * 文章/面板 blur 冻结窗：[BlitOnly] 只 blit 已录纹理；进入冻结窗首帧或尺寸不匹配时 [RecordThenBlit] 灌一帧。
 */
enum class HomeSnapshotDrawMode {
    DirectDraw,
    RecordThenBlit,
    BlitOnly,
}

/**
 * @param wantBlit 文章覆盖 / 转场 freeze / 面板弹窗 backdrop blur 等需要快照层
 * @param layerMatches GraphicsLayer 尺寸已与当前绘制区一致
 * @param wasWantBlit 上一帧是否已在 blit/freeze 窗（用于进入窗灌帧）
 * @param reseed 冻结窗内要求重录一帧：正文开始收回时，快照还停在点开那一帧（卡片按下态），
 *   收回须落到卡片当前静止态上
 */
internal fun resolveHomeSnapshotDrawMode(
    wantBlit: Boolean,
    layerMatches: Boolean,
    wasWantBlit: Boolean,
    reseed: Boolean = false,
): HomeSnapshotDrawMode = when {
    !wantBlit -> HomeSnapshotDrawMode.DirectDraw
    !layerMatches || !wasWantBlit || reseed -> HomeSnapshotDrawMode.RecordThenBlit
    else -> HomeSnapshotDrawMode.BlitOnly
}
