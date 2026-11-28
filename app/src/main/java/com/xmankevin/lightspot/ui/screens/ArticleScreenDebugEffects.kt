package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionTracker
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.article.ArticleDetailWindowDebugTracker
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import kotlinx.coroutines.delay

/** Debug 构建：正文列表滚动位置日志（节流 200ms）与图片块统计日志；Release 直接返回。 */
@Composable
internal fun ArticleDebugScrollAndImageStatsLogs(
    nativeListState: LazyListState,
    effectiveHeavy: Boolean,
    article: FeedItem,
    articleBlocks: List<ArticleBlock>?,
) {
    var lastImageStatsSignature by remember(article.link) { mutableStateOf<String?>(null) }
    // 文章页列表滚动位置日志（节流 200ms），便于排查收起/滑动导致列表刷一次
    LaunchedEffect(nativeListState, effectiveHeavy) {
        if (!effectiveHeavy) return@LaunchedEffect
        if (!BuildConfig.DEBUG) return@LaunchedEffect
        var lastLogTime = 0L
        snapshotFlow {
            Triple(
                nativeListState.firstVisibleItemIndex,
                nativeListState.firstVisibleItemScrollOffset,
                nativeListState.layoutInfo.totalItemsCount
            )
        }.collect { (idx, off, total) ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastLogTime >= 200L) {
                Log.d(ARTICLE_DEBUG_TAG, "listScroll firstVisibleItemIndex=$idx firstVisibleItemScrollOffset=$off totalItemsCount=$total elapsedRealtime=$now")
                lastLogTime = now
            }
        }
    }
    LaunchedEffect(article.link, articleBlocks, effectiveHeavy) {
        if (!effectiveHeavy) return@LaunchedEffect
        if (!BuildConfig.DEBUG) return@LaunchedEffect
        val blocks = articleBlocks ?: return@LaunchedEffect
        if (blocks.isEmpty()) return@LaunchedEffect
        val stats = blocks.collectImageStats()
        val signature = "${stats.imageBlockCount}:${stats.inlineImageSpanCount}:${blocks.size}"
        if (signature != lastImageStatsSignature) {
            Log.d(
                ARTICLE_DEBUG_TAG,
                "article=${article.link} imageBlocks=${stats.imageBlockCount} inlineImageSpans=${stats.inlineImageSpanCount} totalBlocks=${blocks.size}"
            )
            lastImageStatsSignature = signature
        }
    }
}

/**
 * 文章详情窗口调试埋点：阅读会话随生命周期暂停/恢复、打开/关闭/动画就绪/图片与视频弹窗计数，
 * 离页时汇总为一条 detailWindowStats 日志。
 */
@Composable
internal fun ArticleDetailWindowDebugEffects(
    article: FeedItem,
    articleSession: ArticleSessionViewModel,
    lifecycleOwner: LifecycleOwner,
    isArticleClosing: Boolean,
    effectiveHeavy: Boolean,
    articleFullscreenGallery: ArticleFullscreenGalleryController,
    fullScreenVideoUrl: String?,
) {
    DisposableEffect(article.link, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> ArticleReadingSessionTracker.pauseSession()
                Lifecycle.Event.ON_RESUME -> ArticleReadingSessionTracker.resumeSession()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(article.link) {
        ArticleDetailWindowDebugTracker.markArticleOpened(
            article.link,
            uptimeMs = SystemClock.uptimeMillis()
        )
        onDispose {
            val snapshot = ArticleDetailWindowDebugTracker.consumeSnapshot(article.link)
            val preVecWindowSummary = articleSession
                .snapshotRecentPreVecChunkSummary(windowMs = 4_000L)
            Log.i(
                ARTICLE_WINDOW_DEBUG_TAG,
                "detailWindowStats link=${article.link} tooltipOverlayShows=${snapshot.tooltipOverlayShowCount} " +
                    "dialogShows=${snapshot.dialogShowCount} imageDialogShows=${snapshot.imageDialogShowCount} " +
                    "videoDialogShows=${snapshot.videoDialogShowCount} popupWindowShows=${snapshot.popupWindowShowCount} " +
                    "enterAnimationMs=${snapshot.enterAnimationMs ?: -1} " +
                    "exitAnimationMs=${snapshot.exitAnimationMs ?: -1} " +
                    "firstBodyReadyMs=${snapshot.firstBodyReadyMs ?: -1} " +
                    "firstMediaReadyMs=${snapshot.firstMediaReadyMs ?: -1} " +
                    "firstFrameSource=${snapshot.firstFrameSource ?: "unknown"} " +
                    "firstMediaType=${snapshot.firstMediaType ?: "unknown"} " +
                    "prevecChunks4s=${preVecWindowSummary.chunks} " +
                    "prevecStdChunks4s=${preVecWindowSummary.stdChunks} " +
                    "prevecEnhChunks4s=${preVecWindowSummary.enhChunks} " +
                    "prevecChunkTotalMs4s=${preVecWindowSummary.totalMs} " +
                    "prevecChunkMaxMs4s=${preVecWindowSummary.maxMs} " +
                    "prevecChunkAvgMs4s=${preVecWindowSummary.avgMs}"
            )
        }
    }
    LaunchedEffect(article.link, isArticleClosing) {
        if (!isArticleClosing) return@LaunchedEffect
        ArticleDetailWindowDebugTracker.markCloseStarted(
            article.link,
            uptimeMs = SystemClock.uptimeMillis(),
        )
        delay(NavTransitions.DETAIL_TRANSITION_DURATION_MS.toLong())
        ArticleDetailWindowDebugTracker.markExitAnimationReady(
            article.link,
            uptimeMs = SystemClock.uptimeMillis(),
        )
    }
    LaunchedEffect(article.link, effectiveHeavy) {
        if (effectiveHeavy) {
            ArticleDetailWindowDebugTracker.markAnimationReady(
                article.link,
                uptimeMs = SystemClock.uptimeMillis()
            )
        }
    }
    LaunchedEffect(articleFullscreenGallery.session) {
        if (articleFullscreenGallery.isVisible) {
            ArticleDetailWindowDebugTracker.markImageDialogShown(article.link)
        }
    }
    LaunchedEffect(fullScreenVideoUrl) {
        if (fullScreenVideoUrl != null) {
            ArticleDetailWindowDebugTracker.markVideoDialogShown(article.link)
        }
    }
}
