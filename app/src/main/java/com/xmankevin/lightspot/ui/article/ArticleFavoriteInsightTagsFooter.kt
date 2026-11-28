package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedTagWithVisibilityAnimation

/** 文章页「AI 收藏」卡 footer：收藏标签流式排布（首帧可选逐枚出现动画）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoriteInsightTagsFooter(
    tags: List<String>,
    animateTagAppearances: Boolean,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.take(10).forEach { tag ->
            key(tag) {
                if (animateTagAppearances) {
                    UnifiedTagWithVisibilityAnimation(key = tag) {
                        UnifiedTag(
                            text = tag,
                            size = UnifiedTagSize.Normal,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                } else {
                    UnifiedTag(
                        text = tag,
                        size = UnifiedTagSize.Normal,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
