package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 列表卡片与内容页「播客」「收藏」标签间距 */
private val ReadFavoriteTagSpacing = 6.dp

/**
 * 统一的「播客」「收藏」标签组件，用于列表卡片与资讯内容页。
 * 三.1：移除「已读」标签——已读状态改由卡片标题/副标题淡化表意（见 FeedCard），不再用独立标签。
 * 向量化数据仍参与检索与预向量化逻辑，仅不再在卡片上展示「向量化」标签。
 */
@Composable
@SuppressLint("ModifierParameter")
fun ReadFavoriteTags(
    isFavorited: Boolean,
    isHasPodcast: Boolean = false,
    modifier: Modifier = Modifier,
    label: String = "readFavoriteTags",
    leadingTag: String? = null,
) {
    val lead = leadingTag?.trim().orEmpty()
    UnifiedAnimatedVisibility(
        visible = isHasPodcast || isFavorited || lead.isNotEmpty(),
        modifier = modifier,
        label = label
    ) {
        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReadFavoriteTagSpacing)
        ) {
            if (lead.isNotEmpty()) {
                UnifiedTag(
                    text = lead,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (isHasPodcast) {
                UnifiedTag(
                    text = "播客",
                    leadingIcon = Icons.HearFilled,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (isFavorited) {
                UnifiedTag(
                    text = "收藏",
                    leadingIcon = Icons.Default.Star,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
