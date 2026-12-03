package com.xmankevin.lightspot.ui.article

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.LayoutInflater
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.unified.LocalFastScrolling
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.display.HdrLayerController
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal const val LivePhotoGlassFrameMaxEdgePx = 720
/** 列表滑动时 PixelCopy 会直接掉帧；玻璃采样间隔不得低于约 2 帧。 */
internal const val LivePhotoGlassFrameIntervalMs = 96L
/** 实况视频 per-layer HDR headroom（相对 SDR 白）。过低肉眼几乎无 HDR。 */
internal const val LivePhotoVideoHdrHeadroom = 6.0f

/**
 * 对 ExoPlayer 内 [SurfaceView] 启用局部 HDR。
 * 须与正文内联视频 / UltraHdr 静图一致：优先 [SurfaceView.setDesiredHdrHeadroom]（API 35+），
 * 再辅以 [HdrLayerController]；仅写 SurfaceControl 在 ColorOS 上常无可见效果。
 */
internal fun applyLivePhotoVideoHdr(
    surfaceView: SurfaceView,
    hdrController: HdrLayerController,
    headroom: Float = LivePhotoVideoHdrHeadroom,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        try {
            surfaceView.setDesiredHdrHeadroom(headroom)
            android.util.Log.w(
                "LightSpot/LivePhotoVideo",
                "setDesiredHdrHeadroom OK headroom=$headroom",
            )
        } catch (t: Throwable) {
            android.util.Log.w(
                "LightSpot/LivePhotoVideo",
                "setDesiredHdrHeadroom fail: ${t.message}",
            )
        }
    }
    hdrController.applyHdr(surfaceView.surfaceControl, headroom)
}

@OptIn(UnstableApi::class)
@Composable
internal fun LivePhotoVideoLayer(
    bytes: ByteArray,
    mp4Offset: Int,
    playing: Boolean,
    modifier: Modifier = Modifier,
    hdrEnabled: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    onPlaybackEnded: () -> Unit = {},
    onGlassFrame: (Bitmap) -> Unit = {},
    onFirstFrame: () -> Unit = {},
    /** 方案 C 角标采视频帧才开；禁止列表滑动时无脑 PixelCopy。 */
    enableGlassFrameSample: Boolean = false,
) {
    val context = LocalContext.current
    val paneActive = LocalPaneActive.current
    var clip by remember(bytes, mp4Offset) { mutableStateOf<File?>(null) }
    LaunchedEffect(bytes, mp4Offset) {
        clip = withContext(Dispatchers.IO) {
            runCatching {
                if (mp4Offset < 0 || mp4Offset >= bytes.size) return@runCatching null
                val file = File(context.cacheDir, "livephoto_${bytes.size}_$mp4Offset.mp4")
                val expected = (bytes.size - mp4Offset).toLong()
                if (!file.exists() || file.length() != expected) {
                    file.outputStream().use { out ->
                        out.write(bytes, mp4Offset, bytes.size - mp4Offset)
                    }
                }
                file
            }.getOrNull()
        }
    }
    if (clip == null || !playing || !paneActive) return
    val clipFile = clip ?: return
    val useHdrSurface = hdrEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val player = remember(clipFile.absolutePath, useHdrSurface) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(clipFile.toUri()))
            prepare()
            playWhenReady = true
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    val endedState = rememberUpdatedState(onPlaybackEnded)
    val firstFrameState = rememberUpdatedState(onFirstFrame)
    val resizeMode = if (contentScale == ContentScale.Crop) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    } else {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val hdrController = remember { HdrLayerController() }
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    // SurfaceView 不吃 View.alpha（会挖黑洞）；首帧前 INVISIBLE，TextureView 用 alpha=0
    var surfaceRevealed by remember(clipFile.absolutePath, useHdrSurface) { mutableStateOf(false) }
    fun applyLiveVideoReveal(view: PlayerView, revealed: Boolean) {
        if (useHdrSurface) {
            view.visibility = if (revealed) View.VISIBLE else View.INVISIBLE
            view.alpha = 1f
        } else {
            view.visibility = View.VISIBLE
            view.alpha = if (revealed) 1f else 0f
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val dur = player.duration
                    if (dur > 0) player.seekTo(dur)
                    player.pause()
                    endedState.value()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                endedState.value()
            }
            override fun onRenderedFirstFrame() {
                surfaceRevealed = true
                playerViewHolder[0]?.let { pv ->
                    applyLiveVideoReveal(pv, true)
                    if (useHdrSurface) {
                        findLivePhotoSurfaceView(pv)?.let { sv ->
                            applyLivePhotoVideoHdr(sv, hdrController)
                        }
                    }
                }
                firstFrameState.value()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val glassFrameSink = rememberUpdatedState(onGlassFrame)
    val listScrolling = LocalListScrollInProgress.current
    val fastScrolling = LocalFastScrolling.current
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val layout = if (useHdrSurface) R.layout.exo_player_surface_view else R.layout.exo_player_texture
            val playerView = (LayoutInflater.from(ctx).inflate(layout, null) as PlayerView).apply {
                playerViewHolder[0] = this
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                isClickable = false
                isFocusable = false
                useController = false
                applyLiveVideoReveal(this, false)
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setResizeMode(resizeMode)
                this.player = player
                if (useHdrSurface) {
                    android.util.Log.w(
                        "LightSpot/LivePhotoVideo",
                        "useHdrSurface=true headroom=$LivePhotoVideoHdrHeadroom",
                    )
                    findLivePhotoSurfaceView(this)?.let { sv ->
                        sv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: View) {
                                applyLivePhotoVideoHdr(sv, hdrController)
                            }
                            override fun onViewDetachedFromWindow(v: View) {
                                hdrController.release(sv.surfaceControl)
                            }
                        })
                        if (sv.isAttachedToWindow) {
                            applyLivePhotoVideoHdr(sv, hdrController)
                        }
                    }
                } else {
                    android.util.Log.w(
                        "LightSpot/LivePhotoVideo",
                        "useHdrSurface=false hdrEnabled=$hdrEnabled sdk=${Build.VERSION.SDK_INT}",
                    )
                }
            }
            // 视频表面不吃触摸。全屏画廊才能在播放中横滑切页；未放大时和静图同一条「返回 false 交给 Pager」。
            LivePhotoTouchPassThroughGate(ctx).apply {
                addView(
                    playerView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        },
        update = { container ->
            val view = container.livePhotoPlayerView()
            playerViewHolder[0] = view
            view.setResizeMode(resizeMode)
            if (view.player !== player) view.player = player
            applyLiveVideoReveal(view, surfaceRevealed)
            if (useHdrSurface) {
                findLivePhotoSurfaceView(view)?.let { sv ->
                    if (sv.isAttachedToWindow) {
                        applyLivePhotoVideoHdr(sv, hdrController)
                    }
                }
            }
        },
        onRelease = { container ->
            val view = container.livePhotoPlayerView()
            if (useHdrSurface) {
                findLivePhotoSurfaceView(view)?.let { sv ->
                    hdrController.release(sv.surfaceControl)
                }
            }
            if (playerViewHolder[0] === view) playerViewHolder[0] = null
            view.player = null
        },
    )
    LaunchedEffect(playing, player, useHdrSurface, listScrolling, fastScrolling, enableGlassFrameSample) {
        if (!playing || !enableGlassFrameSample || listScrolling || fastScrolling) return@LaunchedEffect
        while (isActive) {
            val view = playerViewHolder[0]
            if (view != null) {
                copyLivePhotoVideoFrameForGlass(view, LivePhotoGlassFrameMaxEdgePx)?.let { frame ->
                    glassFrameSink.value(frame)
                }
            }
            delay(LivePhotoGlassFrameIntervalMs)
        }
    }
    // SurfaceView INVISIBLE 时个别机型可能迟迟不回调首帧；超时强制露出，避免一直看不到视频
    LaunchedEffect(clipFile.absolutePath, useHdrSurface, playing) {
        if (!playing) return@LaunchedEffect
        delay(900)
        if (!surfaceRevealed) {
            surfaceRevealed = true
            playerViewHolder[0]?.let { applyLiveVideoReveal(it, true) }
            firstFrameState.value()
        }
    }
}

internal fun livePhotoGlassFrameSize(srcW: Int, srcH: Int, maxEdgePx: Int): Pair<Int, Int> {
    val w = srcW.coerceAtLeast(1)
    val h = srcH.coerceAtLeast(1)
    val edge = maxEdgePx.coerceAtLeast(1)
    val longest = maxOf(w, h)
    if (longest <= edge) return w to h
    val scale = edge.toFloat() / longest.toFloat()
    return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}

internal suspend fun copyLivePhotoVideoFrameForGlass(
    root: View,
    maxEdgePx: Int,
): Bitmap? {
    val texture = findLivePhotoTextureView(root)
    if (texture != null && texture.isAvailable && texture.width > 0 && texture.height > 0) {
        val (w, h) = livePhotoGlassFrameSize(texture.width, texture.height, maxEdgePx)
        return runCatching { texture.getBitmap(w, h) }.getOrNull()
    }
    val surface = findLivePhotoSurfaceView(root) ?: return null
    if (surface.width <= 0 || surface.height <= 0) return null
    val holderSurface = surface.holder.surface
    if (holderSurface == null || !holderSurface.isValid) return null
    val (w, h) = livePhotoGlassFrameSize(surface.width, surface.height, maxEdgePx)
    val dest = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val copied = suspendCancellableCoroutine<Boolean> { cont ->
        PixelCopy.request(
            surface,
            dest,
            { result ->
                if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
            },
            Handler(Looper.getMainLooper()),
        )
    }
    return if (copied) dest else {
        dest.recycle()
        null
    }
}

/** 全屏播放层不消费触摸，水平滑动继续交给画廊 Pager。 */
private class LivePhotoTouchPassThroughGate(
    context: android.content.Context,
) : FrameLayout(context) {
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = false
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}

private fun View.livePhotoPlayerView(): PlayerView = when (this) {
    is PlayerView -> this
    is ViewGroup -> getChildAt(0) as PlayerView
    else -> error("live photo player missing")
}

private fun findLivePhotoSurfaceView(root: View): SurfaceView? {
    if (root is SurfaceView) return root
    if (root is ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) ?: continue
            findLivePhotoSurfaceView(child)?.let { return it }
        }
    }
    return null
}

private fun findLivePhotoTextureView(root: View): TextureView? {
    if (root is TextureView) return root
    if (root is ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) ?: continue
            findLivePhotoTextureView(child)?.let { return it }
        }
    }
    return null
}
