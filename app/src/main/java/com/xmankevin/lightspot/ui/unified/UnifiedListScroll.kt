package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.distinctUntilChanged
import com.xmankevin.lightspot.ui.unified.fade.LocalPageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.fade.LocalPageBottomEdgeFadeStore
import com.xmankevin.lightspot.ui.unified.fade.lazyListPageOverflows
import com.xmankevin.lightspot.ui.unified.fade.lazyListPageOverflowTrace
import android.util.Log
import com.xmankevin.lightspot.ui.unified.fade.scrollRangeOverflows
import com.xmankevin.lightspot.ui.unified.observe.unifiedListViewport
import com.xmankevin.lightspot.ui.unified.observe.UnifiedObserveHookStore

/**
 * 统一列表滚动会话入口（资讯 / 播客 / 设置主列表与子页）。
 *
 * - Lazy：建立 [ProvideFastScrolling]。卡片不再挂独立 LayerBackdrop 池。
 * - 非 Lazy [ScrollState]：仅桥接 [LocalListScrollInProgress]；**禁止**假 FastScrolling。
 * - **禁止**在滑动起停打 UI 交互保护窗（`UiPerformanceCoordinator` 列表滑动路径）。
 * - Debug：[UnifiedListScrollDiagnostics]（tag `UnifiedListScrollDiag`）。
 *
 * @param surface 诊断用表面名（如 news / podcast / settings_main）。
 * @param enableCardPool 历史参数，卡片采样源已拆除，忽略。
 */
@Composable
fun ProvideUnifiedListScroll(
    listState: LazyListState,
    enableCardPool: Boolean = true,
    surface: String = "lazy",
    content: @Composable () -> Unit,
) {
    DisposableEffect(listState) {
        UnifiedObserveHookStore.scrollerAttached?.invoke(listState, surface)
        onDispose { UnifiedObserveHookStore.scrollerDetached?.invoke(listState) }
    }
    ReportPageBottomEdgeOverflow(listState, surface)
    ProvideFastScrolling(listState = listState) {
        Box(Modifier.fillMaxSize().unifiedListViewport(surface)) {
            UnifiedListScrollDiagnosticsEffect(
                surface = surface,
                listState = listState,
                enableCardPool = enableCardPool,
            )
            content()
        }
    }
}

/**
 * Column + [verticalScroll] 设置子页滚动桥：与 Lazy 会话的 in-progress Local 对齐。
 * 无法可靠观察时保持 idle（false），不得卡住 true，不得伪造 FastScrolling。
 */
@Composable
fun ProvideUnifiedListScroll(
    scrollState: ScrollState,
    surface: String = "column_scroll",
    content: @Composable () -> Unit,
) {
    ReportPageBottomEdgeOverflow(scrollState, surface)
    var isListScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                isListScrollInProgress = scrolling
            }
    }
    DisposableEffect(isListScrollInProgress) {
        if (isListScrollInProgress) {
            ListScrollSession.acquire()
            onDispose { ListScrollSession.release() }
        } else {
            onDispose { }
        }
    }
    ProvideListScrollFlags(
        fastScrolling = { false },
        listScrolling = { isListScrollInProgress },
    ) {
        UnifiedListScrollDiagnosticsEffect(
            surface = surface,
            scrollState = scrollState,
        )
        Box(Modifier.unifiedListViewport(surface)) {
            content()
        }
    }
}

private const val PageBottomFadeLogTag = "PageBottomFade"

@Composable
private fun ReportPageBottomEdgeOverflow(listState: LazyListState, surface: String) {
    val fade = LocalPageBottomEdgeFadeStore.current ?: return
    LaunchedEffect(listState, fade) {
        // 列表在组合之后才量完。只在组合里读一次会把首帧「还没溢出」写死，
        // 要订阅布局结果，量完后自动更新。
        snapshotFlow { lazyListPageOverflows(listState) }
            .distinctUntilChanged()
            .collect { overflows ->
                fade.overflows = overflows
                if (UnifiedHostHookStore.debugDiagnostics) {
                    Log.d(PageBottomFadeLogTag, "$surface overflows=$overflows ${lazyListPageOverflowTrace(listState)}")
                }
            }
    }
    DisposableEffect(fade) {
        onDispose { fade.overflows = false }
    }
}

@Composable
private fun ReportPageBottomEdgeOverflow(scrollState: ScrollState, surface: String) {
    val fade = LocalPageBottomEdgeFadeStore.current ?: return
    val clearancePx = with(LocalDensity.current) { LocalPageBottomEdgeClearance.current.roundToPx() }
    LaunchedEffect(scrollState, fade, clearancePx) {
        snapshotFlow { scrollRangeOverflows(scrollState.maxValue, clearancePx) }
            .distinctUntilChanged()
            .collect { overflows ->
                fade.overflows = overflows
                if (UnifiedHostHookStore.debugDiagnostics) {
                    Log.d(PageBottomFadeLogTag, "$surface overflows=$overflows maxValue=${scrollState.maxValue} clearance=$clearancePx")
                }
            }
    }
    DisposableEffect(fade) {
        onDispose { fade.overflows = false }
    }
}

/** 一次性读列表起点位置（首项下标 + 偏移），不订阅：组合里做「切换瞬间是否在起点」判定时用，避免整页随滚动重组。 */
fun LazyListState.startPositionWithoutObserving(): Pair<Int, Int> =
    Snapshot.withoutReadObservation { firstVisibleItemIndex to firstVisibleItemScrollOffset }

/** 回到顶部：一次性读当前偏移并反向派发，不订阅滚动值。 */
fun ScrollState.resetToStartWithoutObserving() {
    val current = Snapshot.withoutReadObservation { value }
    if (current != 0) dispatchRawDelta(-current.toFloat())
}
