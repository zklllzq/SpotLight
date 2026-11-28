package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

/**
 * [UnifiedCircleButton] 与 [UnifiedSearchField] 之间的系统过渡。
 * 收起时输入槽与圆钮同一位置、同一尺寸；展开时从圆钮长出，右缘一直连着圆钮，到位后再留出间距。
 * 头尾叠一段淡入淡出。延伸中裁切，完全展开后不裁，避免按压形变被切掉。
 * 调用方只喂展开状态、圆钮和输入框，不另写时长、透明度或矩形。
 */
@Composable
fun RowScope.UnifiedCircleFieldMorph(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
    circle: @Composable BoxScope.(Modifier) -> Unit,
    field: @Composable BoxScope.(Modifier) -> Unit,
) {
    val expandProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = UnifiedCircleFieldMorphDurationMs,
            easing = FastOutSlowInEasing,
        ),
        label = "circleFieldMorph",
    )
    val reveal = unifiedCircleFieldMorphFraction(expandProgress)
    val morphClips = unifiedCircleFieldMorphClips(expandProgress)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(TopBarHomeSearchRowHeight)
            .then(
                if (morphClips) {
                    Modifier.clipToBounds()
                } else {
                    Modifier.graphicsLayer { clip = false }
                },
            ),
    ) {
        val frame = unifiedCircleFieldMorphFrame(
            progress = expandProgress,
            rowWidth = maxWidth,
            buttonSize = TopBarHomeSearchRowHeight,
            gap = TopBarFilterChipSpacing,
        )
        if (reveal < 1f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer { alpha = 1f - reveal },
            ) {
                leading()
            }
        }
        circle(
            Modifier
                .align(Alignment.CenterEnd)
                .size(TopBarHomeSearchRowHeight),
        )
        if (expanded || reveal > 0.01f) {
            field(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = frame.left)
                    .width(frame.width.coerceAtLeast(1.dp))
                    .graphicsLayer { alpha = frame.alpha },
            )
        }
    }
}

/** 比圆钮图标溶解更长，才能看清圆钮和输入框的衔接。 */
const val UnifiedCircleFieldMorphDurationMs = 560

private const val UnifiedCircleFieldMorphFadeSpan = 0.42f

fun unifiedCircleFieldMorphFraction(progress: Float): Float = progress.coerceIn(0f, 1f)

/** 延伸过程中裁切；完全展开后不裁。 */
fun unifiedCircleFieldMorphClips(progress: Float): Boolean = progress < 0.999f

/** 叠在延伸上的透明度。展开前段渐显，收回末段渐隐。 */
fun unifiedCircleFieldMorphAlpha(progress: Float): Float {
    val p = unifiedCircleFieldMorphFraction(progress)
    val t = (p / UnifiedCircleFieldMorphFadeSpan).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 输入框矩形。进度 0 时与圆钮重合；进度 1 时在圆钮左侧，中间留 [gap]。
 * 右缘从圆钮右缘收到圆钮左缘再让出间距，中途一直和圆钮连着。
 */
fun unifiedCircleFieldMorphFrame(
    progress: Float,
    rowWidth: Dp,
    buttonSize: Dp,
    gap: Dp,
): UnifiedCircleFieldMorphFrame {
    val p = unifiedCircleFieldMorphFraction(progress)
    val originLeft = (rowWidth - buttonSize).coerceAtLeast(0.dp)
    val settledRight = (originLeft - gap).coerceAtLeast(0.dp)
    val left = lerp(originLeft, 0.dp, p)
    val right = lerp(rowWidth, settledRight, p)
    return UnifiedCircleFieldMorphFrame(
        left = left,
        width = (right - left).coerceAtLeast(0.dp),
        alpha = unifiedCircleFieldMorphAlpha(p),
    )
}

@Immutable
data class UnifiedCircleFieldMorphFrame(
    val left: Dp,
    val width: Dp,
    val alpha: Float,
)
