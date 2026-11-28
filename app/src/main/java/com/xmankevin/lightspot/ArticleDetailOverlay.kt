package com.xmankevin.lightspot

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.ui.article.rememberArticleHeavyContentReady
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import com.xmankevin.lightspot.ui.unified.LocalSharedArticleKey
import com.xmankevin.lightspot.ui.unified.FluxGrowPage
import com.xmankevin.lightspot.ui.screens.ArticleScreen
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.data.podcast.resolvePodcastArtworkUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/**
 * 竖屏文章详情覆盖层（[FluxGrowPage] 从卡片长出 + [ArticleScreen]）。
 * 从 [MainActivity] 的巨型 [LightSpotApp] lambda 中抽出，降低首次点击资讯卡时 ART 对整棵 lambda 的单次 JIT 体积，减轻转场与动画抢主线程。
 */
@Composable
fun ArticleDetailOverlay(
    visible: Boolean,
    sharedArticleKey: String?,
    inPlaceArticleSwitch: Boolean,
    isArticleClosing: Boolean,
    fastPath: Boolean,
    articleListState: LazyListState,
    viewModel: HomeViewModel,
    articlePodcastEntry: PodcastEntry?,
    playbackState: PlaybackState,
    expandedPodcastEntry: PodcastEntry?,
    podcastViewModel: PodcastViewModel,
    scope: CoroutineScope,
    context: Context,
    selectedArticle: FeedItem?,
    playPodcastWithProgress: (
        PodcastEntry,
        File,
        String?,
        Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
    onExpandFromArticle: (PodcastEntry) -> Unit,
) {
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val articleState by articleSession.article.collectAsStateWithLifecycle()
    // 收回播完前会话可能已清掉这篇，身份沿用最后一篇正文的归属栏目。
    val ownerTab = remember { intArrayOf(ArticlePresentationTab.HOME) }
    if (articleState.selectedArticle != null) ownerTab[0] = articleState.ownerTabOrHome()
    // 采样宿主包在长出层外面，和设置子页一样：缩放发生在采样里面，返回才缩得回卡片。
    // 宿主若包在长出层里面，采到的是没缩放的整页，返回就只剩淡出。
    com.xmankevin.lightspot.ui.unified.PortraitForegroundPageCaptureHost(
        publishAsForeground = visible || isArticleClosing,
    ) {
    FluxGrowPage(
        visible = visible,
        pad = false,
        backEnabled = visible && expandedPodcastEntry == null,
        onBack = { articleSession.closeArticle() },
        onCloseFinished = { articleSession.onArticleCloseAnimationFinished() },
        anchorIdentity = com.xmankevin.lightspot.ui.adaptive.articleLayerIdentity(ownerTab[0]),
    ) {
        CompositionLocalProvider(
            LocalSharedArticleKey provides sharedArticleKey,
            LocalListUnderOverlayActive provides isArticleClosing,
        ) {
                val enableHeavyArticleContent = inPlaceArticleSwitch || rememberArticleHeavyContentReady(
                    contentKey = sharedArticleKey,
                    enabled = true,
                    fastPath = fastPath,
                    isClosing = isArticleClosing,
                )
                ArticleScreen(
                    viewModel = viewModel,
                    onBack = { articleSession.closeArticle() },
                    backEnabled = expandedPodcastEntry == null,
                    enableHeavyArticleContent = enableHeavyArticleContent,
                    articleListState = articleListState,
                    podcastEntry = articlePodcastEntry,
                    playbackState = playbackState,
                    onGeneratePodcast = {
                        selectedArticle?.let { a ->
                            podcastViewModel.addArticlePodcast(a.link, a.title, a.source, a.pubDate, articleImageUrl = a.imageUrl)
                        }
                    },
                    onPodcastPlayPause = {
                        articlePodcastEntry?.let { entry ->
                            val controller = podcastViewModel.playback
                            if (playbackState.currentPodcastId == entry.id && playbackState.isPlaying) {
                                controller.pause()
                            } else if (playbackState.currentPodcastId == entry.id) {
                                controller.resume()
                            } else {
                                entry.audioFilePath?.let { path ->
                                    val file = File(context.filesDir, path)
                                    if (file.exists()) {
                                        val art = selectedArticle
                                        playPodcastWithProgress(
                                            entry,
                                            file,
                                            art?.title ?: entry.articleTitle,
                                            art?.imageUrl?.let { Uri.parse(it) } ?: resolvePodcastArtworkUri(context, entry),
                                            playbackState.currentPodcastId,
                                            playbackState.currentPositionMs,
                                            listOf(entry)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onPodcastSeek = { positionMs ->
                        articlePodcastEntry?.let { e ->
                            e.audioFilePath?.let { path ->
                                val f = File(context.filesDir, path)
                                if (f.exists()) {
                                    val art = selectedArticle
                                    scope.launch {
                                        val playback = podcastViewModel.playback
                                        val sp = playback.currentPlaybackSpeed()
                                        playback.seekToOrLoad(
                                            e.id,
                                            f,
                                            positionMs,
                                            art?.title ?: e.articleTitle ?: e.title,
                                            art?.imageUrl?.let { Uri.parse(it) } ?: resolvePodcastArtworkUri(context, e),
                                            playbackSpeed = sp
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onPodcastExpand = {
                        articlePodcastEntry?.let { onExpandFromArticle(it) }
                    },
                    onPodcastRetry = {
                        articlePodcastEntry?.let { podcastViewModel.retryPodcast(it) }
                    },
                    onTogglePodcastFavorite = { ent ->
                        podcastViewModel.toggleFavorite(ent) { link ->
                            viewModel.ensureFavoriteWithSilentSummary(link)
                        }
                    },
                )
        }
    }
    }
}
