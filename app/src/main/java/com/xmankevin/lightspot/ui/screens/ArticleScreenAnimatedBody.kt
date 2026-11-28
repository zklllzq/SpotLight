package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.article.toRectPx
import com.xmankevin.lightspot.ui.article.toIntRect

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.graphics.Color
import android.util.Log
import android.view.GestureDetector
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes
import com.xmankevin.lightspot.data.media.LivePhotoPairedAssetResolver
import com.xmankevin.lightspot.ui.article.LivePhotoStillHost
import com.xmankevin.lightspot.ui.unified.IconScaffolding
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.util.video.VideoPlatformLauncher
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.data.model.orderedMediaGalleryItems
import com.xmankevin.lightspot.ui.article.ArticleBlockList
import com.xmankevin.lightspot.data.article.resolveArticleTopBarTitleVisible
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import androidx.compose.foundation.layout.widthIn
import com.xmankevin.lightspot.ui.article.ArticleDetailWindowDebugTracker
import com.xmankevin.lightspot.data.article.collectInlineArticleLinks
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.theme.ProvideUiWidthDensity
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionTracker
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import com.xmankevin.lightspot.ui.unified.InferenceTaskListGroupPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.ui.screens.home.LocalFeedBackToTopLitePresentation
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import com.xmankevin.lightspot.ui.unified.glass.TopBarFrostedBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.drawable.BitmapDrawable
import com.xmankevin.lightspot.ui.business.UnifiedImageGallerySaver
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.business.VideoPlayerView
import com.xmankevin.lightspot.util.video.VideoUrlParser
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.ui.article.ArticleHeavyContentGateMemory
import com.xmankevin.lightspot.data.article.TransitionGate
import com.xmankevin.lightspot.R
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlinx.coroutines.yield
import androidx.core.view.doOnDetach
import com.github.chrisbanes.photoview.PhotoView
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
    navBarBottom: Dp,
    topBarHeightDp: Dp,
    displayedTitleForBody: String,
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
                                                ArticleBlockList(
                                                    blocks = nonNullBlocks,
                                                    listState = nativeListState,
                                                    modifier = Modifier.fillMaxSize().testTag("article_detail_body"),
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
                                                                        try {
                                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                                        } catch (_: Exception) {
                                                                            showDisplayToast(context, "无法打开链接", Toast.LENGTH_SHORT)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onOpenExternalUrl = { url ->
                                                        if (!VideoPlatformLauncher.launchUrl(context, url)) {
                                                            try {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                            } catch (_: Exception) {
                                                                showDisplayToast(context, "无法打开链接", Toast.LENGTH_SHORT)
                                                            }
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
