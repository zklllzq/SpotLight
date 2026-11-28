package com.xmankevin.lightspot.ui.unified
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 统一流式标签行：FlowRow 布局 + 可选横向滑动，标签尺寸/样式由 [content] 内 [UnifiedTag] 等统一控制。
 * 与关注主题设置页主题区域、搜索历史标签共用，和面板侧 `PagedFlowTagLayout` 共享基础排布逻辑。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun <T> UnifiedFlowTagRow(
    items: List<T>,
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    horizontalScrollEnabled: Boolean = false,
    content: @Composable (T) -> Unit
) {
    val scrollModifier = if (horizontalScrollEnabled) {
        Modifier.horizontalScroll(rememberScrollState())
    } else {
        Modifier
    }
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .then(scrollModifier),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
    ) {
        items.forEach { item ->
            androidx.compose.runtime.key(item) {
                content(item)
            }
        }
    }
}
