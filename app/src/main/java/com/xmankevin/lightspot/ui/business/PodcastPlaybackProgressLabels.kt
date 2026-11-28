package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.util.display.DisplayTextKind
/** 进度条下方左侧：倒计时期间显示「N 秒后自动续播」，否则显示已播时长。 */
@Composable
fun PodcastPlaybackElapsedLabel(
    autoContinueCountdownSec: Int?,
    elapsedMs: Long,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
) {
    if (autoContinueCountdownSec != null) {
        DisplayText(
            text = "${autoContinueCountdownSec} 秒后自动续播",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    } else {
        DisplayText(
            text = formatPodcastPlaybackDuration(elapsedMs),
            kind = DisplayTextKind.Raw,
            style = MaterialTheme.typography.labelMedium,
            color = if (isDragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = modifier,
        )
    }
}

@Composable
fun PodcastPlaybackTotalDurationLabel(
    totalMs: Long,
    modifier: Modifier = Modifier,
) {
    DisplayText(
        text = formatPodcastPlaybackDuration(totalMs),
        kind = DisplayTextKind.Raw,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * 播客主播放键：倒计时期间为红色停止键；否则为播放/暂停。
 * @param large 全屏页主键 scale 1.2。
 */
@Composable
fun PodcastPrimaryTransportButton(
    isPlaying: Boolean,
    autoContinueCountdownSec: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    cliId: String = "podcast.transport.play",
) {
    val visual = resolvePodcastPrimaryTransportVisual(
        PlaybackState(
            isPlaying = isPlaying,
            autoContinueCountdownSec = autoContinueCountdownSec,
        ),
    )
    val containerColor = if (visual.useErrorContainer) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val iconButton = @Composable {
        UnifiedCircleButton(
            onClick = onClick,
            icon = visual.imageVector,
            contentDescription = visual.contentDescription,
            containerColor = containerColor,
            iconTint = Color.White,
            cliId = cliId,
        )
    }
    val sizeScale = if (large) 1.2f else 1f
    Box(
        modifier = modifier.graphicsLayer {
            scaleX = sizeScale
            scaleY = sizeScale
        },
        contentAlignment = Alignment.Center,
        content = { iconButton() },
    )
}

internal fun formatPodcastPlaybackDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
