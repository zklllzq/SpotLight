package com.xmankevin.lightspot.ui.unified.icon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 调试页 Live Photo 图标（实心圆点 + 两圈虚线环）。全屏播放钮必须抄本实现，禁止播放三角。
 */
@Composable
fun LivePhotoBadgeIcon(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = Color.White,
) {
    Canvas(modifier.size(size)) {
        val stroke = size.toPx() * 0.07f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(stroke * 1.6f, stroke * 1.1f), 0f)
        drawCircle(color = color, radius = this.size.minDimension * 0.16f, center = center)
        drawCircle(
            color = color,
            radius = this.size.minDimension * 0.32f,
            center = center,
            style = Stroke(width = stroke, cap = StrokeCap.Round, pathEffect = dash),
        )
        drawCircle(
            color = color,
            radius = this.size.minDimension * 0.46f,
            center = center,
            style = Stroke(width = stroke, cap = StrokeCap.Round, pathEffect = dash),
        )
    }
}
