package com.xmankevin.lightspot.ui.business
import android.view.LayoutInflater
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec
import com.xmankevin.lightspot.ui.unified.observe.screenNode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.util.video.ActiveVideoPlayerCoordinator
import kotlinx.coroutines.delay

/**
 * Fullscreen 态直链视频播放器（Dialog / Activity 共用）。
 *
 * 职责（Lane D 修订）：
 * - 始终先渲染 [coverUrl] 封面；首帧 ready 后 160ms crossfade 淡出
 * - 使用 `surface_type=texture_view`（见 `res/layout/exo_player_texture.xml`），保证 Compose 叠加正确
 * - [AndroidView] update 防闪断：`if (view.player !== player) view.player = player`
 * - 错误分类：区分网络 / 源不可用 / 其它，展示可点击的重试 UI
 * - 位置续播：进入时从 [ActiveVideoPlayerCoordinator.savedPositionMs] 取位置；
 *   按退出按钮时通过 [onDismiss] 调用，外部负责 release；同时 Coordinator 记录最新位置
 *
 * 调用约定：
 * - [blockId] 必须稳定，跨 Dialog/Activity 生命周期保持一致
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerView(
    videoUrl: String,
    coverUrl: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    blockId: String = videoUrl,
    mimeHint: String? = null,
    /**
     * 是否让关闭按钮避开系统状态栏（fullscreen Activity 场景需要，Dialog 嵌入场景不需要）。
     * 默认 false 兼容 Dialog 对话框内调用。
     */
    respectSafeArea: Boolean = false,
    /**
     * 是否用 SurfaceView 载体（HDR 视频全屏 Activity 场景，1.4.7.09 局部 HDR）。
     * - `true`：`exo_player_surface_view`（SurfaceView，支持 HDR passthrough；调用方窗口须 colorMode=hdr）
     * - `false`（默认）：`exo_player_texture`（TextureView，强制 tone-map HDR→SDR；Compose 叠层全屏覆盖层用，per-layer HDR 留 Phase 4）
     */
    useSurfaceView: Boolean = false,
    /**
     * 可选 Referer：diantv 等 CDN 校验 Referer 的直链需传入（如 `https://www.tmtpost.com/`），
     * ExoPlayer 经 [DefaultHttpDataSource] 带上 Referer + 桌面 UA 请求，避免 403。
     */
    preferredReferer: String? = null
) {
    val context = LocalContext.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val player = remember(blockId, preferredReferer) {
        val builder = ExoPlayer.Builder(context)
        if (!preferredReferer.isNullOrBlank()) {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .setDefaultRequestProperties(mapOf("Referer" to preferredReferer))
                .setConnectTimeoutMs(8000)
                .setReadTimeoutMs(8000)
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory))
        }
        builder.build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            setHandleAudioBecomingNoisy(true)
        }
    }

    var readyFirstFrame by remember(blockId) { mutableStateOf(false) }
    var isBuffering by remember(blockId) { mutableStateOf(true) }
    var errorKind by remember(blockId) { mutableStateOf<VideoPlayerErrorKind?>(null) }
    var retryTick by remember(blockId) { mutableIntStateOf(0) }
    // 真实视频像素比：`onVideoSizeChanged` 写入；封面缺失或比例不匹配时用于精确占位
    var videoAspectRatio by remember(blockId) { mutableStateOf<Float?>(null) }

    // 资源绑定：videoUrl / retryTick 改变时重建 MediaItem
    DisposableEffect(videoUrl, retryTick) {
        readyFirstFrame = false
        isBuffering = true
        errorKind = null

        val mediaItem = MediaItem.Builder()
            .setUri(videoUrl)
            .apply { mimeHint?.let { setMimeType(it) } }
            .build()

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        isBuffering = false
                        readyFirstFrame = true
                    }
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_ENDED -> {
                        isBuffering = false
                    }
                    Player.STATE_IDLE -> Unit
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                errorKind = classifyPlaybackError(error)
                isBuffering = false
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // ExoPlayer 解析到流元信息时最先触发（早于 STATE_READY / 首帧），
                // 此时即可拿到真实像素比，用于在封面淡出前渲染精确黑边占位；
                // 若源流异常上报了 0 尺寸，忽略本次更新，沿用上一个值或 null 回退路径。
                val w = videoSize.width
                val h = videoSize.height
                if (w > 0 && h > 0) {
                    val par = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
                    videoAspectRatio = (w * par) / h.toFloat()
                }
            }
        }
        player.addListener(listener)

        val resumeFrom = ActiveVideoPlayerCoordinator.savedPositionMs(blockId)
        player.setMediaItem(mediaItem, resumeFrom.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = true

        onDispose {
            val lastPos = player.currentPosition.coerceAtLeast(0L)
            ActiveVideoPlayerCoordinator.release(blockId, lastPos)
            player.removeListener(listener)
            player.release()
        }
    }

    // 周期性同步位置，防止用户按 close 时取到过期值（每秒一次够用）
    LaunchedEffect(blockId) {
        while (true) {
            delay(1000)
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (pos > 0) ActiveVideoPlayerCoordinator.release(blockId, pos)
            // 注意：此处仅写 positionMap，不清 owner（releaseNonDestructive 语义）
        }
    }

    Box(
        modifier = modifier
            .screenNode(
                ScreenNodeSpec(
                    id = "video.$blockId",
                    kind = "video",
                    meaning = "视频",
                    text = videoUrl,
                ),
            )
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // PlayerView 常驻
        AndroidView(
            factory = { ctx ->
                val layoutRes = if (useSurfaceView) R.layout.exo_player_surface_view else R.layout.exo_player_texture
                val view = LayoutInflater.from(ctx)
                    .inflate(layoutRes, null) as PlayerView
                view.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                view.useController = true
                view.controllerShowTimeoutMs = 3500
                view.player = player
                view
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize()
        )

        // 视频真实比例占位层：封面缺失（DirectStream 首帧解码失败等场景）时，
        // `onVideoSizeChanged` 拿到真实像素比后在视频将要呈现的区域内画一块深色占位，
        // 与 PlayerView `resize_mode=fit` 黑边区域对齐，避免全屏纯黑无参照。
        // 封面存在时由下面的 `UnifiedImage(Fit)` 同样按比例居中，无需此层。
        val showAspectPlaceholder = !readyFirstFrame &&
            coverUrl.isNullOrBlank() &&
            videoAspectRatio != null &&
            errorKind == null
        if (showAspectPlaceholder) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(videoAspectRatio!!)
                        .background(Color(0xFF111111))
                )
            }
        }

        // 封面 + 首帧淡出
        val coverAlpha by animateFloatAsState(
            targetValue = if (readyFirstFrame) 0f else 1f,
            animationSpec = tween(durationMillis = 160, easing = LinearEasing),
            label = "coverFade"
        )
        if (coverAlpha > 0.01f && !coverUrl.isNullOrBlank()) {
            // 全屏竖屏下强制 Fit：封面多为 16:9 横图，默认 Crop 会把高度撑满并裁两侧，
            // 视觉上变成「视频帧被超级放大」。Fit 保持原比例居中，上下留黑边与 PlayerView
            // `resize_mode=fit` 一致，首帧 ready 后 crossfade 不会出现跳变。
            UnifiedImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                crossfadeDurationMs = FeedCoverLoadCoordinator.COVER_CROSSFADE_MS,
                onImageCached = ::scheduleImageCachePersist,
            )
        }

        // Buffering 遮罩
        if (isBuffering && errorKind == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp
                )
            }
        }

        // 错误遮罩 + 重试
        errorKind?.let { kind ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable { retryTick++ },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp).fillMaxWidth()
                ) {
                    UnifiedIcon(
                        image = Icons.Default.Refresh,
                        contentDescription = "重试",
                        tint = MaterialTheme.colorScheme.onSurface,
                        size = UnifiedIconSize.Dp48,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = kind.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = kind.hint,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "轻触重试",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // 关闭按钮：Fullscreen 场景下避开状态栏（刘海/挖孔屏 statusBarsPadding），Dialog 场景保持紧贴边缘
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (respectSafeArea) Modifier.statusBarsPadding() else Modifier)
                .padding(8.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            UnifiedCircleButton(
                onClick = currentOnDismiss,
                icon = Icons.Default.Close,
                contentDescription = "关闭",
                containerColor = Color.Black.copy(alpha = 0.4f),
                iconTint = Color.White,
                useShadow = false,
                cliId = "article.video.close",
            )
        }
    }
}

internal enum class VideoPlayerErrorKind(val title: String, val hint: String) {
    Network(title = "网络异常", hint = "请检查网络后重试"),
    SourceUnavailable(title = "视频无法加载", hint = "源地址可能失效或格式不支持"),
    Unknown(title = "播放失败", hint = "发生未知错误");
}

private fun classifyPlaybackError(error: PlaybackException): VideoPlayerErrorKind {
    val code = error.errorCode
    return when {
        code in PlaybackException.ERROR_CODE_IO_UNSPECIFIED..PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            VideoPlayerErrorKind.Network
        code in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
            VideoPlayerErrorKind.SourceUnavailable
        else -> VideoPlayerErrorKind.Unknown
    }
}
