package com.xmankevin.lightspot.ui.unified

import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 统一列表滚动会话 Debug 诊断（资讯/播客/设置共用）。
 * 仅宿主开启调试诊断（[UnifiedHostHookStore.debugDiagnostics]）；logcat 过滤 tag [`TAG`]。
 *
 * 字段：surface、cardPool、session/fastScrolling 翻转、滑动采样、>20ms 帧。
 */
object UnifiedListScrollDiagnostics {
    const val TAG = "UnifiedListScrollDiag"
    val enabled: Boolean get() = UnifiedHostHookStore.debugDiagnostics

    internal const val JANK_FRAME_NS = 20_000_000L
    internal const val SCROLL_LOG_INTERVAL_MS = 200L
    internal const val JANK_LOG_INTERVAL_MS = 120L
}

@Composable
internal fun UnifiedListScrollDiagnosticsEffect(
    surface: String,
    listState: LazyListState,
    enableCardPool: Boolean,
) {
    if (!UnifiedListScrollDiagnostics.enabled) return

    val fastScrolling = LocalFastScrolling.current
    val scrollInProgress = LocalListScrollInProgress.current
    val fastScrollingRef = rememberUpdatedState(fastScrolling)

    LaunchedEffect(surface, enableCardPool) {
        Log.i(
            UnifiedListScrollDiagnostics.TAG,
            "attach surface=$surface kind=lazy cardPoolRequested=$enableCardPool",
        )
    }

    LaunchedEffect(surface, scrollInProgress) {
        Log.i(
            UnifiedListScrollDiagnostics.TAG,
            "session surface=$surface inProgress=$scrollInProgress " +
                "listScrollSession=${ListScrollSession.inProgress()} fastScrolling=${fastScrollingRef.value}",
        )
    }

    LaunchedEffect(surface, fastScrolling) {
        Log.i(
            UnifiedListScrollDiagnostics.TAG,
            "fastScrolling surface=$surface value=$fastScrolling inProgress=$scrollInProgress",
        )
    }

    LaunchedEffect(listState, surface) {
        var lastLogTime = 0L
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress,
            )
        }.collect { (idx, off, scrolling) ->
            if (!scrolling) return@collect
            val now = SystemClock.elapsedRealtime()
            if (now - lastLogTime < UnifiedListScrollDiagnostics.SCROLL_LOG_INTERVAL_MS) return@collect
            lastLogTime = now
            val layout = listState.layoutInfo
            Log.i(
                UnifiedListScrollDiagnostics.TAG,
                "listScroll surface=$surface idx=$idx off=$off total=${layout.totalItemsCount} " +
                    "visible=${layout.visibleItemsInfo.size} fastScrolling=${fastScrollingRef.value} " +
                    "cardPoolRequested=$enableCardPool",
            )
        }
    }

    UnifiedListScrollJankFrameEffect(
        surface = surface,
        isScrolling = { listState.isScrollInProgress },
        extra = {
            "idx=${listState.firstVisibleItemIndex} off=${listState.firstVisibleItemScrollOffset} " +
                "visible=${listState.layoutInfo.visibleItemsInfo.size} " +
                "fastScrolling=${fastScrollingRef.value}"
        },
    )
}

@Composable
internal fun UnifiedListScrollDiagnosticsEffect(
    surface: String,
    scrollState: ScrollState,
) {
    if (!UnifiedListScrollDiagnostics.enabled) return

    val scrollInProgress = LocalListScrollInProgress.current

    LaunchedEffect(surface) {
        Log.i(
            UnifiedListScrollDiagnostics.TAG,
            "attach surface=$surface kind=column_scroll cardPoolRequested=false",
        )
    }

    LaunchedEffect(surface, scrollInProgress) {
        Log.i(
            UnifiedListScrollDiagnostics.TAG,
            "session surface=$surface inProgress=$scrollInProgress " +
                "listScrollSession=${ListScrollSession.inProgress()} fastScrolling=false",
        )
    }

    LaunchedEffect(scrollState, surface) {
        var lastLogTime = 0L
        var lastValue = scrollState.value
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .collect { (value, scrolling) ->
                if (!scrolling) {
                    lastValue = value
                    return@collect
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastLogTime < UnifiedListScrollDiagnostics.SCROLL_LOG_INTERVAL_MS) return@collect
                lastLogTime = now
                val dy = value - lastValue
                lastValue = value
                Log.i(
                    UnifiedListScrollDiagnostics.TAG,
                    "columnScroll surface=$surface value=$value dy=$dy max=${scrollState.maxValue}",
                )
            }
    }

    UnifiedListScrollJankFrameEffect(
        surface = surface,
        isScrolling = { scrollState.isScrollInProgress },
        extra = { "value=${scrollState.value} max=${scrollState.maxValue}" },
    )
}

@Composable
private fun UnifiedListScrollJankFrameEffect(
    surface: String,
    isScrolling: () -> Boolean,
    extra: () -> String,
) {
    if (!UnifiedListScrollDiagnostics.enabled) return
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrolling = isScrolling()
    DisposableEffect(surface, lifecycleOwner, scrolling) {
        if (!scrolling) return@DisposableEffect onDispose { }
        var lastFrameNs = 0L
        var lastJankLogMs = 0L
        var posted = false
        val choreographer = Choreographer.getInstance()
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (lastFrameNs > 0L && isScrolling()) {
                    val deltaNs = frameTimeNanos - lastFrameNs
                    if (deltaNs > UnifiedListScrollDiagnostics.JANK_FRAME_NS) {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastJankLogMs >= UnifiedListScrollDiagnostics.JANK_LOG_INTERVAL_MS) {
                            lastJankLogMs = nowMs
                            Log.w(
                                UnifiedListScrollDiagnostics.TAG,
                                "jankFrame surface=$surface durationMs=${deltaNs / 1_000_000} ${extra()}",
                            )
                        }
                    }
                }
                lastFrameNs = frameTimeNanos
                if (posted && isScrolling()) choreographer.postFrameCallback(this)
                else posted = false
            }
        }
        fun start() {
            if (posted) return
            posted = true
            lastFrameNs = 0L
            choreographer.postFrameCallback(callback)
        }
        fun stop() {
            if (!posted) return
            posted = false
            choreographer.removeFrameCallback(callback)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stop()
        }
    }
}
