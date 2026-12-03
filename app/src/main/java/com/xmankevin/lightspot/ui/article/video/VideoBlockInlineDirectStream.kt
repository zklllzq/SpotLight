package com.xmankevin.lightspot.ui.article.video
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.cache.VideoCoverDiskPersist
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.ui.article.copyLivePhotoVideoFrameForGlass
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.util.video.ActiveVideoPlayerCoordinator
import com.xmankevin.lightspot.util.video.VideoSource
import kotlinx.coroutines.delay

/** Inline 播放状态机各阶段。 */
private enum class InlineStage { Cover, Preparing, BufferingHeavy, Playing, Paused, Error }

// -----------------------------------------------------------------------------
// DirectStream 的 Inline 状态机容器
// -----------------------------------------------------------------------------
@OptIn(UnstableApi::class)
@Composable
internal fun InlineDirectStreamContainer(
    block: ArticleBlock.VideoBlock,
    blockId: String,
    source: VideoSource.DirectStream,
    coverUrl: String?,
    articleLink: String?,
    blockInViewport: Boolean,
    onMediaRenderReady: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    var stage by remember(blockId) { mutableStateOf(InlineStage.Cover) }
    var errorText by remember(blockId) { mutableStateOf<String?>(null) }
    var retryTick by remember(blockId) { mutableIntStateOf(0) }
    var readyFirstFrame by remember(blockId) { mutableStateOf(false) }
    var mediaReadyReported by remember(blockId) { mutableStateOf(false) }

    // 仅在非 Cover 阶段创建 ExoPlayer，Cover 静态不占用资源
    val active = stage != InlineStage.Cover

    val player = remember(blockId, active) {
        if (!active) null else ExoPlayer.Builder(context).apply {
            setHandleAudioBecomingNoisy(true)
        }.build().apply {
            @Suppress("DEPRECATION")
            trackSelectionParameters = TrackSelectionParameters.Builder(context)
                .setMaxVideoBitrate(2_000_000)
                .build()
        }
    }

    // 资源绑定与 Coordinator 协作
    DisposableEffect(player, retryTick) {
        if (player == null) return@DisposableEffect onDispose { }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        readyFirstFrame = true
                        if (!mediaReadyReported) {
                            mediaReadyReported = true
                            onMediaRenderReady?.invoke("video_frame")
                        }
                        stage = if (player.playWhenReady) InlineStage.Playing else InlineStage.Paused
                    }
                    Player.STATE_BUFFERING -> {
                        if (!readyFirstFrame) stage = InlineStage.Preparing
                    }
                    Player.STATE_ENDED -> {
                        stage = InlineStage.Paused
                    }
                    Player.STATE_IDLE -> Unit
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!readyFirstFrame) return
                stage = if (isPlaying) InlineStage.Playing else InlineStage.Paused
            }
            override fun onPlayerError(error: PlaybackException) {
                errorText = mapErrorText(error)
                stage = InlineStage.Error
            }
        }
        player.addListener(listener)

        ActiveVideoPlayerCoordinator.pausePodcastIfPlayingWithFade(context)
        ActiveVideoPlayerCoordinator.acquire(blockId) {
            // 其他块抢占 token：静音 pause 即可，下次重入时按最新位置续播
            runCatching { player.pause() }
        }

        val mediaItem = MediaItem.Builder()
            .setUri(source.url)
            .apply { source.mimeHint?.let { setMimeType(it) } }
            .build()
        val resumeFrom = ActiveVideoPlayerCoordinator.savedPositionMs(blockId).coerceAtLeast(0L)
        player.setMediaItem(mediaItem, resumeFrom)
        player.prepare()
        player.playWhenReady = true
        stage = InlineStage.Preparing

        onDispose {
            val pos = player.currentPosition.coerceAtLeast(0L)
            ActiveVideoPlayerCoordinator.release(blockId, pos)
            player.removeListener(listener)
            player.release()
        }
    }

    // BufferingHeavy 升级：Preparing 超过 3s 仍未 ready → 升级
    LaunchedEffect(stage, blockId) {
        if (stage != InlineStage.Preparing) return@LaunchedEffect
        delay(3_000)
        if (stage == InlineStage.Preparing && !readyFirstFrame) {
            stage = InlineStage.BufferingHeavy
        }
    }

    // 周期性把最新位置回写 Coordinator，供 Fullscreen 接手
    LaunchedEffect(player, blockId) {
        if (player == null) return@LaunchedEffect
        while (true) {
            delay(1_000)
            val p = player.currentPosition.coerceAtLeast(0L)
            if (p > 0) ActiveVideoPlayerCoordinator.notePosition(blockId, p)
        }
    }

    // 可见性监听：滚出视口 → pause（保留 player 实例，未进入 Cover）
    LaunchedEffect(player, blockId, blockInViewport) {
        if (player == null) return@LaunchedEffect
        if (!blockInViewport) runCatching {
            player.pause()
        }
    }

    val isPaneActive = com.xmankevin.lightspot.ui.adaptive.LocalPaneActive.current
    var wasPlayingBeforeSuspend by remember(blockId) { mutableStateOf(false) }

    LaunchedEffect(isPaneActive, player) {
        if (player == null) return@LaunchedEffect
        if (!isPaneActive) {
            val isPlaying = player.playWhenReady && player.playbackState == Player.STATE_READY
            if (isPlaying || stage == InlineStage.Playing) {
                wasPlayingBeforeSuspend = true
                // 300ms 音量线性淡出到 0f 之后再 pause
                runCatching {
                    val steps = 10
                    for (i in steps downTo 0) {
                        player.volume = i / steps.toFloat()
                        delay(30)
                    }
                    player.pause()
                }
            }
        } else {
            if (wasPlayingBeforeSuspend) {
                wasPlayingBeforeSuspend = false
                // 在恢复瞬间，先让音量归零，开始 play，然后在 300ms 内线性淡入到 1f 恢复
                runCatching {
                    player.volume = 0f
                    player.play()
                    val steps = 10
                    for (i in 0..steps) {
                        player.volume = i / steps.toFloat()
                        delay(30)
                    }
                    player.volume = 1f
                }
            }
        }
    }

    // 返回键分层（plan §10-D.8）：Inline Playing → pause 不退出文章
    BackHandler(enabled = stage == InlineStage.Playing && player != null) {
        runCatching { player?.pause() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (stage) {
            InlineStage.Cover -> {
                CoverThumbnail(
                    coverUrl = coverUrl,
                    articleLink = articleLink,
                    blockKey = blockId,
                    onClick = { stage = InlineStage.Preparing }
                )
            }
            else -> {
                // 1.4.7.09 局部 HDR 门控：开关开 + 设备 capable + API 35+ 时内联视频走 SurfaceView + setDesiredHdrHeadroom
                // API 34 无 setDesiredHdrHeadroom 便捷方法，回落 TextureView（SDR）；全屏 VideoPlayerActivity 仍走窗口 HDR
                val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
                val isHdrCapable = ArticleImagePipeline.isHdrCapable(LocalArticleMedia.current)
                val useHdrSurface = shouldRenderHdr(hdrDisplayEnabled, isHdrCapable) &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM
                // 始终先叠封面：TextureView 路径 readyFirstFrame 后淡出；
                // HDR SurfaceView 路径封面常驻 View DisplayList（不 PixelCopy），供方案 B/C 采样，眼睛仍看 SurfaceView 视频
                val coverAlpha by animateFloatAsState(
                    targetValue = when {
                        useHdrSurface -> 1f
                        readyFirstFrame -> 0f
                        else -> 1f
                    },
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "coverFade"
                )
                if (!coverUrl.isNullOrBlank() && coverAlpha > 0.01f) {
                    val fadeCacheKey = articleLink?.takeIf { it.isNotBlank() }?.let { link ->
                        ArticleVideoCoverCacheKeys.diskKey(link, blockId, coverUrl)
                    }
                    val fadeCachedUri = remember(articleLink, blockId) {
                        if (!articleLink.isNullOrBlank()) {
                            VideoCoverDiskPersist.resolveDataUriSync(articleLink, blockId)
                        } else {
                            null
                        }
                    }
                    UnifiedImage(
                        model = coverUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        preferredReferer = articleLink,
                        memoryCacheKeyOverride = fadeCacheKey,
                        diskCacheKeyOverride = fadeCacheKey,
                        initialCachedDataUri = fadeCachedUri,
                        enableDataUriCache = fadeCachedUri != null,
                        onImageSizeResolved = { _, _ ->
                            if (!articleLink.isNullOrBlank() && fadeCachedUri == null) {
                                VideoCoverDiskPersist.schedulePersistFromCoil(
                                    context = context,
                                    articleLink = articleLink,
                                    blockKey = blockId,
                                    coverUrl = coverUrl,
                                )
                            }
                        },
                        onImageCached = { _, _ -> },
                        crossfadeDurationMs = FeedCoverLoadCoordinator.COVER_CROSSFADE_MS,
                    )
                }
                if (player != null) {
                    val layoutRes = if (useHdrSurface) R.layout.exo_player_surface_view else R.layout.exo_player_texture
                    var boundPlayerView by remember(blockId) { mutableStateOf<PlayerView?>(null) }
                    if (useHdrSurface) {
                        InlineVideoGlassFrameSlot(
                            blockId = blockId,
                            playerView = boundPlayerView,
                            sampling = stage == InlineStage.Playing || stage == InlineStage.Paused,
                        )
                    }
                    AndroidView(
                        factory = { ctx ->
                            val view = LayoutInflater.from(ctx)
                                .inflate(layoutRes, null) as PlayerView
                            view.layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            view.useController = true
                            view.controllerShowTimeoutMs = 2500
                            view.player = player
                            if (useHdrSurface) {
                                // 遍历找 PlayerView 内部 SurfaceView，调 setDesiredHdrHeadroom 启用 per-layer HDR
                                findSurfaceView(view)?.let { sv ->
                                    try {
                                        sv.setDesiredHdrHeadroom(4.0f)
                                        android.util.Log.i("LightSpot/HdrVideoInline", "setDesiredHdrHeadroom OK")
                                    } catch (e: Throwable) {
                                        android.util.Log.w("LightSpot/HdrVideoInline", "setDesiredHdrHeadroom fail: ${e.message}")
                                    }
                                }
                            }
                            boundPlayerView = view
                            view
                        },
                        update = { view ->
                            if (view.player !== player) view.player = player
                        },
                        onRelease = { view -> view.player = null },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                when (stage) {
                    InlineStage.Preparing -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    InlineStage.BufferingHeavy -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "缓冲中⋯",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    InlineStage.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.7f))
                                .clickable { retryTick++ },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "重试",
                                    tint = Color.White,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = displayCopyForUi(errorText ?: "播放失败", DisplayTextKind.Description),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "轻触重试",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    else -> Unit
                }

                // 右下角全屏按钮（Playing/Paused 才显示）
                if (stage == InlineStage.Playing || stage == InlineStage.Paused) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        // 画在列表采样层外，采列表与 HDR 视频帧槽；在层内只剩防自采后的空背板。
                        com.xmankevin.lightspot.ui.article.ArticleListChromePortal(
                            modifier = Modifier.size(40.dp),
                        ) {
                        UnifiedCircleButton(
                            onClick = {
                                val pos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                                player?.pause()
                                player?.playWhenReady = false
                                ActiveVideoPlayerCoordinator.notePosition(blockId, pos)
                                launchFullscreenActivity(
                                    context = context,
                                    blockId = blockId,
                                    source = source,
                                    coverUrl = coverUrl,
                                    articlePageUrl = articleLink,
                                )
                            },
                            icon = Icons.Default.OpenInFull,
                            contentDescription = "全屏播放",
                            modifier = Modifier.size(40.dp),
                            iconTint = Color.White,
                        )
                        }
                    }
                }
            }
        }
    }
}

private fun mapErrorText(error: PlaybackException): String {
    val code = error.errorCode
    return when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "网络不可用"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "视频加载失败"
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "视频不存在或已下架"
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "明文视频不支持播放"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "视频格式错误"
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "视频格式不兼容"
        else -> "播放出错"
    }
}

private const val InlineVideoGlassFrameMaxEdgePx = 480
private const val InlineVideoGlassFrameIntervalMs = 120L

/**
 * HDR 视频表面在页面采样里是个洞：按固定间隔截一帧报给 HDR 采样槽，圆钮的玻璃才采得到画面。
 * 截帧状态只在本函数里变，不带着整块内嵌播放器重组。
 */
@Composable
private fun InlineVideoGlassFrameSlot(
    blockId: String,
    playerView: PlayerView?,
    sampling: Boolean,
) {
    var videoSample by remember(blockId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    val listScrolling = com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress.current
    val fastScrolling = com.xmankevin.lightspot.ui.unified.LocalFastScrolling.current
    LaunchedEffect(playerView, sampling, listScrolling, fastScrolling) {
        val view = playerView ?: return@LaunchedEffect
        if (!sampling || listScrolling || fastScrolling) return@LaunchedEffect
        while (true) {
            val frame = copyLivePhotoVideoFrameForGlass(view, InlineVideoGlassFrameMaxEdgePx)
            if (frame != null) {
                val previous = videoSample
                videoSample = frame
                if (previous != null && previous !== frame) {
                    // 采样槽要等重组后才换成新帧，旧帧在这之前的绘制里仍可能被用到。
                    withFrameNanos { }
                    withFrameNanos { }
                    if (!previous.isRecycled) previous.recycle()
                }
            }
            kotlinx.coroutines.delay(InlineVideoGlassFrameIntervalMs)
        }
    }
    val frame = videoSample
    if (frame != null && !frame.isRecycled) {
        com.xmankevin.lightspot.ui.unified.hdr.ReportHdrGlassSampleSlot(
            key = "video-frame-$blockId",
            bitmap = frame,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
        ) {}
    }
}

/**
 * 1.4.7.09 遍历 PlayerView 子树找 SurfaceView（exo_player_surface_view 布局的 video surface）。
 * Media3 PlayerView 的 surface_type=surface_view 创建 SurfaceView 作为 video surface，
 * 但无公开 API 拿；遍历 child 找 SurfaceView 实例，用于调 setDesiredHdrHeadroom 启用 per-layer HDR。
 */
private fun findSurfaceView(root: android.view.View): android.view.SurfaceView? {
    if (root is android.view.SurfaceView) return root
    if (root is android.view.ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) ?: continue
            findSurfaceView(child)?.let { return it }
        }
    }
    return null
}
