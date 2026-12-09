package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.observe.unifiedHit
import com.xmankevin.lightspot.ui.article.toRectPx

import android.content.Intent
import android.content.Context
import android.net.Uri
import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.util.video.VideoPlatformLauncher
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.ui.article.ArticleBlockList
import com.xmankevin.lightspot.data.article.ArticleLeadingTitlePolicy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.ui.article.ArticleDetailWindowDebugTracker
import android.os.SystemClock
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.util.video.VideoUrlParser
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.ui.unified.FluxLampEmptyState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope

@androidx.compose.runtime.Composable
internal fun ArticleScreenAnimatedBody(
    contentKey: String,
    article: FeedItem,
    uiState: ArticleScreenState,
    blocks: List<ArticleBlock>?,
    nativeListState: androidx.compose.foundation.lazy.LazyListState,
    pdfScrollStore: com.xmankevin.lightspot.ui.business.ArticlePdfScrollStore,
    navBarBottom: Dp,
    topBarHeightDp: Dp,
    displayedTitleForBody: String,
    /** 展示译文时的原文标题与原文块（交给正文去重按位置定位标题）；展示原文时为 null。 */
    sourceTitleForBody: String?,
    sourceBlocksForBody: List<ArticleBlock>?,
    wafUnlockInProgress: Boolean,
    wafRemainingSeconds: MutableIntState,
    podcastEntry: PodcastEntry?,
    playbackState: PlaybackState,
    onPodcastPlayPause: () -> Unit,
    onPodcastSeek: (Long) -> Unit,
    onPodcastExpand: () -> Unit,
    onPodcastRetry: () -> Unit,
    onTogglePodcastFavorite: (PodcastEntry) -> Unit,
    articlePodcastCardSelectedState: MutableState<Boolean>,
    articleFullscreenGallery: ArticleFullscreenGalleryController,
    mediaGalleryItems: List<ArticleMediaGalleryItem>,
    galleryBlocks: List<ArticleBlock>?,
    articleInsight: ArticleInsight?,
    articleInsights: Map<String, ArticleInsight>,
    relevanceAnchorTagToTopic: Map<String, String>,
    relevanceAnchorCustomTopics: Set<String>,
    suppressBodyListMotion: Boolean,
    backToTopMotionSuppress: Boolean,
    mediaDecodeReady: Boolean,
    scope: CoroutineScope,
    viewModel: HomeViewModel,
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    isDark: Boolean,
    cachedArticleMapState: MutableState<Map<String, FeedItem>>,
    /** 转屏后阅读位置纠正落地前为 true：这一两帧还是旧方向的偏移，不画。 */
    restoreVeiled: () -> Boolean = { false },
) {
    var articlePodcastCardSelected by articlePodcastCardSelectedState
    var cachedArticleMap by cachedArticleMapState
    val context = LocalContext.current
    AnimatedContent(
                                        targetState = contentKey,
                                        transitionSpec = {
                                            val toBlocks = targetState.startsWith("blocks_")
                                            val fromBlocks = initialState.startsWith("blocks_")
                                            when {
                                                // 错峰占位 → 真实正文：避免与外层 slide+fade 叠一层 200ms 交叉淡化，体感「先出字再闪一下刷新」
                                                initialState.startsWith("overlay_enter_hold") && toBlocks -> {
                                                    EnterTransition.None togetherWith ExitTransition.None
                                                }
                                                isArticleBodyPlaceholderContentKey(initialState) && toBlocks -> {
                                                    fadeIn(
                                                        animationSpec = tween(
                                                            ARTICLE_BODY_PLACEHOLDER_TO_BLOCKS_FADE_IN_MS,
                                                            easing = FastOutSlowInEasing,
                                                        ),
                                                    ) togetherWith fadeOut(
                                                        animationSpec = tween(
                                                            ARTICLE_BODY_PLACEHOLDER_TO_BLOCKS_FADE_OUT_MS,
                                                            easing = FastOutSlowInEasing,
                                                        ),
                                                    )
                                                }
                                                fromBlocks && targetState.startsWith("blocks_") -> {
                                                    if (initialState == targetState) {
                                                        EnterTransition.None togetherWith ExitTransition.None
                                                    } else {
                                                        fadeIn(
                                                            animationSpec = tween(140, easing = FastOutSlowInEasing),
                                                        ) togetherWith fadeOut(
                                                            animationSpec = tween(110, easing = FastOutSlowInEasing),
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    fadeIn(
                                                        animationSpec = tween(120, easing = FastOutSlowInEasing),
                                                    ) togetherWith fadeOut(
                                                        animationSpec = tween(100, easing = FastOutSlowInEasing),
                                                    )
                                                }
                                            }
                                        },
                                        label = "articleContentAnimated",
                                    ) { targetKey ->
                                        when {
                                            targetKey.startsWith("translation_pending") -> {
                                                ArticleLoadingPlaceholder(
                                                    title = resolveArticleDisplayTitle(
                                                        uiState.translation.showOriginal,
                                                        uiState.translation.translatedTitle,
                                                        article.title,
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(top = topBarHeightDp + 16.dp),
                                                )
                                            }
                                            targetKey.startsWith("loading_") -> {
                                                ArticleLoadingPlaceholder(
                                                    title = resolveArticleDisplayTitle(
                                                        uiState.translation.showOriginal,
                                                        uiState.translation.translatedTitle,
                                                        article.title,
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(top = topBarHeightDp + 16.dp),
                                                )
                                            }
                                            targetKey.startsWith("file_pdf_loading_") -> {
                                                val cachedKnown = when (val body = uiState.article.fileBody) {
                                                    is ArticleFileBody.PdfLoading -> body.cached
                                                    is ArticleFileBody.PdfReady -> true
                                                    else -> null
                                                }
                                                FluxLampEmptyState(
                                                    text = cachedKnown?.let { pdfLoadingText(cached = it) }.orEmpty(),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(top = topBarHeightDp + 16.dp),
                                                )
                                            }
                                            targetKey.startsWith("file_failed_") -> {
                                                ArticlePdfFailedTip(topPadding = topBarHeightDp + 16.dp)
                                            }
                                            targetKey.startsWith("file_unsupported_") -> {
                                                ArticleFileBodyTip(
                                                    text = "暂不支持在应用内打开这类文件",
                                                    icon = AppIconStore.AutoMirrored.Filled.OpenInNew,
                                                    topPadding = topBarHeightDp + 16.dp,
                                                    onClick = { openUrlInBrowser(context, article.link) },
                                                    cliId = "article.file.browse",
                                                )
                                            }
                                            targetKey.startsWith("file_pdf_") -> {
                                                val pdfReady = uiState.article.fileBody as? ArticleFileBody.PdfReady
                                                val placeholder: @Composable () -> Unit = {
                                                    FluxLampEmptyState(
                                                        text = pdfLoadingText(cached = true),
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(top = topBarHeightDp + 16.dp),
                                                    )
                                                }
                                                if (pdfReady == null) {
                                                    placeholder()
                                                } else {
                                                    com.xmankevin.lightspot.ui.business.ArticlePdfViewerHost(
                                                        pdfUri = Uri.parse(pdfReady.uri),
                                                        scrollStore = pdfScrollStore,
                                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                            top = topBarHeightDp + 16.dp,
                                                            bottom = 16.dp + navBarBottom + pageBottomEdgeClearance(),
                                                        ),
                                                        placeholder = placeholder,
                                                        failure = { ArticlePdfFailedTip(topPadding = topBarHeightDp + 16.dp) },
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .testTag("article_pdf_body")
                                                            .unifiedHit("article.pdf.body"),
                                                    )
                                                }
                                            }
                                            targetKey.startsWith("overlay_enter_hold") -> {
                                                ArticleLoadingPlaceholder(
                                                    title = displayedTitleForBody,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(top = topBarHeightDp + 16.dp),
                                                )
                                            }
                                            targetKey.startsWith("blocks_") -> {
                                                val nonNullBlocks = blocks ?: return@AnimatedContent
                                                val bodyBlocks = remember(
                                                    displayedTitleForBody, nonNullBlocks, sourceTitleForBody, sourceBlocksForBody,
                                                ) {
                                                    ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(
                                                        displayedTitleForBody, nonNullBlocks, sourceTitleForBody, sourceBlocksForBody,
                                                    )
                                                }
                                                if (BuildConfig.DEBUG && sourceTitleForBody != null && sourceBlocksForBody != null) {
                                                    val skipReason = remember(
                                                        displayedTitleForBody, nonNullBlocks, sourceTitleForBody, sourceBlocksForBody,
                                                    ) {
                                                        ArticleLeadingTitlePolicy.translatedTitleAlignmentSkipReason(
                                                            displayedTitleForBody, nonNullBlocks, sourceTitleForBody, sourceBlocksForBody,
                                                        )
                                                    }
                                                    LaunchedEffect(article.link, skipReason) {
                                                        if (skipReason != null &&
                                                            ArticleLeadingTitlePolicy.claimTranslatedTitleAlignmentLog(article.link, skipReason)
                                                        ) {
                                                            Log.i(
                                                                ARTICLE_DEBUG_TAG,
                                                                "translatedTitleAlignSkip reason=$skipReason link=${article.link}",
                                                            )
                                                        }
                                                    }
                                                }
                                                ArticleBlockList(
                                                    blocks = bodyBlocks,
                                                    listState = nativeListState,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer { alpha = if (restoreVeiled()) 0f else 1f }
                                                        .testTag("article_detail_body"),
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                        top = topBarHeightDp + 16.dp,
                                                        bottom = 16.dp + navBarBottom + pageBottomEdgeClearance(),
                                                    ),
                                                    displayTitle = displayedTitleForBody,
                                                    fullTextLoading = wafUnlockInProgress,
                                                    fullTextLoadingClientRender = uiState.article.wafUnlockClientRender,
                                                    fullTextLoadingRemainingSeconds = { wafRemainingSeconds.intValue },
                                                    autoSummaryEntry = uiState.article.currentArticleAutoSummary,
                                                    podcastEntry = podcastEntry,
                                                    playbackState = playbackState,
                                                    onPodcastPlayPause = onPodcastPlayPause,
                                                    onPodcastSeek = onPodcastSeek,
                                                    onPodcastExpand = onPodcastExpand,
                                                    onPodcastRetry = onPodcastRetry,
                                                    podcastCardSelected = articlePodcastCardSelected,
                                                    onPodcastCardSelect = { articlePodcastCardSelected = true },
                                                    onToggleFavorite = podcastEntry?.let { entry -> { onTogglePodcastFavorite(entry) } },
                                                    isFavorite = podcastEntry?.isFavorite == true,
                                                    onImageClick = { url, boundsInWindow ->
                                                        // 与实况验证 / 表内图同一规则：aspect 由 Coordinator 按 bounds 几何归一
                                                        val aspect = ArticleFullscreenGalleryCoordinator
                                                            .normalizeOpenAspectRatio(
                                                                boundsInWindow.toRectPx(),
                                                                ArticleFullscreenGalleryAnchorRegistry
                                                                    .peek(ArticleFullscreenGalleryAnchorKeys.remoteImage(url))
                                                                    ?.aspectRatio
                                                                    ?: 1f,
                                                            )
                                                        ArticleFullscreenGalleryCoordinator.openRemoteImage(
                                                            controller = articleFullscreenGallery,
                                                            url = url,
                                                            galleryItems = mediaGalleryItems,
                                                            sourceBlocks = galleryBlocks,
                                                            articleLink = article.link,
                                                            boundsInWindow = boundsInWindow.toRectPx(),
                                                            aspectRatio = aspect,
                                                            seedContext = context,
                                                        )
                                                    },
                                                    onSvgClick = { blockIndex, boundsInWindow ->
                                                        val anchorKey = ArticleFullscreenGalleryAnchorKeys.inlineSvg(
                                                            article.link,
                                                            blockIndex,
                                                        )
                                                        val aspect = ArticleFullscreenGalleryCoordinator
                                                            .normalizeOpenAspectRatio(
                                                                boundsInWindow.toRectPx(),
                                                                ArticleFullscreenGalleryAnchorRegistry.peek(anchorKey)
                                                                    ?.aspectRatio
                                                                    ?: 1f,
                                                            )
                                                        ArticleFullscreenGalleryCoordinator.openInlineSvg(
                                                            controller = articleFullscreenGallery,
                                                            blockIndex = blockIndex,
                                                            galleryItems = mediaGalleryItems,
                                                            sourceBlocks = galleryBlocks,
                                                            articleLink = article.link,
                                                            boundsInWindow = boundsInWindow.toRectPx(),
                                                            aspectRatio = aspect,
                                                        )
                                                    },
                                                    cachedArticles = cachedArticleMap,
                                                    readLinks = uiState.feed.readLinks,
                                                    favoriteLinks = uiState.feed.favoriteLinks,
                                                    onOpenArticle = { item -> articleSession.openArticle(item, isDark) },
                                                    currentArticle = article,
                                                    articleInsight = articleInsight,
                                                    articleInsights = articleInsights,
                                                    onFirstMediaReady = { mediaType ->
                                                        ArticleDetailWindowDebugTracker.markFirstMediaReady(
                                                            article.link,
                                                            uptimeMs = SystemClock.uptimeMillis(),
                                                            mediaType = mediaType,
                                                        )
                                                    },
                                                    relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                                    relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                                    isArticleClosing = uiState.article.isArticleClosing,
                                                    suppressBodyListMotion = suppressBodyListMotion || backToTopMotionSuppress,
                                                    allowMediaDecode = mediaDecodeReady,
                                                    onLinkClick = { url ->
                                                        val videoSource = com.xmankevin.lightspot.util.video.VideoSourceResolver.resolve(url)
                                                        Log.d(
                                                            "ArticleInlineLink",
                                                            "onLinkClick url=$url videoIsUnsupported=${videoSource is com.xmankevin.lightspot.util.video.VideoSource.Unsupported} " +
                                                                "cachedArticleMapKeys=${cachedArticleMap.keys}",
                                                        )
                                                        if (videoSource !is com.xmankevin.lightspot.util.video.VideoSource.Unsupported) {
                                                            val intent = com.xmankevin.lightspot.ui.VideoPlayerActivity.intentFor(
                                                                context = context,
                                                                blockId = "paragraph_video_${url.hashCode()}",
                                                                source = videoSource,
                                                                coverUrl = VideoUrlParser.parse(url)?.coverUrl
                                                            )
                                                            try {
                                                                context.startActivity(intent)
                                                            } catch (_: Exception) {
                                                                showDisplayToast(context, "无法打开视频", Toast.LENGTH_SHORT)
                                                            }
                                                        } else {
                                                            val cachedItem = cachedArticleMap[url]
                                                            if (cachedItem != null) {
                                                                Log.d("ArticleInlineLink", "hit cachedArticleMap openArticle link=${cachedItem.link}")
                                                                articleSession.openArticle(cachedItem, isDark)
                                                            } else {
                                                                scope.launch {
                                                                    val cachedFromStore = withContext(Dispatchers.IO) {
                                                                        articleSession.getCachedFeedItemByLink(url)
                                                                    }
                                                                    Log.d(
                                                                        "ArticleInlineLink",
                                                                        "store lookup url=$url cachedFromStore=${cachedFromStore?.link}",
                                                                    )
                                                                    if (cachedFromStore == null) {
                                                                        val all = withContext(Dispatchers.IO) {
                                                                            viewModel.getCachedFeedItemsOnly()
                                                                        }
                                                                        val needle = url.substringAfter("://")
                                                                            .removePrefix("www.")
                                                                            .substringBefore("?")
                                                                            .substringBefore("#")
                                                                            .trimEnd('/')
                                                                        val cands = all.mapNotNull {
                                                                            val n = it.link.substringAfter("://")
                                                                                .removePrefix("www.")
                                                                                .substringBefore("?")
                                                                                .substringBefore("#")
                                                                                .trimEnd('/')
                                                                            if (n == needle || n.contains(needle) || needle.contains(n)) it.link to n else null
                                                                        }
                                                                        Log.d(
                                                                            "ArticleInlineLink",
                                                                            "candidates needle=$needle cands=$cands cachedCount=${all.size}",
                                                                        )
                                                                    }
                                                                    if (cachedFromStore != null) {
                                                                        cachedArticleMap = cachedArticleMap + (url to cachedFromStore)
                                                                        articleSession.openArticle(cachedFromStore, isDark)
                                                                    } else {
                                                                        openUrlInBrowser(context, url)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onOpenExternalUrl = { url ->
                                                        if (!VideoPlatformLauncher.launchUrl(context, url)) {
                                                            openUrlInBrowser(context, url)
                                                        }
                                                    }
                                                )
                                            }
                                            else -> {
                                                ArticleNoBlocksPlaceholder(modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                    }

}

private fun openUrlInBrowser(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        showDisplayToast(context, "无法打开链接", Toast.LENGTH_SHORT)
    }
}

@Composable
private fun ArticlePdfFailedTip(topPadding: androidx.compose.ui.unit.Dp) {
    ArticleFileBodyTip(text = "无法打开这份 PDF", icon = AppIconStore.Default.Error, topPadding = topPadding)
}

/** 文件正文面的提示条：普通高度，左右 16dp，贴在顶栏下方。 */
@Composable
private fun ArticleFileBodyTip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    topPadding: androidx.compose.ui.unit.Dp,
    onClick: (() -> Unit)? = null,
    cliId: String? = null,
) {
    Box(Modifier.fillMaxSize().padding(top = topPadding, start = 16.dp, end = 16.dp)) {
        com.xmankevin.lightspot.ui.unified.UnifiedTip(
            text = text,
            icon = icon,
            onClick = onClick,
            cliId = cliId,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun pdfLoadingText(cached: Boolean): String =
    if (cached) "正在打开已缓存的 PDF" else "正在下载并加载 PDF 文件"
