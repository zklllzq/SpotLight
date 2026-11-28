package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.business.PodcastPlaybackElapsedLabel
import com.xmankevin.lightspot.ui.business.PodcastPlaybackTotalDurationLabel
import com.xmankevin.lightspot.ui.business.PodcastTransportControlRow
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedSlider
import com.xmankevin.lightspot.util.display.DisplayTextKind

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/** 播客全屏底部控制区：进度滑块 + 时间标签 + 传输按钮行 + 语速下拉。滑块实例独立于字幕 Crossfade 之外。 */
@Composable
internal fun PlaybackControlsSection(
    isPlaying: Boolean,
    displayCurrentMs: Long,
    totalMs: Long,
    autoContinueCountdownSec: Int? = null,
    sliderValue: Float,
    isDragging: Boolean,
    onSliderValueChange: (Float) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipPrevious: (() -> Unit)?,
    onSkipNext: (() -> Unit)?,
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    onShareText: () -> Unit,
    onShareAudio: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        UnifiedSlider(
            value = sliderValue.coerceIn(0f, 1f),
            onValueChange = onSliderValueChange,
            onValueChangeFinished = onSliderValueChangeFinished,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cliId = "podcast.seek",
            inactiveTrackColor = Color.White.copy(alpha = 0.45f),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PodcastPlaybackElapsedLabel(
                    autoContinueCountdownSec = autoContinueCountdownSec,
                    elapsedMs = displayCurrentMs,
                    isDragging = isDragging,
                )
            }
            PodcastPlaybackTotalDurationLabel(totalMs = totalMs)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastTransportControlRow(
                isPlaying = isPlaying,
                autoContinueCountdownSec = autoContinueCountdownSec,
                transportEnabled = totalMs > 0,
                onPlayPause = onPlayPause,
                onSeekBack10 = onSeekBack10,
                onSeekForward10 = onSeekForward10,
                showSkipControls = true,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                largePlayButton = true,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShareDropdown(
                onShareText = onShareText,
                onShareAudio = onShareAudio,
            )
            SpeedDropdown(
                currentSpeed = currentSpeed,
                onSpeedChange = onSpeedChange,
            )
        }
    }
}

@Composable
private fun ShareDropdown(
    onShareText: () -> Unit,
    onShareAudio: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        UnifiedCapsuleButton(
            onClick = { expanded = true },
            text = "分享",
            icon = Icons.Default.Share,
            cliId = "podcast.player.more",
        )
        UnifiedMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            UnifiedMenuItem(
                text = { DisplayText("分享文本", kind = DisplayTextKind.Button) },
                onClick = {
                    onShareText()
                    expanded = false
                },
                cliId = "podcast.player.share_text",
            )
            UnifiedMenuItem(
                text = { DisplayText("分享音频", kind = DisplayTextKind.Button) },
                onClick = {
                    onShareAudio()
                    expanded = false
                },
                cliId = "podcast.player.share_audio",
            )
        }
    }
}

@Composable
private fun SpeedDropdown(
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val speedLabel = SPEED_OPTIONS.minByOrNull { kotlin.math.abs(it - currentSpeed) }?.let { "${it}x" } ?: "${currentSpeed}x"
    Box {
        UnifiedCapsuleButton(
            onClick = { expanded = true },
            text = speedLabel,
            icon = Icons.Outlined.Speed,
            cliId = "podcast.player.speed",
        )
        UnifiedMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            contentMaxWidthDp = 140,
            bottomMarginDp = 16.dp,
        ) {
            SPEED_OPTIONS.forEach { speed ->
                UnifiedMenuItem(
                    text = { DisplayText("${speed}x", kind = DisplayTextKind.Description) },
                    onClick = {
                        onSpeedChange(speed)
                        expanded = false
                    },
                    selected = kotlin.math.abs(currentSpeed - speed) < 0.01f,
                    cliId = "podcast.player.speed.option.$speed",
                )
            }
        }
    }
}
