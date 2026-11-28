package com.xmankevin.lightspot.ui.article.video
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import com.xmankevin.lightspot.data.article.video.shouldFetchArticleVideoCover
import com.xmankevin.lightspot.data.article.video.shouldKeepArticleVideoCoverChrome
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.ui.article.articleBlockViewportVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.theme.LocalContentAreaBackground
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec
import com.xmankevin.lightspot.ui.unified.observe.screenNode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.xmankevin.lightspot.data.cache.VideoCoverDiskPersist
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.ui.VideoPlayerActivity
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.ui.business.ImageLoadingPlaceholder
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.util.video.ActiveVideoPlayerCoordinator
import com.xmankevin.lightspot.util.video.VideoProviderCoverFetcher
import com.xmankevin.lightspot.util.video.VideoSource
import com.xmankevin.lightspot.util.video.VideoPlatformLauncher
import com.xmankevin.lightspot.data.media.ArticleMediaUrlUsability
import com.xmankevin.lightspot.util.video.VideoSourceResolver
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 文章视频块固定 16:9 比例，与 Image/Renderer 对齐。 */
private val ArticleVideoAspectRatio = 16f / 9f

/**
 * 文章正文内视频块统一入口（Lane F 状态机实现）。
 *
 * 行为契约：
 * - DirectStream（Mp4 / Webm / Hls / Dash）：支持**就地**播放（Inline 状态机 Cover → Preparing → BufferingHeavy → Playing/Paused → Error），
 *   Inline 运行时点击「全屏」按钮跳 [VideoPlayerActivity]，断点位置双向续播
 * - YouTube / Vimeo / Bilibili / GenericIframe：不做 Inline 预览（见 plan §1.5），
 *   点击封面直接启动 [VideoPlayerActivity] 走 WebView 全屏
 * - Unsupported / cleartext：点击降级为系统浏览器（通过 [onOpenExternal]），并在封面上显示"外部打开"提示
 *
 * 输入：
 * - [blockId] 必须是**跨重组稳定**的 id（由 `ArticleBlockList.buildArticleBlockStableKeys` 产生，保证同 url 多块不串扰）
 * - [listState] 非 null 时启用就地播放，并用窗口相交判断可见性：滚出视口则 pause（不 release）
 *
 * 与旧版（NativeArticleRenderer 内私有的 VideoBlockView）差异：
 * - 旧版仅把 URL 往上传给 `onLinkClick` 让 ArticleScreen 做跳浏览器或 Dialog；
 *   新版内部完整处理播放，上层**不再**关心视频 URL。
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoBlockView(
    block: ArticleBlock.VideoBlock,
    blockId: String,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    articleLink: String? = null,
    onOpenExternal: (String) -> Unit = {},
    onMediaRenderReady: ((String) -> Unit)? = null,
    /** 与正文图片块一致：分帧后再挂载封面/Inline 播放器，减轻 LazyColumn 首帧 measure 负载。 */
    deferRenderFrames: Int = 0,
    /** false 时暂缓**首次**封面/播放器挂载，与列表首 measure 错峰；已挂上的封面不得因滑动拆掉。 */
    mediaDecodeAllowed: Boolean = true,
) {
    val context = LocalContext.current
    val media = LocalArticleMedia.current
    var frameDeferDone by remember(blockId, deferRenderFrames) {
        mutableStateOf(deferRenderFrames <= 0)
    }
    LaunchedEffect(blockId, deferRenderFrames) {
        if (deferRenderFrames <= 0) {
            frameDeferDone = true
            return@LaunchedEffect
        }
        frameDeferDone = false
        repeat(deferRenderFrames) { withFrameNanos { } }
        frameDeferDone = true
    }
    val videoSource = remember(block.url, block.provider) {
        VideoSourceResolver.resolve(block.url, providerHint = block.provider)
    }

    // 封面：block.poster > provider 猜测 > DirectStream 首帧 > 异步 provider；无 poster 时用视频 URL 抽帧避免黑底。
    val directFrameFallback = remember(videoSource) {
        (videoSource as? VideoSource.DirectStream)
            ?.takeIf { it.container == VideoSource.DirectStream.Container.Mp4 ||
                it.container == VideoSource.DirectStream.Container.Webm ||
                it.container == VideoSource.DirectStream.Container.Unknown }
            ?.url
    }
    var coverUrl by remember(blockId) {
        mutableStateOf(
            block.poster?.takeIf { ArticleMediaUrlUsability.isUsableRemotePoster(it) }
                ?: VideoProviderCoverFetcher.immediateGuessCoverUrl(videoSource)
                ?: directFrameFallback
        )
    }
    var coverChromeMounted by remember(blockId) { mutableStateOf(false) }
    val showCoverChrome = shouldKeepArticleVideoCoverChrome(
        frameDeferDone = frameDeferDone,
        mediaDecodeAllowed = mediaDecodeAllowed,
        coverChromeAlreadyMounted = coverChromeMounted,
        hasReadyCoverUrl = !coverUrl.isNullOrBlank(),
    )
    SideEffect {
        if (showCoverChrome) coverChromeMounted = true
    }
    val allowNewCoverFetch = shouldFetchArticleVideoCover(
        frameDeferDone = frameDeferDone,
        mediaDecodeAllowed = mediaDecodeAllowed,
    )
    LaunchedEffect(blockId, articleLink) {
        val link = articleLink ?: return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) {
            media.getVideoCoverUrlForBlock(link, blockId)
        }
        if (!cached.isNullOrBlank()) coverUrl = cached
    }
    LaunchedEffect(blockId, videoSource, allowNewCoverFetch) {
        if (!allowNewCoverFetch) return@LaunchedEffect
        val resolved = runCatching {
            VideoProviderCoverFetcher.fetchCoverUrl(videoSource, posterHint = block.poster)
        }.getOrNull()
        if (!resolved.isNullOrBlank() && resolved != coverUrl) coverUrl = resolved
    }
    LaunchedEffect(blockId, articleLink, coverUrl) {
        val link = articleLink ?: return@LaunchedEffect
        val url = coverUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            media.upsertArticleVideoCoverItem(
                link,
                VideoCoverCachedItem(
                    blockKey = blockId,
                    videoUrl = block.url,
                    coverUrl = url,
                ),
            )
        }
    }

    // 仅在外层 LazyColumn 提供 listState 时启用就地播放；嵌套（QuoteBlock / CollapsibleBlock 递归）场景走封面点击→全屏兜底
    val canInline = listState != null && videoSource is VideoSource.DirectStream
    val onOpenExternalState by rememberUpdatedState(onOpenExternal)
    var blockInViewport by remember(blockId) { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .then(
                if (listState != null) {
                    Modifier.articleBlockViewportVisibility { blockInViewport = it }
                } else {
                    Modifier
                }
            )
    ) {
        // 暗色外开槽：一律抬中灰（截图像素证实「有废封面」时仍走卡底+#000罩≈纯黑）。亮色不改。
        val videoSlotShape = RoundedCornerShape(12.dp)
        val unsupportedUsableCover = coverUrl?.takeIf {
            videoSource is VideoSource.Unsupported && ArticleMediaUrlUsability.isUsableRemotePoster(it)
        }
        val articleChromeDark = LocalContentAreaBackground.current.luminance() < 0.5f
        val elevateDarkUnsupportedSlot =
            videoSource is VideoSource.Unsupported && articleChromeDark
        val videoSlotBg = if (elevateDarkUnsupportedSlot) {
            VideoExternalOpenEmptySlotDark
        } else {
            LocalCardPanelBackground.current
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ArticleVideoAspectRatio)
                .screenNode(
                    ScreenNodeSpec(
                        id = "video.$blockId",
                        kind = "video",
                        meaning = "视频",
                        text = block.url,
                    ),
                )
                .clip(videoSlotShape)
                .background(videoSlotBg)
        ) {
            if (!showCoverChrome) {
                VideoBlockDeferPlaceholder()
            } else when (videoSource) {
                is VideoSource.DirectStream -> {
                    if (listState != null) {
                        InlineDirectStreamContainer(
                            block = block,
                            blockId = blockId,
                            source = videoSource,
                            coverUrl = coverUrl,
                            articleLink = articleLink,
                            blockInViewport = blockInViewport,
                            onMediaRenderReady = onMediaRenderReady,
                        )
                    } else {
                        CoverThumbnail(
                            coverUrl = coverUrl,
                            articleLink = articleLink,
                            blockKey = blockId,
                            onImageDecoded = { onMediaRenderReady?.invoke("video_cover") },
                            onClick = {
                                launchFullscreenActivity(
                                    context = context,
                                    blockId = blockId,
                                    source = videoSource,
                                    coverUrl = coverUrl
                                )
                            }
                        )
                    }
                }
                is VideoSource.YoutubeEmbed,
                is VideoSource.VimeoEmbed,
                is VideoSource.BilibiliEmbed,
                is VideoSource.TencentVideoEmbed,
                is VideoSource.YoukuEmbed,
                is VideoSource.IqiyiEmbed,
                is VideoSource.GenericIframe -> {
                    CoverThumbnail(
                        coverUrl = coverUrl,
                        articleLink = articleLink,
                        blockKey = blockId,
                        onImageDecoded = { onMediaRenderReady?.invoke("video_cover") },
                        onClick = {
                            launchFullscreenActivity(
                                context = context,
                                blockId = blockId,
                                source = videoSource,
                                coverUrl = coverUrl
                            )
                        }
                    )
                }
                is VideoSource.DiantvEmbed -> {
                    DiantvEmbedCoverLauncher(
                        blockId = blockId,
                        source = videoSource,
                        coverUrl = coverUrl,
                        articleLink = articleLink,
                        onMediaRenderReady = onMediaRenderReady,
                        onOpenExternalState = onOpenExternalState
                    )
                }
                is VideoSource.Unsupported -> {
                    CoverThumbnail(
                        // 废海报 URL 不得当 hasCover，否则仍走卡底 #1A1A1A，暗色页上等于没改。
                        coverUrl = unsupportedUsableCover,
                        articleLink = articleLink,
                        blockKey = blockId,
                        unsupported = true,
                        onImageDecoded = { onMediaRenderReady?.invoke("video_cover") },
                        onClick = {
                            openExternalVideo(context, videoSource, videoSource.url, onOpenExternalState)
                        }
                    )
                }
            }
        }

        // iframe 类嵌入视频（YouTube/Vimeo/B 站/GenericIframe）与未知平台下方常驻「在 <provider> 打开」胶囊按钮：
        // 兜底视频因所有者禁嵌（YouTube 150/152 等）或无法识别平台时，给用户一条稳定的外部入口。
        // DirectStream 已能内嵌播放，不再追加。
        val externalOpen = rememberExternalOpenDescriptor(videoSource)
        if (externalOpen != null) {
            Spacer(modifier = Modifier.height(8.dp))
            UnifiedCapsuleButton(
                onClick = {
                    openExternalVideo(context, videoSource, externalOpen.url, onOpenExternalState)
                },
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                text = externalOpen.label
            )
        }
    }

    // 可见性兜底：不在可视区时通知 Coordinator 释放 token（具体释放由 Inline 状态机内的 DisposableEffect 触发）
    if (canInline && showCoverChrome) {
        LaunchedEffect(blockInViewport, blockId) {
            if (!blockInViewport && ActiveVideoPlayerCoordinator.isOwnerOf(blockId)) {
                ActiveVideoPlayerCoordinator.forceReleaseCurrent()
            }
        }
    }
}

@Composable
private fun VideoBlockDeferPlaceholder() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        ImageLoadingPlaceholder(useShimmer = true)
    }
}

// -----------------------------------------------------------------------------
// Cover 缩略图（iframe / Unsupported 分支直接用；DirectStream 的 Cover 阶段复用）
// -----------------------------------------------------------------------------
@Composable
internal fun CoverThumbnail(
    coverUrl: String?,
    articleLink: String?,
    blockKey: String? = null,
    unsupported: Boolean = false,
    onImageDecoded: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var decodeReported by remember(coverUrl) { mutableStateOf(false) }
    val context = LocalContext.current
    val cacheKeyOverride = remember(coverUrl, articleLink, blockKey) {
        if (
            !coverUrl.isNullOrBlank() &&
            !articleLink.isNullOrBlank() &&
            !blockKey.isNullOrBlank()
        ) {
            ArticleVideoCoverCacheKeys.diskKey(articleLink, blockKey, coverUrl)
        } else {
            null
        }
    }
    val cachedDataUri = remember(articleLink, blockKey) {
        if (!articleLink.isNullOrBlank() && !blockKey.isNullOrBlank()) {
            VideoCoverDiskPersist.resolveDataUriSync(articleLink, blockKey)
        } else {
            null
        }
    }
    val hasCover = !coverUrl.isNullOrBlank()
    // 外开：必须等封面真正解码成功才走「罩黑+白字」；否则露出父级抬高槽底（暗色 #8A8A8A）。
    var coverPainted by remember(coverUrl) { mutableStateOf(false) }
    LaunchedEffect(unsupported, hasCover) {
        if (unsupported && !hasCover && !decodeReported) {
            decodeReported = true
            onImageDecoded?.invoke()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (hasCover) {
            UnifiedImage(
                model = coverUrl,
                contentDescription = "视频封面",
                modifier = Modifier.fillMaxSize(),
                preferredReferer = articleLink,
                memoryCacheKeyOverride = cacheKeyOverride,
                diskCacheKeyOverride = cacheKeyOverride,
                initialCachedDataUri = cachedDataUri,
                enableDataUriCache = cachedDataUri != null,
                // 与正文图片组件一致：loading 空槽位，避免缓存命中时 loadErrorColor 背景闪一下
                loadingContent = {},
                onImageSizeResolved = { _, _ ->
                    coverPainted = true
                    if (!decodeReported) {
                        decodeReported = true
                        onImageDecoded?.invoke()
                    }
                    if (
                        !articleLink.isNullOrBlank() &&
                        !blockKey.isNullOrBlank() &&
                        cachedDataUri == null
                    ) {
                        VideoCoverDiskPersist.schedulePersistFromCoil(
                            context = context,
                            articleLink = articleLink,
                            blockKey = blockKey,
                            coverUrl = coverUrl,
                        )
                    }
                },
                onImageCached = { _, _ -> },
                crossfadeDurationMs = FeedCoverLoadCoordinator.COVER_CROSSFADE_MS,
            )
            if (unsupported && !coverPainted) {
                // 废封面 / 加载中：禁止 0.45 黑罩把暗色槽压回近 #000（截图实测纯黑）。
                VideoExternalOpenChrome(onCover = false)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = when {
                                    !unsupported -> 0.3f
                                    // 外开有真封面：轻罩即可，禁止 0.45 把槽缘也吃掉
                                    else -> 0.22f
                                },
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (unsupported) {
                        VideoExternalOpenChrome(onCover = true)
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "播放",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
            }
        } else if (unsupported) {
            VideoExternalOpenChrome(onCover = false)
        } else {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "播放",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

/** 未知平台 / 无封面：居中示意，禁止角标小字 + 黑底空槽。 */
@Composable
private fun VideoExternalOpenChrome(onCover: Boolean) {
    val scheme = MaterialTheme.colorScheme
    // 跟资讯页底 luminance 同步；亮色保持最初 primary@0.14，不抬色。
    val articleChromeDark = LocalContentAreaBackground.current.luminance() < 0.5f
    val iconTint = if (onCover) Color.White else scheme.primary
    val titleColor = if (onCover) Color.White else scheme.onSurface
    val bodyColor = if (onCover) {
        Color.White.copy(alpha = 0.86f)
    } else {
        scheme.onSurfaceVariant
    }
    val glyphBg = when {
        onCover -> Color.White.copy(alpha = 0.18f)
        articleChromeDark -> VideoExternalOpenEmptyGlyphDark
        else -> scheme.primary.copy(alpha = 0.14f) // 亮色：保持最初样式，不抬色
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(glyphBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        DisplayText(
            text = "外部打开",
            kind = DisplayTextKind.Title,
            style = MaterialTheme.typography.titleSmall,
            color = titleColor,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        DisplayText(
            text = "此来源暂不支持应用内播放",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodySmall,
            color = bodyColor,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 仅暗色外开空槽抬色。页底 #000 → 槽 #8A8A8A（截图证实废封面+黑罩会压成纯黑，必须够亮）。
 * 亮色不走本常量。
 */
private val VideoExternalOpenEmptySlotDark = Color(0xFF8A8A8A)

/** 暗色外开圆标（槽 #8A8A8A → 标 #9E9E9E）。 */
private val VideoExternalOpenEmptyGlyphDark = Color(0xFF9E9E9E)

/**
 * 外部打开入口描述：文案 + 目标 URL。
 * iframe 类嵌入与未知平台返回非空；DirectStream 能内嵌，返回 null。
 */
private data class ExternalOpenDescriptor(val label: String, val url: String)

@Composable
private fun rememberExternalOpenDescriptor(source: VideoSource): ExternalOpenDescriptor? =
    remember(source) {
        when (source) {
            is VideoSource.YoutubeEmbed -> ExternalOpenDescriptor(
                label = "在 YouTube 打开",
                url = source.originalUrl
            )
            is VideoSource.VimeoEmbed -> ExternalOpenDescriptor(
                label = "在 Vimeo 打开",
                url = source.originalUrl
            )
            is VideoSource.BilibiliEmbed -> ExternalOpenDescriptor(
                label = "在哔哩哔哩打开",
                url = source.originalUrl
            )
            is VideoSource.TencentVideoEmbed -> ExternalOpenDescriptor(
                label = "在腾讯视频打开",
                url = source.originalUrl
            )
            is VideoSource.YoukuEmbed -> ExternalOpenDescriptor(
                label = "在优酷打开",
                url = source.originalUrl
            )
            is VideoSource.IqiyiEmbed -> ExternalOpenDescriptor(
                label = "在爱奇艺打开",
                url = source.originalUrl
            )
            is VideoSource.GenericIframe -> ExternalOpenDescriptor(
                label = "在浏览器打开",
                url = source.originalUrl.ifBlank { source.embedUrl }
            )
            is VideoSource.DiantvEmbed -> ExternalOpenDescriptor(
                label = "在浏览器打开",
                url = source.playerUrl
            )
            is VideoSource.Unsupported -> ExternalOpenDescriptor(
                label = "在浏览器打开",
                url = source.url,
            )
            is VideoSource.DirectStream -> null
        }
    }

private fun openExternalVideo(
    context: android.content.Context,
    source: VideoSource,
    fallbackUrl: String,
    onOpenExternal: (String) -> Unit,
) {
    if (!VideoPlatformLauncher.launch(context, source)) {
        onOpenExternal(fallbackUrl)
    }
}

internal fun launchFullscreenActivity(
    context: android.content.Context,
    blockId: String,
    source: VideoSource,
    coverUrl: String?
) {
    val intent = VideoPlayerActivity.intentFor(
        context = context,
        blockId = blockId,
        source = source,
        coverUrl = coverUrl
    )
    runCatching { context.startActivity(intent) }
}

/**
 * diantv 视频封面点击入口：与 B 站一致，点击立即 [launchFullscreenActivity] 全屏 WebView 加载 player 页应用内播放。
 */
@Composable
private fun DiantvEmbedCoverLauncher(
    blockId: String,
    source: VideoSource.DiantvEmbed,
    coverUrl: String?,
    articleLink: String?,
    onMediaRenderReady: ((String) -> Unit)?,
    onOpenExternalState: (String) -> Unit
) {
    val context = LocalContext.current
    CoverThumbnail(
        coverUrl = coverUrl,
        articleLink = articleLink,
        blockKey = blockId,
        onImageDecoded = { onMediaRenderReady?.invoke("video_cover") },
        onClick = {
            // 与 B 站一致：立即全屏 WebView 加载 player 页应用内播放，不 enrich
            launchFullscreenActivity(
                context = context,
                blockId = blockId,
                source = source,
                coverUrl = coverUrl
            )
        }
    )
}
