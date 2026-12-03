package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.ui.theme.cardEntryFill
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore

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

/**
 * [articleCoversHome] 时主题变了（卡片底色随之变），冻住的首页快照和收回终点色都还是旧主题：
 * 重录一帧，并只换收回终点色。
 */
@Composable
fun rememberHomeSnapshotReseedGate(trigger: Boolean, articleCoversHome: Boolean): HomeSnapshotReseedGate {
    val gate = remember { HomeSnapshotReseedGate() }
    LaunchedEffect(trigger) { if (trigger) gate.request() }
    val themeCardFill = cardEntryFill()
    var seenThemeCardFill by remember { mutableStateOf(themeCardFill) }
    LaunchedEffect(themeCardFill, articleCoversHome) {
        if (seenThemeCardFill != themeCardFill && articleCoversHome) {
            gate.request()
            FluxGrowOriginStore.replaceFillOnly(themeCardFill)
        }
        seenThemeCardFill = themeCardFill
    }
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
