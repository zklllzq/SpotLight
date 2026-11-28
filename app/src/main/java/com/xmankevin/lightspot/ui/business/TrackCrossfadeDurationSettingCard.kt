package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedIntSlider
import com.xmankevin.lightspot.ui.unified.UnifiedSliderPreviewValue
import com.xmankevin.lightspot.ui.unified.rememberUnifiedIntSliderState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore

/** 播客个性化：切歌淡化时长（1–12 整秒滑块 + 实时预览，对标 Apple Music）。 */
@Composable
fun TrackCrossfadeDurationSettingCard(
    durationMs: Int,
    onDurationSecondsSelected: (Int) -> Unit,
    groupPosition: UnifiedCardGroupPosition,
    modifier: Modifier = Modifier,
) {
    val committedSeconds = PodcastSettingsDataStore.trackCrossfadeDurationSecondsFromMs(durationMs)
    val minSec = PodcastSettingsDataStore.MIN_TRACK_CROSSFADE_DURATION_SECONDS
    val maxSec = PodcastSettingsDataStore.MAX_TRACK_CROSSFADE_DURATION_SECONDS
    val sliderState = rememberUnifiedIntSliderState(
        committedValue = committedSeconds,
        valueRange = minSec..maxSec,
    )
    val previewLabel = PodcastSettingsDataStore.trackCrossfadeDurationLabel(sliderState.previewInt)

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
                            text = "切歌淡化时长",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DisplayText(
                            text = "手动上一曲/下一曲、自动续播与队列连播切曲时的淡入淡出",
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
                onValueCommitted = onDurationSecondsSelected,
                minEdgeLabel = "${minSec} 秒",
                maxEdgeLabel = "${maxSec} 秒",
                cliId = "settings.podcast.crossfade",
            )
        }
    }
}
