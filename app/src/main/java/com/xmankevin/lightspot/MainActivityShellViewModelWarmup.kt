package com.xmankevin.lightspot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import kotlinx.coroutines.delay

/**
 * Activity 级设置类 ViewModel 预热：首帧只占位，等首页 Displayed 后再装配，
 * 避免冷启动 13 个设置 VM 抢 Splash→首屏。各设置子页后续 `viewModel()` 仍拿到同一实例。仅装配，不订阅。
 */
@Composable
internal fun WarmUpActivityScopedSettingsViewModels() {
    var needed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val frames = ColdStartWorkPolicy.idleKeepAliveSettingsTabDeferFrames()
        val delayMs = ColdStartWorkPolicy.autoRefreshOnLaunchDelayMs()
        repeat(frames) { withFrameNanos { } }
        delay(delayMs)
        needed = true
    }
    if (!needed) return
    val llmSettingsViewModel: com.xmankevin.lightspot.ui.screens.LlmSettingsViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.LlmSettingsViewModel.Factory())
    val moreSettingsViewModel: com.xmankevin.lightspot.ui.screens.MoreSettingsViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.MoreSettingsViewModel.Factory())
    val rssSettingsViewModel: com.xmankevin.lightspot.ui.screens.RssSettingsViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.RssSettingsViewModel.Factory())
    val topicClassificationViewModel: com.xmankevin.lightspot.ui.screens.TopicClassificationViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.TopicClassificationViewModel.Factory())
    val readLaterViewModel: com.xmankevin.lightspot.ui.screens.ReadLaterViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.ReadLaterViewModel.Factory())
    val questionBoxViewModel: com.xmankevin.lightspot.ui.screens.QuestionBoxViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.QuestionBoxViewModel.Factory())
    val myAiProfileViewModel: com.xmankevin.lightspot.ui.screens.MyAiProfileViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.MyAiProfileViewModel.Factory())
    val notInterestedViewModel: com.xmankevin.lightspot.ui.screens.NotInterestedViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.NotInterestedViewModel.Factory())
    val inferenceTaskListViewModel: com.xmankevin.lightspot.ui.screens.InferenceTaskListViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.InferenceTaskListViewModel.Factory())
    val cloudLlmSettingsViewModel: com.xmankevin.lightspot.ui.screens.CloudLlmSettingsViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.CloudLlmSettingsViewModel.Factory())
    val configImportExportViewModel: com.xmankevin.lightspot.ui.screens.ConfigImportExportViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.ConfigImportExportViewModel.Factory())
    val podcastSettingsViewModel: com.xmankevin.lightspot.ui.screens.PodcastSettingsViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.PodcastSettingsViewModel.Factory())
    val dataCleanupViewModel: com.xmankevin.lightspot.ui.screens.DataCleanupViewModel =
        viewModel(factory = com.xmankevin.lightspot.ui.screens.DataCleanupViewModel.Factory())
}
