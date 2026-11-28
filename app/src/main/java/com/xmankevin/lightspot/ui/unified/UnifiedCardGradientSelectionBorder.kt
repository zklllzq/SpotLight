package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 与播客/资讯卡片选中态共用的渐变描边圆角 */
val UnifiedCardGradientSelectionBorderRadius = 20.dp
/** 选中描边宽度 */
val UnifiedCardGradientSelectionBorderWidth = 2.dp
/** 描边出现/消失动画时长 */
const val UnifiedCardGradientSelectionBorderAnimDurationMs = 320
private val UnifiedCardGradientSelectionBorderTween =
    tween<Float>(durationMillis = UnifiedCardGradientSelectionBorderAnimDurationMs, easing = FastOutSlowInEasing)

/**
 * 主题色渐变选中描边容器，播客卡片与横屏资讯 FeedCard 共用。
 *
 * @param selected 是否显示渐变描边
 * @param borderRadius 外层 clip 圆角，默认 20dp
 */
@Composable
fun UnifiedCardGradientSelectionBorder(
    selected: Boolean,
    modifier: Modifier = Modifier,
    borderRadius: Dp = UnifiedCardGradientSelectionBorderRadius,
    content: @Composable () -> Unit,
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary,
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    val gradientShape = RoundedCornerShape(borderRadius)
    val borderAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = UnifiedCardGradientSelectionBorderTween,
        label = "cardGradientBorderAlpha",
    )
    val borderPadding by animateDpAsState(
        targetValue = if (selected) UnifiedCardGradientSelectionBorderWidth else 0.dp,
        animationSpec = tween(
            durationMillis = UnifiedCardGradientSelectionBorderAnimDurationMs,
            easing = FastOutSlowInEasing,
        ),
        label = "cardGradientBorderPadding",
    )
    Box(modifier = modifier.fillMaxWidth().unifiedAntiAliasedClip(gradientShape)) {
        if (borderAlpha > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(gradientBrush)
                    .graphicsLayer { alpha = borderAlpha },
            )
        }
        Box(modifier = Modifier.padding(borderPadding).fillMaxWidth()) {
            content()
        }
    }
}
