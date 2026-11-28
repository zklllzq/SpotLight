package com.xmankevin.lightspot.ui.unified.fade

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.BlendMode

/** 与统一面板浮层宿主相同：淡出内容，露出底下的背景，不铺一条纯色挡带。 */
fun Modifier.fadeVerticalEdgesToBackground(fade: Dp = 16.dp): Modifier = this
    .graphicsLayer {
        clip = false
        compositingStrategy = CompositingStrategy.Offscreen
    }
    .drawWithContent {
        drawContent()
        val band = fade.toPx().coerceAtMost(size.height)
        if (band <= 0f) return@drawWithContent
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                1f to Color.Black,
                startY = 0f,
                endY = band,
            ),
            size = androidx.compose.ui.geometry.Size(size.width, band),
            blendMode = BlendMode.DstIn,
        )
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black,
                1f to Color.Transparent,
                startY = size.height - band,
                endY = size.height,
            ),
            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - band),
            size = androidx.compose.ui.geometry.Size(size.width, band),
            blendMode = BlendMode.DstIn,
        )
    }
