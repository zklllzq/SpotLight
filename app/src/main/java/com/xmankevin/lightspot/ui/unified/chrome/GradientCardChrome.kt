package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalOnGradientCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOnUnifiedCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
/** 渐变卡主色 brush（primary → tertiary）。 */
@Composable
fun rememberSummaryGradientBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
    ),
)

/**
 * 渐变卡容器：渐变背板只负责视觉，不再挂独立 LayerBackdrop。
 * 卡内按钮/标签走方案 C 材质、不 live 采样。
 */
@Composable
fun GradientCardChromeScope(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    gradient: Brush = rememberSummaryGradientBrush(),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    unifiedLiquidGlassPipelineActive()
    CompositionLocalProvider(
        LocalOnGradientCard provides true,
        LocalSkipNestedGlassSampling provides true,
        LocalInsidePageHazeSource provides false,
        LocalOnUnifiedCard provides false,
        LocalOverlayChromeHost provides false,
    ) {
        Box(modifier = modifier) {
            Box(
                Modifier
                    .matchParentSize()
                    .unifiedAntiAliasedClip(shape)
                    .background(gradient),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .graphicsLayer { clip = false }
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}
