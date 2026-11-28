package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.ui.business.LocalPodcastPlayback
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedIntSlider
import com.xmankevin.lightspot.ui.unified.UnifiedSliderPreviewValue
import com.xmankevin.lightspot.ui.unified.rememberUnifiedIntSliderState
import java.util.UUID

@Composable
fun PodcastBgmVolumeSettingCard(
    volumePercent: Int,
    onVolumePercentCommitted: (Int) -> Unit,
    groupPosition: UnifiedCardGroupPosition,
    modifier: Modifier = Modifier,
) {
    val min = PodcastSettingsDataStore.MIN_BGM_VOLUME_PERCENT
    val max = PodcastSettingsDataStore.MAX_BGM_VOLUME_PERCENT
    val sliderState = rememberUnifiedIntSliderState(
        committedValue = volumePercent.coerceIn(min, max),
        valueRange = min..max,
    )
    val owner = remember { UUID.randomUUID().toString() }
    var revision by remember { mutableLongStateOf(0L) }
    val playback = LocalPodcastPlayback.current
    DisposableEffect(owner, playback) {
        onDispose {
            playback.invalidateBgmPreview(owner)
        }
    }
    LaunchedEffect(sliderState.isDragging, sliderState.previewInt, playback) {
        if (sliderState.isDragging) {
            revision += 1L
            playback.previewBgmVolume(owner, revision, sliderState.previewInt)
        }
    }
    val previewLabel = "${sliderState.previewInt}%"

    UnifiedCard(onClick = {}, groupPosition = groupPosition, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UnifiedCardRow(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                leading = {
                    Column {
                        DisplayText(
                            text = "背景音乐音量",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DisplayText(
                            text = "仅 1.4.8.07 起本机系统 TTS 播客；人声保持 100%，BGM 0%–30%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                },
                trailing = {
                    UnifiedSliderPreviewValue(
                        text = previewLabel,
                        isDragging = sliderState.isDragging,
                    )
                },
            )
            UnifiedIntSlider(
                state = sliderState,
                onValueCommitted = onVolumePercentCommitted,
                minEdgeLabel = "0%",
                maxEdgeLabel = "30%",
                cliId = "settings.podcast.bgm",
            )
        }
    }
}
