package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.content.Context
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.business.feed.FeedCoverDependencies
import com.xmankevin.lightspot.ui.business.feed.FeedCoverPrefetchEntry
import com.xmankevin.lightspot.ui.business.feed.FeedCoverViewportPrefetch
import com.xmankevin.lightspot.ui.unified.CardListSoftHoldMs
import com.xmankevin.lightspot.ui.unified.ProvideListScrollFlags
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 回顶落点视口封面 URL，供滚动期间预热 L1（扁平资讯列表）。 */
internal fun topFeedCoverUrlsForPrefetchItems(
    items: List<FeedItem>,
    limit: Int = TopFeedCoverPrefetchLimit,
): List<String> = topFeedCoverUrlsForPrefetch(listOf("list" to items), limit)

internal fun prefetchNewsFeedCoverUrls(
    urls: List<String>,
    scope: CoroutineScope,
    context: Context,
) {
    if (urls.isEmpty()) return
    scope.launch(Dispatchers.IO) {
        urls.forEach { url ->
            val warmed = FeedCoverDependencies.warmFeedCoverCoilFromRepository(context, url, 0)
            if (warmed) {
                FeedCoverLoadCoordinator.notifyRepositoryCoverWarmed(url)
            } else {
                FeedCoverLoadCoordinator.resolveCoverModelAsync(url) { url }
            }
        }
    }
}

/**
 * 资讯卡列表回顶会话：Lite 占位与 animateItem 抑制解耦，
 * 滚动结束后立即恢复完整卡/封面，placement 再抑制柔和档 hold 窗。
 */
@Stable
class NewsFeedBackToTopSession internal constructor(
    private val scope: CoroutineScope,
    private val context: Context,
) {
    var liteActive by mutableStateOf(false)
        private set
    var motionSuppress by mutableStateOf(false)
        private set
    val busy: Boolean get() = liteActive || motionSuppress
    private var motionSuppressJob: Job? = null

    fun onBackToTopProgress(inProgress: Boolean, coverPrefetchUrls: List<String> = emptyList()) {
        if (inProgress) {
            motionSuppressJob?.cancel()
            liteActive = true
            motionSuppress = true
            prefetchNewsFeedCoverUrls(coverPrefetchUrls, scope, context)
        } else {
            liteActive = false
            motionSuppressJob = scope.launch {
                delay(CardListSoftHoldMs.toLong())
                motionSuppress = false
            }
        }
    }

    /** 目录跳转 / 分流后锚点：与回顶同一套 Lite，禁止和 animateItem 叠滚。 */
    suspend fun withLiteScroll(
        coverPrefetchUrls: List<String> = emptyList(),
        block: suspend () -> Unit,
    ) {
        onBackToTopProgress(true, coverPrefetchUrls)
        try {
            block()
        } finally {
            onBackToTopProgress(false)
        }
    }
}

@Composable
fun rememberNewsFeedBackToTopSession(): NewsFeedBackToTopSession {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) { NewsFeedBackToTopSession(scope, context) }
}

/**
 * 资讯卡列表滚动降本：委托 [ProvideUnifiedListScroll]，保留回顶 Lite / 程序化滚动标记。
 * 故意不在滑动起停打 UI 交互保护窗（避免资源压力广播逼整树重组）。
 *
 * @param coverPrefetchEntries 建表函数：列表内资讯卡片按顺序的 Lazy key + 封面，由 [FeedCoverViewportPrefetch] 在后台调用。
 */
@Composable
fun ProvideNewsFeedListScroll(
    listState: LazyListState,
    session: NewsFeedBackToTopSession,
    coverPrefetchEntries: () -> List<FeedCoverPrefetchEntry>,
    surface: String = "news",
    content: @Composable () -> Unit,
) {
    FeedCoverViewportPrefetch(listState = listState, entries = coverPrefetchEntries)
    ProvideUnifiedListScroll(listState = listState, enableCardPool = true, surface = surface) {
        ProvideListScrollFlags(programmaticScrolling = { session.busy }) {
            CompositionLocalProvider(LocalFeedBackToTopLitePresentation provides session.liteActive) {
                content()
            }
        }
    }
}
