package com.xmankevin.lightspot.ui.screens.home

import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.business.feed.FeedDisplayCopySource

/**
 * Debug 资讯列表滚动诊断：可见 lazy key、displayCopy 缺失、>20ms 帧耗时。
 * 仅 [BuildConfig.DEBUG] 生效；过滤 logcat tag `LS.Home.Feed` / `HomeListDebug`。
 */
object HomeFeedScrollDiagnostics {

    const val TAG = "LS.Home.Feed"
    const val TAG_SCROLL = "HomeListDebug"

    val enabled: Boolean = BuildConfig.DEBUG

    internal const val JANK_FRAME_NS = 20_000_000L
    internal const val SCROLL_LOG_INTERVAL_MS = 200L
    internal const val JANK_LOG_INTERVAL_MS = 120L

    fun extractFeedLinkFromLazyKey(key: String?): String? {
        if (key == null || !key.startsWith("feed_")) return null
        val httpIdx = key.indexOf("http")
        if (httpIdx < 0) return null
        return key.substring(httpIdx)
    }

    fun formatVisibleItems(layoutInfo: LazyListLayoutInfo): String =
        layoutInfo.visibleItemsInfo.joinToString(separator = "; ") { info ->
            val key = info.key.toString()
            "$key@idx${info.index}(h=${info.size}px)"
        }

    fun linksMissingFormattedTitle(
        layoutInfo: LazyListLayoutInfo,
        formattedTitles: Map<String, String>,
    ): List<String> = layoutInfo.visibleItemsInfo.mapNotNull { info ->
        val link = extractFeedLinkFromLazyKey(info.key.toString()) ?: return@mapNotNull null
        if (formattedTitles[link].isNullOrBlank()) link else null
    }
}

@Composable
fun HomeFeedScrollDiagnosticsEffect(
    listState: LazyListState,
    displayCopy: FeedDisplayCopySource,
    active: Boolean,
) {
    if (!HomeFeedScrollDiagnostics.enabled || !active) return

    val displayCopyState = rememberUpdatedState(displayCopy)
    val paneDrag = LocalAdaptivePaneDrag.current

    LaunchedEffect(listState) {
        var lastLogTime = 0L
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress,
            )
        }.collect { (idx, off, scrolling) ->
            if (paneDrag.inProgress()) return@collect
            if (!scrolling) return@collect
            val now = SystemClock.elapsedRealtime()
            if (now - lastLogTime < HomeFeedScrollDiagnostics.SCROLL_LOG_INTERVAL_MS) return@collect
            lastLogTime = now
            val layoutInfo = listState.layoutInfo
            val titles = displayCopyState.value.current.formattedTitles
            val missingTitles = HomeFeedScrollDiagnostics.linksMissingFormattedTitle(layoutInfo, titles)
            Log.d(
                HomeFeedScrollDiagnostics.TAG_SCROLL,
                "listScroll idx=$idx off=$off total=${layoutInfo.totalItemsCount} " +
                    "scrolling=${listState.isScrollInProgress} missingTitleLinks=${missingTitles.size} " +
                    "visibleCount=${layoutInfo.visibleItemsInfo.size}",
            )
            if (missingTitles.isNotEmpty()) {
                Log.d(
                    HomeFeedScrollDiagnostics.TAG_SCROLL,
                    "missingFormattedTitle count=${missingTitles.size} sample=${missingTitles.take(3)}",
                )
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scrolling = listState.isScrollInProgress
    DisposableEffect(listState, lifecycleOwner, scrolling) {
        if (!scrolling) return@DisposableEffect onDispose { }
        var lastFrameNs = 0L
        var lastJankLogMs = 0L
        var posted = false
        val choreographer = Choreographer.getInstance()
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (lastFrameNs > 0L && listState.isScrollInProgress &&
                    !paneDrag.inProgress()
                ) {
                    val deltaNs = frameTimeNanos - lastFrameNs
                    if (deltaNs > HomeFeedScrollDiagnostics.JANK_FRAME_NS) {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastJankLogMs >= HomeFeedScrollDiagnostics.JANK_LOG_INTERVAL_MS) {
                            lastJankLogMs = nowMs
                            val layoutInfo = listState.layoutInfo
                            val titles = displayCopyState.value.current.formattedTitles
                            val missing = HomeFeedScrollDiagnostics.linksMissingFormattedTitle(layoutInfo, titles)
                            Log.w(
                                HomeFeedScrollDiagnostics.TAG,
                                "jankFrame durationMs=${deltaNs / 1_000_000} idx=${listState.firstVisibleItemIndex} " +
                                    "off=${listState.firstVisibleItemScrollOffset} scrolling=${listState.isScrollInProgress} " +
                                    "missingTitles=${missing.size} visibleCount=${layoutInfo.visibleItemsInfo.size}",
                            )
                        }
                    }
                }
                lastFrameNs = frameTimeNanos
                if (posted && listState.isScrollInProgress) choreographer.postFrameCallback(this)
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
