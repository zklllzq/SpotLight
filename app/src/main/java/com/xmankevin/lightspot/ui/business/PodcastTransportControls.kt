package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton

/**
 * 播客卡片 / 全页共用传输控制行：全部 [UnifiedCircleButton]，按压动效与收藏钮一致。
 */
@Composable
fun PodcastTransportControlRow(
    isPlaying: Boolean,
    autoContinueCountdownSec: Int?,
    transportEnabled: Boolean,
    onPlayPause: () -> Unit,
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    modifier: Modifier = Modifier,
    showSkipControls: Boolean = true,
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    expandEnabled: Boolean = true,
    largePlayButton: Boolean = false,
) {
    val playSpacer = if (largePlayButton) 12.dp else 8.dp
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showSkipControls) {
            UnifiedCircleButton(
                onClick = { if (onSkipPrevious != null && transportEnabled) onSkipPrevious.invoke() },
                icon = Icons.Default.SkipPrevious,
                contentDescription = "上一首",
                enableHoverEffect = onSkipPrevious != null && transportEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.prev",
            )
            Spacer(Modifier.width(8.dp))
        }
        UnifiedCircleButton(
            onClick = { if (transportEnabled) onSeekBack10() },
            icon = Icons.Default.Replay10,
            contentDescription = "后退 10 秒",
            enableHoverEffect = transportEnabled,
            chromeProfile = UnifiedChromeProfile.PodcastTransport,
            cliId = "podcast.transport.back10",
        )
        Spacer(Modifier.width(playSpacer))
        PodcastPrimaryTransportButton(
            isPlaying = isPlaying,
            autoContinueCountdownSec = autoContinueCountdownSec,
            onClick = onPlayPause,
            large = largePlayButton,
        )
        Spacer(Modifier.width(playSpacer))
        UnifiedCircleButton(
            onClick = { if (transportEnabled) onSeekForward10() },
            icon = Icons.Default.Forward10,
            contentDescription = "前进 10 秒",
            enableHoverEffect = transportEnabled,
            chromeProfile = UnifiedChromeProfile.PodcastTransport,
            cliId = "podcast.transport.forward10",
        )
        if (showSkipControls) {
            Spacer(Modifier.width(8.dp))
            UnifiedCircleButton(
                onClick = { if (onSkipNext != null && transportEnabled) onSkipNext.invoke() },
                icon = Icons.Default.SkipNext,
                contentDescription = "下一首",
                enableHoverEffect = onSkipNext != null && transportEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.next",
            )
        }
        if (onExpand != null) {
            Spacer(Modifier.weight(1f))
            UnifiedCircleButton(
                onClick = { if (expandEnabled) onExpand() },
                icon = Icons.Default.OpenInFull,
                contentDescription = "全屏",
                enableHoverEffect = expandEnabled,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = "podcast.transport.expand",
            )
        }
    }
}
