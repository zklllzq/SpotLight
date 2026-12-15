package com.xmankevin.lightspot.ui.business

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * 加载中占位：带轻微闪烁动效的盒子，用于文章大图等场景。
 */
@Composable
fun ShimmerPlaceholder(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val alpha = infinite.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerAlpha"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // 透明度只在自己的层里读。占位常挂在长正文里，组合期读会每帧把整篇正文重画。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = alpha.value }
                .background(Color.White)
        )
    }
}

/**
 * 图片加载中占位：在图片区域中央显示加载动效图标。用于文章内容内图片与全屏预览。
 * @param useShimmer 为 true 时底层使用 [ShimmerPlaceholder]；为 false 时使用 [backgroundColor] 纯色
 * @param backgroundColor 纯色模式下的背景色（如全屏黑底传 Black）
 * @param loadingIndicatorColor 中央进度圈颜色；为 null 时使用主题 primary
 */
@Composable
fun ImageLoadingPlaceholder(
    modifier: Modifier = Modifier,
    useShimmer: Boolean = true,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    loadingIndicatorColor: Color? = null
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (useShimmer) {
            ShimmerPlaceholder(
                modifier = Modifier.fillMaxSize(),
                backgroundColor = backgroundColor
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // 转圈每帧重画，放进自己的层，不把外面的正文一起标脏。
            CircularProgressIndicator(
                modifier = Modifier.size(32.dp).graphicsLayer(),
                strokeWidth = 2.dp,
                color = loadingIndicatorColor ?: MaterialTheme.colorScheme.primary
            )
        }
    }
}
