package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedTagWithVisibilityAnimation
import com.xmankevin.lightspot.ui.unified.glassCardTagTint

/** 文章页「AI 收藏」卡 footer：收藏标签流式排布（首帧可选逐枚出现动画）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoriteInsightTagsFooter(
    tags: List<String>,
    animateTagAppearances: Boolean,
    contentColor: Color? = null,
) {
    if (tags.isEmpty()) return
    val container = contentColor?.let(::glassCardTagTint)
        ?: MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f)
    val foreground = contentColor ?: MaterialTheme.colorScheme.onSecondaryContainer
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.take(10).forEach { tag ->
            key(tag) {
                val label: @Composable () -> Unit = {
                    UnifiedTag(
                        text = tag,
                        size = UnifiedTagSize.Normal,
                        containerColor = container,
                        contentColor = foreground,
                        // 浮层已经在做前景过渡，静态标签不要再追一次动画。
                        displayOnly = contentColor != null,
                    )
                }
                if (animateTagAppearances) UnifiedTagWithVisibilityAnimation(key = tag) { label() }
                else label()
            }
        }
    }
}
