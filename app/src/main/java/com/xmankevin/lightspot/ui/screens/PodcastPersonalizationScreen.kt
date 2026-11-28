package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.ui.business.PodcastBgmVolumeSettingCard
import com.xmankevin.lightspot.ui.business.TrackCrossfadeDurationSettingCard
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardTextToTrailingSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch

private val SCRIPT_LENGTH_OPTIONS = listOf(
    "brief" to "精简（~1500 字 · 约 5 分钟）",
    "standard" to "标准（~3000 字 · 约 10 分钟）",
    "detailed" to "详尽（~6000 字 · 约 20 分钟）"
)

private val PLAYBACK_SPEED_OPTIONS = listOf(
    0.5f to "0.5x",
    0.75f to "0.75x",
    1.0f to "1.0x",
    1.25f to "1.25x",
    1.5f to "1.5x",
    2.0f to "2.0x"
)

@Composable
fun PodcastPersonalizationScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
    viewModel: PodcastSettingsViewModel = viewModel(factory = PodcastSettingsViewModel.Factory())
) {
    val focusManager = LocalFocusManager.current
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    SettingsSubpageScaffold(
        title = "播客个性化",
        onBack = onBack,
        scrollState = scrollState,
        backToTopCliId = "list.top.podcast_personalization",
        scrollModifier = Modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() }
        ) { focusManager.clearFocus(); viewModel.dismissMenu() },
    ) {
                // 组1: 播放与进度（自动续播 + 进度记忆）
                UnifiedSectionLabel(
                    text = "播放与进度",
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
                )
                UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.First) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                "自动续播",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.size(4.dp))
                            DisplayText(
                                "播完当前后自动播下一首；关闭则播完即停",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = uiState.autoContinuePlayback,
                            onCheckedChange = { viewModel.setAutoContinuePlayback(it) },
                            cliId = "settings.podcast.auto_continue",
                        )
                    }
                }
                UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                "进度记忆",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.size(4.dp))
                            DisplayText(
                                "切换播客或再次打开时从上次播放位置继续",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = uiState.progressMemoryEnabled,
                            onCheckedChange = { viewModel.setProgressMemoryEnabled(it) },
                            cliId = "settings.podcast.progress_memory",
                        )
                    }
                }
                UnifiedMenuSettingRow(
                    label = "播放速度",
                    selectedText = PLAYBACK_SPEED_OPTIONS.find { it.first == uiState.playbackSpeed }?.second ?: "${uiState.playbackSpeed}x",
                    onCardClick = { viewModel.toggleSpeedMenu() },
                    groupPosition = UnifiedCardGroupPosition.Middle,
                    cliId = "settings.podcast.speed",
                ) {
                    UnifiedMenu(
                        expanded = uiState.speedMenuExpanded,
                        onDismissRequest = { viewModel.dismissMenu() },
                    ) {
                        PLAYBACK_SPEED_OPTIONS.forEach { (value, label) ->
                            UnifiedMenuItem(
                                text = { DisplayText(label) },
                                onClick = { viewModel.setPlaybackSpeed(value); viewModel.dismissMenu() },
                                selected = uiState.playbackSpeed == value,
                                cliId = "settings.podcast.speed.option.$value",
                            )
                        }
                    }
                }
                // 四.2：切歌淡化时长（1–12 整秒吸附滑块），与「播放与进度」同组收尾。
                TrackCrossfadeDurationSettingCard(
                    durationMs = uiState.trackCrossfadeDurationMs,
                    onDurationSecondsSelected = { viewModel.setTrackCrossfadeDurationSeconds(it) },
                    groupPosition = UnifiedCardGroupPosition.Middle,
                )
                PodcastBgmVolumeSettingCard(
                    volumePercent = uiState.bgmVolumePercent,
                    onVolumePercentCommitted = { viewModel.setBgmVolumePercent(it) },
                    groupPosition = UnifiedCardGroupPosition.Last,
                )

                // 组2: 播客文案
                UnifiedSectionLabel(
                    text = "播客文案",
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    isFirstSection = false
                )
                UnifiedMenuSettingRow(
                    label = "文章播客字数",
                    selectedText = SCRIPT_LENGTH_OPTIONS.find { it.first == uiState.articleScriptLengthTier }?.second ?: uiState.articleScriptLengthTier,
                    onCardClick = { viewModel.toggleArticleScriptMenu() },
                    groupPosition = UnifiedCardGroupPosition.First,
                    cliId = "settings.podcast.script.article",
                ) {
                    UnifiedMenu(
                        expanded = uiState.articleScriptMenuExpanded,
                        onDismissRequest = { viewModel.dismissMenu() },
                    ) {
                        SCRIPT_LENGTH_OPTIONS.forEach { (value, label) ->
                            UnifiedMenuItem(
                                text = { DisplayText(label) },
                                onClick = { viewModel.setArticleScriptLengthTier(value); viewModel.dismissMenu() },
                                selected = uiState.articleScriptLengthTier == value,
                                cliId = "settings.podcast.script.article.option.$value",
                            )
                        }
                    }
                }
                UnifiedMenuSettingRow(
                    label = "每日播客字数",
                    selectedText = SCRIPT_LENGTH_OPTIONS.find { it.first == uiState.dailyScriptLengthTier }?.second ?: uiState.dailyScriptLengthTier,
                    onCardClick = { viewModel.toggleDailyScriptMenu() },
                    groupPosition = UnifiedCardGroupPosition.Middle,
                    cliId = "settings.podcast.script.daily",
                ) {
                    UnifiedMenu(
                        expanded = uiState.dailyScriptMenuExpanded,
                        onDismissRequest = { viewModel.dismissMenu() },
                    ) {
                        SCRIPT_LENGTH_OPTIONS.forEach { (value, label) ->
                            UnifiedMenuItem(
                                text = { DisplayText(label) },
                                onClick = { viewModel.setDailyScriptLengthTier(value); viewModel.dismissMenu() },
                                selected = uiState.dailyScriptLengthTier == value,
                                cliId = "settings.podcast.script.daily.option.$value",
                            )
                        }
                    }
                }
                UnifiedMenuSettingRow(
                    label = "话题播客字数",
                    selectedText = SCRIPT_LENGTH_OPTIONS.find { it.first == uiState.topicScriptLengthTier }?.second ?: uiState.topicScriptLengthTier,
                    onCardClick = { viewModel.toggleTopicScriptMenu() },
                    groupPosition = UnifiedCardGroupPosition.Last,
                    cliId = "settings.podcast.script.topic",
                ) {
                    UnifiedMenu(
                        expanded = uiState.topicScriptMenuExpanded,
                        onDismissRequest = { viewModel.dismissMenu() },
                    ) {
                        SCRIPT_LENGTH_OPTIONS.forEach { (value, label) ->
                            UnifiedMenuItem(
                                text = { DisplayText(label) },
                                onClick = { viewModel.setTopicScriptLengthTier(value); viewModel.dismissMenu() },
                                selected = uiState.topicScriptLengthTier == value,
                                cliId = "settings.podcast.script.topic.option.$value",
                            )
                        }
                    }
                }

                // 组4: 生成与编码（系统 TTS 音色 + AAC）
                UnifiedSectionLabel(
                    text = "生成与编码",
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    isFirstSection = false,
                )
                fun voiceLabel(v: String) = if (v == "female") "女声" else "男声"
                fun dualVoicePairLabel(host: String, guest: String) =
                    "${voiceLabel(host)}主持 · ${voiceLabel(guest)}嘉宾"

                UnifiedMenuSettingRow(
                    label = "双人播报音色",
                    selectedText = dualVoicePairLabel(uiState.podcastDualHostVoice, uiState.podcastDualGuestVoice),
                    description = "纯云端双人播客固定一男一女，不可双男或双女",
                    onCardClick = { viewModel.togglePodcastDualVoicePairMenu() },
                    groupPosition = UnifiedCardGroupPosition.First,
                    cliId = "settings.podcast.dual_voice",
                ) {
                    UnifiedMenu(
                        expanded = uiState.podcastDualVoicePairMenuExpanded,
                        onDismissRequest = { viewModel.dismissMenu() },
                    ) {
                        UnifiedMenuItem(
                            text = { DisplayText(dualVoicePairLabel("female", "male")) },
                            onClick = { viewModel.setPodcastDualVoicePair("female"); viewModel.dismissMenu() },
                            selected = uiState.podcastDualHostVoice == "female",
                            cliId = "settings.podcast.dual_voice.option.female",
                        )
                        UnifiedMenuItem(
                            text = { DisplayText(dualVoicePairLabel("male", "female")) },
                            onClick = { viewModel.setPodcastDualVoicePair("male"); viewModel.dismissMenu() },
                            selected = uiState.podcastDualHostVoice == "male",
                            cliId = "settings.podcast.dual_voice.option.male",
                        )
                    }
                }
                UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Last) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                text = "硬件 AAC 编码",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            DisplayText(
                                text = "开启后部分机型可硬件编码为双声道 M4A，不保证更快；关闭使用 CPU 单声道编码。仅对系统 TTS 播客生效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = uiState.hardwareAacEncodingEnabled,
                            onCheckedChange = { viewModel.setHardwareAacEncodingEnabled(it) },
                            cliId = "settings.podcast.aac",
                        )
                    }
                }
    }
}
