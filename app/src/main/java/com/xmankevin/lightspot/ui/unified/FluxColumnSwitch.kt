package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 子栏换页：旧页和新页同时按切栏目的行程走（56dp、缩放、回弹），不是先出完再进。
 * 方向用两个内容键在 [EntryAnchorStore] 里的垂直位置。
 */
private data class FluxColumnLeaving<T>(val value: T)

/** 换页位移。用普通变量在组合当帧写好，绘制读这个数，避免状态晚一帧时新页先停在终点上。 */
private class FluxColumnTravelStore {
    var enter = 0f
    var exit = 0f
    var holdEnter = false
}

@Composable
fun <T> FluxColumnSwitch(
    targetState: T,
    contentKey: (T) -> Any?,
    modifier: Modifier = Modifier,
    /** 右栏整组换 L2 时，这次换页按两个 L2 入口的上下方向走，不按本层两页各自的入口。 */
    group: FluxPaneGroupLeaveCoordinator? = null,
    content: @Composable (T) -> Unit,
) {
    val key = contentKey(targetState)
    var shown by remember { mutableStateOf(targetState) }
    var shownKey by remember { mutableStateOf(key) }
    var leaving by remember { mutableStateOf<FluxColumnLeaving<T>?>(null) }
    var fromBelow by remember { mutableStateOf(true) }
    var enterShift by remember { mutableFloatStateOf(0f) }
    var exitShift by remember { mutableFloatStateOf(0f) }
    var generation by remember { mutableIntStateOf(0) }
    val travel = remember { FluxColumnTravelStore() }
    if (shownKey != key) {
        val previousY = (shownKey as? String)?.let { EntryAnchorStore.centerY(it) }
        val nextY = (key as? String)?.let { EntryAnchorStore.centerY(it) }
        val groupFromBelow = group?.consumeDirection()
        if (groupFromBelow != null) {
            fromBelow = groupFromBelow
        } else if (previousY != null && nextY != null) {
            fromBelow = com.xmankevin.lightspot.core.motion.childPaneEntersFromBelow(previousY, nextY)
        }
        leaving = FluxColumnLeaving(shown)
        shown = targetState
        shownKey = key
        // 同一帧就摆到行程起点。等动画时钟再写，会先把新页画在终点上闪一下。
        val start = if (fromBelow) 1f else -1f
        travel.enter = start
        travel.exit = 0f
        travel.holdEnter = true
        enterShift = start
        exitShift = 0f
        generation++
    } else if (shown != targetState) {
        // 同一条目的收藏等字段变了，键没变，不能继续拿旧对象。
        shown = targetState
    }
    val ticket = generation
    val leaveDown = fromBelow
    LaunchedEffect(ticket) {
        if (ticket == 0) return@LaunchedEffect
        enterShift = travel.enter
        exitShift = travel.exit
        travel.holdEnter = false
        val spec = columnSwitchSpec()
        val exitTo = if (leaveDown) -1f else 1f
        coroutineScope {
            launch {
                animate(enterShift, 0f, animationSpec = spec) { value, _ ->
                    if (ticket == generation) enterShift = value
                }
            }
            launch {
                animate(exitShift, exitTo, animationSpec = spec) { value, _ ->
                    if (ticket == generation) exitShift = value
                }
            }
        }
        if (ticket == generation) leaving = null
    }
    Box(modifier) {
        val outgoing = leaving
        if (outgoing != null) {
            // 旧页盖在新页上面再淡掉，渐隐才看得见。新页若一开始就不透明，旧页会被盖住。
            Box(Modifier.fillMaxSize().zIndex(2f).fluxColumnTravel(exitShift)) {
                content(outgoing.value)
            }
        }
        Box(
            Modifier.fillMaxSize().zIndex(1f).fluxColumnTravel(
                if (travel.holdEnter) travel.enter else enterShift,
            ),
        ) {
            content(shown)
        }
    }
}

private fun Modifier.fluxColumnTravel(shift: Float): Modifier = fluxColumnTravelBy { shift }

/** 和切栏目同一套：56dp、缩放到 0.96、透明度跟着行程走。[shift] 在绘制时读，行程不触发重组。 */
internal fun Modifier.fluxColumnTravelBy(shift: () -> Float): Modifier = graphicsLayer {
    val s = shift()
    if (s == 0f) return@graphicsLayer
    val pose = FluxFrameMotionPolicy.tabPose(s, vertical = true)
    translationY = pose.travelDp.dp.toPx()
    scaleX = pose.scale
    scaleY = pose.scale
    // 行程越大越淡。旧页离开时必须渐隐，不能只平移。
    this.alpha = (1f - kotlin.math.abs(s)).coerceIn(0f, 1f)
}
