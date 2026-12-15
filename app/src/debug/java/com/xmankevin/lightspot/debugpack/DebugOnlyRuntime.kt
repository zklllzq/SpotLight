package com.xmankevin.lightspot.debugpack

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.CloudInferenceDebugMode
import com.xmankevin.lightspot.data.prefs.DebugArticleImageFailureStore
import com.xmankevin.lightspot.data.prefs.PodcastCloudStrategyStore
import com.xmankevin.lightspot.data.prefs.DebugRefreshPreview
import com.xmankevin.lightspot.data.prefs.DebugRefreshPreviewStore
import com.xmankevin.lightspot.data.prefs.debugResumePlaysAutoRehearsal
import kotlinx.coroutines.flow.first
import com.xmankevin.lightspot.ui.screens.DebugPullScript
import com.xmankevin.lightspot.ui.screens.DebugPullTriagePreview
import com.xmankevin.lightspot.ui.screens.DebugSettingsScreen
import com.xmankevin.lightspot.ui.screens.DebugSettingsViewModel
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.SettingsEntry
import com.xmankevin.lightspot.ui.screens.debugInjectInboxAnomalyScenarioImpl
import com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import kotlinx.coroutines.flow.MutableStateFlow

/** 调试包在「更多设置」下面多一行。 */
internal const val debugSettingsEntryPresent: Boolean = true

private val rehearsalToken = MutableStateFlow(0)

private fun pulseRehearsal() {
    rehearsalToken.value += 1
}

private fun store(): DebugRefreshPreviewStore =
    DebugRefreshPreviewStore(com.xmankevin.lightspot.AppContainer.appContext)

internal fun LazyListScope.debugSettingsListItem(selectedSubPage: String?, onClick: () -> Unit) {
    item(key = "debug_settings") {
        SettingsEntry(
            title = "Debug调试",
            icon = Icons.Outlined.BugReport,
            onClick = onClick,
            pageKey = "debug_settings",
            groupPosition = UnifiedCardGroupPosition.Last,
            selected = selectedSubPage == "debug_settings",
        )
    }
}

@Composable
internal fun DebugSettingsPage(
    onBack: () -> Unit,
    listState: LazyListState,
    onHdrVerificationClick: () -> Unit,
    onLiveVerificationClick: () -> Unit,
    homeViewModel: HomeViewModel,
) {
    DebugSettingsScreen(
        onBack = onBack,
        listState = listState,
        onHdrVerificationClick = onHdrVerificationClick,
        onLiveVerificationClick = onLiveVerificationClick,
        onDebugInboxAnomalyScenario = { scenario ->
            homeViewModel.debugInjectInboxAnomalyScenarioImpl(scenario)
        },
        viewModel = viewModel(factory = DebugSettingsViewModel.Factory()),
    )
}

@Composable
internal fun rememberDebugPullScript(): DebugPullScript {
    val saved = androidx.compose.runtime.remember { store() }
    val pull by saved.pullPreview.collectAsStateWithLifecycle(DebugRefreshPreview.OFF)
    val auto by saved.autoPreview.collectAsStateWithLifecycle(DebugRefreshPreview.OFF)
    val token by rehearsalToken.collectAsStateWithLifecycle()
    return DebugPullScript(
        dryRun = pull != DebugRefreshPreview.OFF,
        pull = pull.toCapsulePreview(),
        auto = auto.toCapsulePreview(),
        fakeAutoToken = token,
    )
}

/** 调试页开关打开时，正文图片一律按加载失败显示。 */
@Composable
internal fun rememberDebugForceArticleImageFailure(): Boolean {
    val context = LocalContext.current.applicationContext
    val forced by DebugArticleImageFailureStore.state(context).collectAsStateWithLifecycle()
    return forced
}

internal suspend fun debugResumeSwitchReplacesRefresh(): Boolean {
    val saved = store()
    val auto = saved.autoPreview.first()
    if (!debugResumePlaysAutoRehearsal(saved.resumeRehearsal.first(), auto)) return false
    pulseRehearsal()
    return true
}

internal suspend fun debugTimedAutoRefreshReplacesNetwork(): Boolean {
    if (store().autoPreview.first() == DebugRefreshPreview.OFF) return false
    pulseRehearsal()
    return true
}

private fun podcastStrategy(): PodcastCloudStrategyStore =
    PodcastCloudStrategyStore(com.xmankevin.lightspot.AppContainer.appContext)

internal suspend fun podcastCloudUsesDoubaoOnly(): Boolean =
    podcastStrategy().mode.first() == CloudInferenceDebugMode.DOUBAO_ONLY

internal suspend fun exportedCloudInferenceDebugMode(): String? =
    podcastStrategy().mode.first().value

internal suspend fun applyImportedCloudInferenceDebugMode(value: String) {
    podcastStrategy().setMode(CloudInferenceDebugMode.fromValue(value))
}

@Composable
internal fun DebugHdrVerificationPage(onBack: () -> Unit) {
    com.xmankevin.lightspot.ui.screens.debug.HdrVerificationScreen(
        hdrDisplayEnabled = LocalHdrDisplayEnabled.current,
        isHdrCapable = LocalHdrCapabilities.current,
        onBack = onBack,
    )
}

@Composable
internal fun DebugLiveVerificationPage(onBack: () -> Unit) {
    com.xmankevin.lightspot.ui.screens.debug.LiveVerificationScreen(onBack = onBack)
}

private fun DebugRefreshPreview.toCapsulePreview(): DebugPullTriagePreview = when (this) {
    DebugRefreshPreview.REFRESH_FAILURE -> DebugPullTriagePreview.RefreshFailure
    DebugRefreshPreview.WAIT_THEN_SUCCESS -> DebugPullTriagePreview.WaitThenSuccess
    DebugRefreshPreview.TRIAGE_SUCCESS -> DebugPullTriagePreview.Success
    DebugRefreshPreview.TRIAGE_FAILURE -> DebugPullTriagePreview.Failure
    DebugRefreshPreview.OFF,
    DebugRefreshPreview.REFRESH_SUCCESS,
    -> DebugPullTriagePreview.None
}
