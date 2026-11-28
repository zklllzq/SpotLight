package com.xmankevin.lightspot.ui.article

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.business.ImageLoadingPlaceholder
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs

@Composable
internal fun ArticleImageBlockPlaceholder(modifier: Modifier = Modifier) {
    ImageLoadingPlaceholder(
        modifier = modifier.fillMaxSize(),
        useShimmer = true,
    )
}

@Composable
internal fun ArticleImageBlockLoadingIndicator(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(UnifiedContentFadeDurationMs, easing = FastOutSlowInEasing),
        label = "articleImageLoadingAlpha",
    )
    if (alpha <= 0.01f) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 2.dp,
        )
    }
}
