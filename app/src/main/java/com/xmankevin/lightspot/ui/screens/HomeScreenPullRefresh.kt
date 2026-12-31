package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xmankevin.lightspot.cli.CliHost
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.debugpack.rememberDebugPullScript
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState

/** 首页下拉接线：调试档、资讯刷新和分流阶段都从首页 VM 读。 */
@Composable
internal fun rememberHomeScreenPullRefresh(
    viewModel: HomeViewModel,
    feedState: FeedState,
    inboxTriageUi: InboxTriageUiState,
    searchMode: Boolean,
    listState: LazyListState,
): Pair<Modifier, HomePullRefreshStore> {
    val script = rememberDebugPullScript()
    val triageFollowPending by viewModel.pullTriageFollowPending.collectAsStateWithLifecycle()
    val triageFollow by viewModel.pullTriageFollow.collectAsStateWithLifecycle()
    val triageCancelled by viewModel.pullTriageCancelled.collectAsStateWithLifecycle()
    val pull = rememberHomePullRefresh(
        enabled = !searchMode,
        listState = listState,
        refreshing = feedState.isRefreshing,
        cancelled = feedState.refreshJustCancelled,
        blocked = feedState.refreshBlockedByCooldown,
        failed = feedState.refreshFailed,
        partial = feedState.refreshPartialSuccess,
        dryRun = script.dryRun,
        pullPreview = script.pull,
        autoPreview = script.auto,
        fakeAutoToken = script.fakeAutoToken,
        onRefresh = { viewModel.refresh() },
        onCancelConsumed = { viewModel.clearRefreshJustCancelled() },
        onBlockedConsumed = { viewModel.clearRefreshBlockedByCooldown() },
        onFailedConsumed = { viewModel.clearRefreshFailed() },
        onPartialConsumed = { viewModel.clearRefreshPartialSuccess() },
        triageFollowPending = triageFollowPending,
        triageFollow = triageFollow,
        triageRunning = inboxTriageUi.running,
        triageTip = inboxTriageUi.refreshTip,
        triageFailed = inboxTriageUi.capsuleFailure,
        onTriageFailureConsumed = { viewModel.clearInboxTriageCapsuleFailure() },
        triageCancelled = triageCancelled,
        onTriageCancelConsumed = { viewModel.clearPullTriageCancelled() },
    )
    val refreshing = rememberUpdatedState(feedState.isRefreshing)
    val store = pull.second
    DisposableEffect(store) {
        CliHost.homePullRefreshes = { store.pullsReleased }
        CliHost.homeRefreshing = { refreshing.value }
        onDispose {
            CliHost.homePullRefreshes = null
            CliHost.homeRefreshing = null
        }
    }
    return pull
}

/** 列表区外壳：收下拉手势，内容整体跟着下拉位移走（位移只在绘制层读）。 */
@Composable
internal fun HomePullRefreshContainer(
    modifier: Modifier,
    state: HomePullRefreshStore,
    content: @Composable BoxScope.() -> Unit,
) {
    // 没在下拉时不挂整页绘制层。静止的首页和没做下拉之前一样，只有拉下来才平移。
    val liftContent by remember(state) {
        derivedStateOf { state.contentOffsetPx != 0f }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (liftContent) Modifier.graphicsLayer { clip = false } else Modifier)
            .then(modifier)
            .cliHit("home.refresh"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (liftContent) {
                        Modifier.graphicsLayer { translationY = state.contentOffsetPx }
                    } else {
                        Modifier
                    },
                ),
            content = content,
        )
    }
}

/**
 * 顶栏背后的下拉胶囊，底边距摘要卡顶 [HomePullCapsuleCardGap]。
 * 下拉位移每帧都在变：显隐只在翻转时重组，位移在 offset 里读。
 */
@Composable
internal fun BoxScope.HomePullCapsuleBehindChrome(
    state: HomePullRefreshStore,
    searchMode: Boolean,
    listTop: Dp,
    refreshing: Boolean,
    onStop: () -> Unit,
    onCancelTriage: () -> Unit,
) {
    val latestSearchMode by rememberUpdatedState(searchMode)
    val show by remember(state) {
        derivedStateOf {
            !latestSearchMode && (
                state.pulling ||
                    state.holding ||
                    state.succeeded ||
                    state.showPartialSuccess ||
                    state.showCancelled ||
                    state.showTriageCancelled ||
                    state.showCooldown ||
                    state.showRefreshFailed ||
                    state.contentOffsetPx > 1f
                )
        }
    }
    var capsuleHeightPx by remember { mutableIntStateOf(0) }
    if (!show) return
    val density = LocalDensity.current
    val gapPx = with(density) { HomePullCapsuleCardGap.roundToPx() }
    val listTopPx = with(density) { listTop.roundToPx() }
    val fallbackHeightPx = with(density) { HomePullCapsuleHeight.roundToPx() }
    HomePullStatusRow(
        state = state,
        refreshing = refreshing,
        onStop = onStop,
        onCancelTriage = onCancelTriage,
        canStop = (refreshing || state.previewing || state.awaitingTriage) &&
            !state.succeeded &&
            !state.showCancelled &&
            !state.showTriageCancelled &&
            !state.showTriageSettled &&
            !state.showTriageFailed,
        modifier = Modifier
            .align(Alignment.TopStart)
            .onSizeChanged { capsuleHeightPx = it.height }
            .offset {
                val heightPx = capsuleHeightPx.takeIf { it > 0 } ?: fallbackHeightPx
                val topPx = homePullCapsuleTopPx(
                    listTopPx = listTopPx,
                    contentOffsetPx = state.contentOffsetPx,
                    capsulePinned = state.capsulePinned,
                    restGapPx = with(density) { HomePullRestGap.roundToPx() },
                    gapPx = gapPx,
                    heightPx = heightPx,
                )
                IntOffset(0, topPx)
            },
    )
}
