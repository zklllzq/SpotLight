package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** 加载标签的固定宽度，容下三个依次起伏的圆点。 */
val UnifiedLoadingTagWidth = 88.dp

/**
 * 标签流：间距与顶栏 chip 相同，不裁子级，按压和投影可以穿出去。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedTagFlow(
    modifier: Modifier = Modifier,
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().graphicsLayer { clip = false },
        horizontalArrangement = Arrangement.spacedBy(TopBarFilterChipSpacing),
        verticalArrangement = Arrangement.spacedBy(TopBarFilterChipSpacing),
        content = content,
    )
}

/**
 * 加载中的大标签。圆点画在标签上，不写进文案，避免三个句点被收成一个省略号。
 */
@Composable
fun UnifiedLoadingTag(
    phase: State<Float>,
    modifier: Modifier = Modifier,
    width: Dp? = UnifiedLoadingTagWidth,
) {
    val sized = if (width != null) modifier.width(width) else modifier
    Box(
        modifier = sized.graphicsLayer { clip = false },
        contentAlignment = Alignment.Center,
    ) {
        UnifiedTag(
            text = " ",
            modifier = Modifier.fillMaxWidth(),
            size = UnifiedTagSize.Large,
            selected = false,
            fillCell = true,
            displayOnly = true,
        )
        UnifiedEllipsisDots(phase)
    }
}

@Composable
internal fun UnifiedEllipsisDots(phase: State<Float>) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        horizontalArrangement = Arrangement.spacedBy(UnifiedEllipsisDotGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(UnifiedEllipsisDotCount) { index ->
            Box(
                Modifier
                    .size(UnifiedEllipsisDotSize)
                    .graphicsLayer {
                        val hump = unifiedEllipsisHump(phase.value, index)
                        alpha = UnifiedEllipsisAlphaFloor + (1f - UnifiedEllipsisAlphaFloor) * hump
                        translationY = -UnifiedEllipsisBounce.toPx() * hump
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

/** 每个点在自己的窗口里走一次正弦起伏，错开后从左到右依次亮起并上跳。 */
private fun unifiedEllipsisHump(phase: Float, index: Int): Float {
    val shifted = phase - index * UnifiedEllipsisStagger
    val local = shifted - floor(shifted)
    if (local >= UnifiedEllipsisActiveWindow) return 0f
    return sin(local / UnifiedEllipsisActiveWindow * PI).toFloat()
}

private val UnifiedEllipsisDotSize = 5.dp
private val UnifiedEllipsisDotGap = 5.dp
private val UnifiedEllipsisBounce = 3.dp
private const val UnifiedEllipsisDotCount = 3
private const val UnifiedEllipsisStagger = 0.16f
private const val UnifiedEllipsisActiveWindow = 0.5f
private const val UnifiedEllipsisAlphaFloor = 0.28f
