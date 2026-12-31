package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
private val SummaryExpandDuration = 300
private val SummaryExpandEasing = FastOutSlowInEasing
private val SummaryTapScale = 0.95f

private val CardRadius = 20.dp
private val ImageRadius = 16.dp

/** 三.2：已读卡片标题/副标题淡化的透明度（资讯/搜索/不感兴趣列表）。 */
private const val ReadDimAlpha = 0.45f

/**
 * 回顶程序化滚动专用轻量卡片：无 Swipe / Coil / Gateway；仅标题 + 占位封面，避免回顶动画期间重组重 item。
 */
@Composable
internal fun FeedCardScrollLite(
    title: String,
    isRead: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    cliId: String? = null,
    anchorKey: String? = null,
) {
    UnifiedCard(
        onClick = onClick,
        modifier = modifier.testTag("feed_item").feedCardTitleNode(anchorKey ?: cliId.orEmpty().removePrefix("article.card."), title),
        cliId = cliId,
        anchorKey = anchorKey,
        animateContentSize = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(RoundedCornerShape(ImageRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            val readAlpha = if (isRead) ReadDimAlpha else 1f
            DisplayText(
                text = title,
                kind = DisplayTextKind.Title,
                precomputed = true,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 100.dp)
                    .graphicsLayer { alpha = readAlpha },
            )
        }
    }
}

