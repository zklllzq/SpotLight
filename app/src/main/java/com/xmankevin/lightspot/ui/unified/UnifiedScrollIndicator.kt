package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.chrome.topBarButtonFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarButtonFrostedScrim
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
import kotlin.math.roundToInt

internal fun scrollChromeTarget(luminance: Float, fallback: Color): Color = when {
    !luminance.isFinite() -> fallback
    luminance >= 0.5f -> Color.Black
    else -> Color.White
}

/** 同一阅读面只持有一份过渡，页码与其它浮层直接用同一帧的前景色。 */
@Composable
internal fun rememberScrollChromeColor(luminance: State<Float>): State<Color> {
    val fallback = MaterialTheme.colorScheme.onSurface
    val target by remember(luminance, fallback) {
        derivedStateOf { scrollChromeTarget(luminance.value, fallback) }
    }
    return androidx.compose.animation.animateColorAsState(
        targetValue = target,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "pdfScrollChrome",
    )
}

/** 滑块触控区宽；可见竖条贴其右侧。 */
private val ScrollThumbTouchWidth = 24.dp
private val ScrollThumbHeight = 48.dp
private val ScrollThumbBarWidth = 6.dp
private val ScrollThumbBarEndPadding = 6.dp
private const val ScrollThumbBarAlpha = 0.45f
private val ScrollIndicatorFadeSpec = tween<Float>(UnifiedContentFadeDurationMs, easing = FastOutSlowInEasing)

/** 停止滚动、松手后多久收起；与阅读器自带快速滚动一致。 */
const val UnifiedScrollIndicatorAutoHideMs = 1_300L

/**
 * 长内容的快速定位：竖向滑块 + 左侧页码胶囊，二者同高居中、一起沿轨道移动。
 * 胶囊是 [UnifiedCapsuleButton]，玻璃采样走页面已有采样层（须放在页面浮层里，不在采样源内）。
 * 按住胶囊或滑块上下拖动即定位，[onDrag] 给出 0..1 的目标比例；拖动期间胶囊按压形变由统一按钮自己完成。
 *
 * @param thumbFraction 当前比例，布局阶段读取，滚动时不重组本组件。
 * @param trackTopPx 轨道上沿（父容器坐标）。
 * @param trackBottomPx 轨道下沿（父容器坐标）。
 * @param trackCliId 轨道整段的命中挂号，命令行按比例拖动时据此换算终点。
 */
@Composable
fun BoxScope.UnifiedScrollIndicator(
    visible: Boolean,
    label: String,
    thumbFraction: () -> Float,
    trackTopPx: Int,
    trackBottomPx: Int,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    cliId: String? = null,
    trackCliId: String? = null,
    chromeColor: Color = MaterialTheme.colorScheme.onSurface,
    onIndicatorWidthChanged: ((Int) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val thumbHeightPx = with(density) { ScrollThumbHeight.roundToPx() }
    val travelPx = (trackBottomPx - trackTopPx - thumbHeightPx).coerceAtLeast(1)
    val latestFraction by rememberUpdatedState(thumbFraction)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val interaction = remember { MutableInteractionSource() }

    if (visible && trackCliId != null) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, trackTopPx) }
                .width(ScrollThumbTouchWidth)
                .height(with(density) { (trackBottomPx - trackTopPx).coerceAtLeast(0).toDp() })
                .unifiedHitIf(trackCliId),
        )
    }
    // 只渐显渐隐：位置跟着滚动走，出现/收起不得再带展开、收起的形变。
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset { IntOffset(0, trackTopPx + (latestFraction().coerceIn(0f, 1f) * travelPx).roundToInt()) },
        enter = fadeIn(ScrollIndicatorFadeSpec),
        exit = fadeOut(ScrollIndicatorFadeSpec),
        label = "UnifiedScrollIndicator",
    ) {
        // 退场仍在绘制，等真正卸载才释放采样避让区。
        DisposableEffect(onIndicatorWidthChanged) {
            onDispose { onIndicatorWidthChanged?.invoke(0) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .onSizeChanged { onIndicatorWidthChanged?.invoke(it.width) }
                .unifiedHitIf(cliId)
                .pointerInput(travelPx) {
                    var startFraction = 0f
                    var draggedPx = 0f
                    var press: PressInteraction.Press? = null
                    fun release(cancelled: Boolean) {
                        press?.let {
                            interaction.tryEmit(if (cancelled) PressInteraction.Cancel(it) else PressInteraction.Release(it))
                        }
                        press = null
                        latestOnDragEnd()
                    }
                    detectVerticalDragGestures(
                        onDragStart = { at: Offset ->
                            startFraction = latestFraction().coerceIn(0f, 1f)
                            draggedPx = 0f
                            press = PressInteraction.Press(at).also { interaction.tryEmit(it) }
                            latestOnDragStart()
                        },
                        onDragEnd = { release(cancelled = false) },
                        onDragCancel = { release(cancelled = true) },
                    ) { change, dy ->
                        change.consume()
                        draggedPx += dy
                        latestOnDrag((startFraction + draggedPx / travelPx).coerceIn(0f, 1f))
                    }
                },
        ) {
            CompositionLocalProvider(LocalTopBarButtonFrostedScrim provides topBarButtonFrostedScrimAlpha()) {
                UnifiedCapsuleButton(
                    onClick = {},
                    text = label,
                    textColor = chromeColor,
                    clickHandledByParent = true,
                    interactionSource = interaction,
                    // 玻璃走和刷新胶囊同一条顶栏路径。浮动投影在白页上会透出一块重阴影，刷新胶囊的投影落在顶栏上，这里不画。
                    useShadow = false,
                )
            }
            Box(
                modifier = Modifier.size(ScrollThumbTouchWidth, ScrollThumbHeight),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = ScrollThumbBarEndPadding)
                        .size(ScrollThumbBarWidth, ScrollThumbHeight)
                        .background(
                            chromeColor.copy(alpha = ScrollThumbBarAlpha),
                            RoundedCornerShape(percent = 50),
                        ),
                )
            }
        }
    }
}
