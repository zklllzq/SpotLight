@file:Suppress("UNUSED_PARAMETER")

package com.xmankevin.lightspot.debugpack

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.screens.DebugPullScript
import com.xmankevin.lightspot.ui.screens.HomeViewModel

/** 正式包没有调试页，也没有演练。 */
internal const val debugSettingsEntryPresent: Boolean = false

internal fun LazyListScope.debugSettingsListItem(selectedSubPage: String?, onClick: () -> Unit) = Unit

@Composable
internal fun DebugSettingsPage(
    onBack: () -> Unit,
    listState: LazyListState,
    onHdrVerificationClick: () -> Unit,
    onLiveVerificationClick: () -> Unit,
    homeViewModel: HomeViewModel,
) {
    LaunchedEffect(Unit) { onBack() }
}

@Composable
internal fun rememberDebugPullScript(): DebugPullScript = DebugPullScript.Live

@Composable
internal fun rememberDebugForceArticleImageFailure(): Boolean = false

internal suspend fun debugResumeSwitchReplacesRefresh(): Boolean = false

internal suspend fun debugTimedAutoRefreshReplacesNetwork(): Boolean = false

/** 正式包的云端播客固定走原来的双段策略，不读调试档。 */
internal suspend fun podcastCloudUsesDoubaoOnly(): Boolean = false

internal suspend fun exportedCloudInferenceDebugMode(): String? = null

internal suspend fun applyImportedCloudInferenceDebugMode(value: String) = Unit

@Composable
internal fun DebugHdrVerificationPage(onBack: () -> Unit) {
    Box(Modifier.size(0.dp))
}

@Composable
internal fun DebugLiveVerificationPage(onBack: () -> Unit) {
    Box(Modifier.size(0.dp))
}
