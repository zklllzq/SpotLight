package com.xmankevin.lightspot.ui.adaptive

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.screens.ArticleScreen
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.snapshots.Snapshot

/**
 * 横屏（父子级）文章窗格唯一宿主：资讯 Tab 右栏与设置/播客子栈 [ChildPaneRoute.ArticleFromSettings] 共用。
 *
 * 竖屏文章一律由 [com.xmankevin.lightspot.ArticleDetailOverlay] 承载；全仓 `ArticleScreen(` 调用点仅
 * 该 overlay 与本宿主两处（`NavigationSingleOwnerGuardTest` 锁定）。
 *
 * 本宿主只负责把文章播客条目与播放控制回调装配到 [ArticleScreen]；转场门控、栈操作、Push/Pop 动画由调用方决定。
 *
 * @param onExpandPodcast 文章内点击播客展开：首页右栏直接抬升全屏层；子栈经 [openSettingsTabPodcastForCrossTabReconcile] 归位。
 */
@Composable
fun ArticlePaneHost(
    article: FeedItem,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    allPodcasts: List<PodcastEntry>,
    context: Context,
    scope: CoroutineScope,
    onBack: () -> Unit,
    backEnabled: Boolean,
    enableHeavyArticleContent: Boolean,
    articleListState: LazyListState,
    reportShellChrome: Boolean,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onExpandPodcast: (PodcastEntry) -> Unit,
) {
    val articlePodcast = remember(article.link, allPodcasts) {
        allPodcasts.firstOrNull { it.articleLink == article.link }
    }
    ArticleScreen(
        viewModel = viewModel,
        onBack = onBack,
        backEnabled = backEnabled,
        reportShellChrome = reportShellChrome,
        enableHeavyArticleContent = enableHeavyArticleContent,
        articleListState = articleListState,
        displayArticle = article,
        podcastEntry = articlePodcast,
        playbackState = playbackState,
        onGeneratePodcast = {
            podcastViewModel.addArticlePodcast(
                article.link,
                article.title,
                article.source,
                article.pubDate,
                articleImageUrl = article.imageUrl,
            )
        },
        onPodcastPlayPause = {
            val entry = articlePodcast ?: return@ArticleScreen
            podcastViewModel.playbackController.handleEntryPrimaryTransport(
                entryId = entry.id,
                scope = scope,
                playDifferentEntry = {
                    val path = entry.audioFilePath ?: return@handleEntryPrimaryTransport
                    val file = File(context.filesDir, path)
                    if (file.exists()) {
                        playPodcastWithProgress(
                            entry,
                            file,
                            article.title,
                            article.imageUrl?.let { Uri.parse(it) }
                                ?: resolvePodcastArtworkUri(context, entry),
                            playbackState.currentPodcastId,
                            playbackState.currentPositionMs,
                            listOf(entry),
                        )
                    }
                },
            )
        },
        onPodcastSeek = { positionMs ->
            val entry = articlePodcast ?: return@ArticleScreen
            val path = entry.audioFilePath ?: return@ArticleScreen
            val file = File(context.filesDir, path)
            if (file.exists()) {
                scope.launch {
                    val speed = podcastViewModel.currentPlaybackSpeed()
                    podcastViewModel.playbackController.seekToOrLoad(
                        entry.id,
                        file,
                        positionMs,
                        article.title,
                        article.imageUrl?.let { Uri.parse(it) }
                            ?: resolvePodcastArtworkUri(context, entry),
                        playbackSpeed = speed,
                    )
                }
            }
        },
        onPodcastExpand = {
            articlePodcast?.let(onExpandPodcast)
        },
        onPodcastRetry = {
            articlePodcast?.let { podcastViewModel.retryPodcast(it) }
        },
        onTogglePodcastFavorite = { entry ->
            podcastViewModel.toggleFavorite(entry) { link ->
                viewModel.ensureFavoriteWithSilentSummary(link)
            }
        },
    )
}

/**
 * 正文窗格换篇时这一页用哪份滚动：当前这篇用壳层那份（转屏后接着读、打开时由壳层回顶）；
 * 换篇离开的那篇在离开当帧按壳层此刻的位置另起一份，退场时不跟着新篇跳回顶。
 */
@Composable
internal fun rememberPaneArticleListState(link: String, currentLink: String?, shared: LazyListState): LazyListState {
    val outgoing = remember(link) { arrayOfNulls<LazyListState>(1) }
    if (link == currentLink) return shared
    return outgoing[0] ?: shared.detachedCopy().also { outgoing[0] = it }
}

/** 按此刻位置另起一份滚动；只取一次，不订阅原滚动。 */
private fun LazyListState.detachedCopy(): LazyListState = Snapshot.withoutReadObservation {
    LazyListState(firstVisibleItemIndex, firstVisibleItemScrollOffset)
}
