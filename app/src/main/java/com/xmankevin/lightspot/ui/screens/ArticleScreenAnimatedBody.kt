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
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.readingContentSwap
import com.xmankevin.lightspot.ui.unified.readingContentTransition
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
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyStateOverlay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.IntState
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
    val fileBody = uiState.article.fileBody.takeIf { uiState.article.selectedArticle?.link == article.link }
    val pdfReady = fileBody as? ArticleFileBody.PdfReady
    var pdfOpenFailed by remember(article.link, pdfReady?.displayedUri) { mutableStateOf(false) }
    val topInset = topBarHeightDp + 16.dp
    val bottomInset = navBarBottom + 16.dp + pageBottomEdgeClearance()
    if (pdfReady != null && !pdfOpenFailed) {
        com.xmankevin.lightspot.ui.business.ArticlePdfEditionHost(
            body = pdfReady,
            scrollStore = pdfScrollStore,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = topInset, bottom = bottomInset),
            onFailure = { translated ->
                if (translated) articleSession.onPdfTranslationOpenFailed(article.link, pdfReady.displayedUri)
                else pdfOpenFailed = true
            },
            modifier = Modifier.fillMaxSize().testTag("article_pdf_body").unifiedHit("article.pdf.body"),
        )
    }
    // 内容先按原尺寸挂载，PDF 不参与透明度或尺寸动画。正文与空页面在同一个过渡里交叉淡化：
    // 切到加载、待翻译或网页渲染时，旧正文随空页面淡入而淡出，不当帧移除。进场等待（缓存命中）切到正文直接显示。
    val reading = contentKey.startsWith("blocks_") || contentKey.startsWith("file_unsupported_")
    val frame = if (reading) {
        ArticleReadingFrame(contentKey, blocks, displayedTitleForBody, sourceTitleForBody, sourceBlocksForBody)
    } else {
        ArticleReadingFrame(contentKey, null, displayedTitleForBody, null, null)
    }
    AnimatedContent(
        targetState = frame,
        contentKey = { it.key },
        transitionSpec = {
            if (initialState.key.startsWith("overlay_enter_hold_")) readingContentSwap() else readingContentTransition()
        },
        label = "articleContentAnimated",
    ) { shown ->
            val (targetKey, blocks, displayedTitleForBody, sourceTitleForBody, sourceBlocksForBody) = shown
            // 出场的列表不再写入活动阅读位置。
            val readingState = if (targetKey == contentKey) nativeListState else remember(nativeListState) {
                LazyListState(nativeListState.firstVisibleItemIndex, nativeListState.firstVisibleItemScrollOffset)
            }
                                        when {
                                            targetKey.startsWith("file_unsupported_") -> {
                                                ArticleFileBodyTip(
                                                    text = "暂不支持在应用内打开这类文件",
                                                    icon = AppIconStore.AutoMirrored.Filled.OpenInNew,
                                                    topPadding = topBarHeightDp + 16.dp,
                                                    onClick = { openUrlInBrowser(context, article.link) },
                                                    cliId = "article.file.browse",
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
                                                    listState = readingState,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer { alpha = if (restoreVeiled()) 0f else 1f }
                                                        .testTag("article_detail_body"),
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                        top = topBarHeightDp + 16.dp,
                                                        bottom = 16.dp + navBarBottom + pageBottomEdgeClearance(),
                                                    ),
                                                    displayTitle = displayedTitleForBody,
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
                                        }
    }
    ArticleEmptyPageOverlay(
        contentKey = contentKey,
        fileBody = fileBody,
        firstPdfContentDrawn = { pdfScrollStore.activeEdition.firstContentDrawn },
        pdfOpenFailed = pdfOpenFailed,
        browserRemainingSeconds = wafRemainingSeconds.takeIf { wafUnlockInProgress },
        clientRender = uiState.article.wafUnlockClientRender,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = topInset, bottom = bottomInset),
    )
}

/** 倒计时与 PDF 首帧在这里读取，每秒刷新只重组空页面浮层。 */
@Composable
private fun ArticleEmptyPageOverlay(
    contentKey: String,
    fileBody: ArticleFileBody?,
    firstPdfContentDrawn: () -> Boolean,
    pdfOpenFailed: Boolean,
    browserRemainingSeconds: IntState?,
    clientRender: Boolean,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
) {
    UnifiedEmptyStateOverlay(
        page = articleEmptyPage(
            contentKey, fileBody, firstPdfContentDrawn(), pdfOpenFailed,
            browserRemainingSeconds = browserRemainingSeconds?.intValue ?: 0,
            clientRender = clientRender,
        ),
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    )
}

private fun openUrlInBrowser(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        showDisplayToast(context, "无法打开链接", Toast.LENGTH_SHORT)
    }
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
