package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.data.article.livephoto.LiveCoverDefaultMaxWidthPx
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoCoverCache
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache
import com.xmankevin.lightspot.data.article.livephoto.decodeLiveCover
import com.xmankevin.lightspot.data.article.livephoto.liveCoverDecodeCapPx
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.icon.LivePhotoBadgeIcon
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.glass.LocalOnUnifiedCard
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeFlags
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeRow
import com.xmankevin.lightspot.ui.unified.hdr.HdrImageSurfaceView
import com.xmankevin.lightspot.ui.unified.hdr.ReportHdrGlassSampleSlot
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 实况封面 + LIVE/HDR 角标 + 视频层。资讯正文、全屏、调试页共用：
 * 检测 / 封面解码 / 播放 / HDR 门控同一套。
 *
 * 封面解码必须在 Default 线程、按显示宽度封顶。禁止在 composition/remember 里
 * 全尺寸 ImageDecoder，否则进页动画和列表滑动会被单帧主线程解码掐死。
 *
 * [showLongPressHint] 仅调试页为 true；资讯页禁止「长按播放」叠字。
 *
 * LIVE 角标玻璃禁止采 UnifiedCard 实色背板。方案 C 把**软件封面/视频玻璃帧**挂在
 * [layerBackdrop] 兄弟层供角标采样；HDR SurfaceView / 视频 Surface 与该层分离，
 * 禁止进同一 layerBackdrop（否则角标/页内 chrome OuterTransform 重录会让 Surface
 * 内容跟手形变）。挖洞采样仍经 [ReportHdrGlassSampleSlot]。长按播放时必须采视频帧，
 * 禁止角标继续采被挡住的封面。
 * HDR 静图必须一直挂 SurfaceView：禁止按滚动/全屏拆成软件 Image。拆挂会开关
 * headroom（整卡闪烁），且 GL 拉满与 Image Fit 形状不一致。滚动负载靠解码封顶
 * 与 GL Surface 尺寸稳定，不得降 HDR。全屏 overlay 用 scrim 盖住正文即可，禁止挂起/拆挂 Surface。
 *
 * [showStillLayer]：全屏看图已由 PhotoView 负责静图缩放时置 false，仅叠视频层，
 * 禁止再叠未缩放封面挡住捏合/松手。
 */
@Composable
fun LivePhotoStillHost(
    bytes: ByteArray,
    detection: LivePhotoDetectResult,
    playing: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    contentDescription: String? = null,
    showLongPressHint: Boolean = false,
    showCapabilityBadges: Boolean = true,
    /** 为 false 时不画静图封面（全屏 PhotoView 已有静图）；仅 [playing] 时叠视频。 */
    showStillLayer: Boolean = true,
    maxDecodeWidthPx: Int = LiveCoverDefaultMaxWidthPx,
    videoBytes: ByteArray? = null,
    sourceId: String? = null,
    onCoverReady: (Bitmap) -> Unit = {},
    onPlaybackEnded: () -> Unit = {},
    onVideoFirstFrame: () -> Unit = {},
    /** 正文把角标画在裁切层外时用来同步 HDR/LIVE，避免和表面抢同一层。 */
    onCapabilityFlags: (MediaCapabilityBadgeFlags) -> Unit = {},
) {
    val hdrSwitchOn = LocalHdrDisplayEnabled.current
    val deviceHdr = ArticleImagePipeline.isHdrCapable(LocalArticleMedia.current)
    val hdrGate = shouldRenderHdr(hdrSwitchOn, deviceHdr)
    val decodeCapPx = liveCoverDecodeCapPx(maxDecodeWidthPx)
    val coverKey = sourceId?.let { LivePhotoCoverCache.key(it, decodeCapPx) }
        ?: LivePhotoCoverCache.key(bytes, detection.embeddedMp4Offset, decodeCapPx)
    // 种子可含 SDR：滚动期必须有像素。禁止「HDR 门控下丢弃无 gainmap」导致空白。
    var cover by remember(coverKey) {
        val seeded = sourceId?.let { LivePhotoSourceCache.peek(it)?.cover }
            ?: LivePhotoCoverCache.get(coverKey)
        mutableStateOf(seeded?.takeUnless { it.isRecycled })
    }
    var gainmapUpgradeDone by remember(coverKey) { mutableStateOf(false) }
    val listScrolling = rememberUpdatedState(com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress.current)
    // 滑动状态不进键：否则每次起停滑都取消进行中的整图解码、停滑后从头再解。
    val awaitListIdle: suspend () -> Unit = { snapshotFlow { listScrolling.value }.first { !it } }
    LaunchedEffect(coverKey, hdrGate) {
        // 滑动中不开始重解（掉帧）；有像素保持展示，无像素等停滑
        awaitListIdle()
        val cachedGainmap = sourceId?.let { id ->
            LivePhotoSourceCache.peek(id)?.cover?.takeIf {
                HdrImageDetector.hasGainmap(it) && !it.isRecycled
            } ?: com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap(id)?.takeIf {
                HdrImageDetector.hasGainmap(it) && !it.isRecycled
            }
        }
        if (cachedGainmap != null && !HdrImageDetector.hasGainmap(cover)) {
            cover = cachedGainmap
        }
        val showing = cover?.takeUnless { it.isRecycled }
        val showingGm = showing != null && HdrImageDetector.hasGainmap(showing)
        // 升级结论取缓存层（跨 Lazy 划出划回），否则每次划回都重解全尺寸原图
        val upgradeExhausted = LivePhotoCoverCache.isGainmapExhausted(coverKey)
        if (showing != null && (!hdrGate || showingGm || gainmapUpgradeDone || upgradeExhausted)) {
            if (showingGm || !hdrGate) {
                onCoverReady(showing)
            }
            return@LaunchedEffect
        }
        if (showing != null && hdrGate && !showingGm) {
            android.util.Log.w(
                "LightSpot/LivePhoto",
                "HDR gate: keep SDR pixels, try gainmap upgrade source=$sourceId",
            )
            // 仅清 LRU 强制重解；禁止 cover=null（否则 + Coil 隐藏 = 滚动空白）
            LivePhotoCoverCache.remove(coverKey)
        }
        val decoded = withContext(Dispatchers.Default) {
            try {
                decodeLiveCover(bytes, detection.embeddedMp4Offset, decodeCapPx, sourceId)
            } catch (t: Throwable) {
                android.util.Log.e(
                    "LightSpot/LivePhoto",
                    "host cover decode failed source=$sourceId cap=$decodeCapPx",
                    t,
                )
                null
            }
        }
        gainmapUpgradeDone = true
        if (decoded == null) return@LaunchedEffect
        // 解码期间又滑起来：结果留着，停滑再换图，不在滑动中切 HDR 表面。
        awaitListIdle()
        val coverGainmap = HdrImageDetector.hasGainmap(decoded)
        if (!coverGainmap) {
            LivePhotoCoverCache.markGainmapExhausted(coverKey)
        }
        // 仅当：尚无像素，或新图带 gainmap → 替换；禁止用「仍无 gainmap」闪空再刷 SDR
        if (cover == null || coverGainmap) {
            cover = decoded
        }
        val ready = cover ?: decoded
        val readyGainmap = HdrImageDetector.hasGainmap(ready)
        android.util.Log.i(
            "LightSpot/LivePhoto",
            "host cover ready source=$sourceId ${ready.width}x${ready.height} " +
                "gainmap=$readyGainmap hdrGate=$hdrGate renderHdr=${hdrGate && readyGainmap}",
        )
        if (sourceId != null) {
            if (readyGainmap) {
                putArticleImageHdBitmap(sourceId, ready)
            }
            LivePhotoSourceCache.peek(sourceId)?.let { cur ->
                val keep = cur.cover?.takeIf {
                    HdrImageDetector.hasGainmap(it) && !it.isRecycled && !readyGainmap
                } ?: ready
                val ratio = keep.height.takeIf { it > 0 }?.let {
                    keep.width.toFloat() / it.toFloat()
                }?.takeIf { it.isFinite() && it > 0f }
                LivePhotoSourceCache.put(
                    sourceId,
                    cur.copy(
                        cover = keep,
                        coverHasGainmap = HdrImageDetector.hasGainmap(keep),
                        stillAspectRatio = ratio ?: cur.stillAspectRatio,
                    ),
                )
            }
        }
        onCoverReady(ready)
    }
    val hasGainmap = HdrImageDetector.hasGainmap(cover)
    val renderHdrStill = MediaCapabilityBadgeFlags.willRenderHdrStill(hdrGate, hasGainmap)
    val isLive = detection.isLive || videoBytes != null
    val solutionC = LiquidGlassDispatch.resolveMode() ==
        LiquidGlassRenderMode.SolutionC
    var videoGlassFrame by remember { mutableStateOf<Bitmap?>(null) }
    var videoLooksHdr by remember(sourceId, bytes.size, detection.embeddedMp4Offset, videoBytes) {
        mutableStateOf(sourceId?.let { LivePhotoSourceCache.peek(it)?.hdrVideo } ?: false)
    }
    val videoGlassKey = remember(sourceId, bytes.size, detection.embeddedMp4Offset) {
        sourceId ?: (bytes.size to detection.embeddedMp4Offset)
    }
    LaunchedEffect(playing) {
        if (!playing) {
            videoGlassFrame = null
        }
    }
    LaunchedEffect(bytes, detection.embeddedMp4Offset, videoBytes, sourceId) {
        val look = withContext(Dispatchers.Default) {
            when {
                videoBytes != null -> LivePhotoDetector.looksLikeHdrVideo(videoBytes, 0)
                detection.embeddedMp4Offset != null ->
                    LivePhotoDetector.looksLikeHdrVideo(bytes, detection.embeddedMp4Offset)
                else -> sourceId?.let { LivePhotoSourceCache.peek(it)?.hdrVideo } ?: false
            }
        }
        videoLooksHdr = look
        if (look && sourceId != null) {
            LivePhotoSourceCache.peek(sourceId)?.let { cur ->
                if (!cur.hdrVideo) LivePhotoSourceCache.put(sourceId, cur.copy(hdrVideo = true))
            }
        }
    }
    val videoHdrEnabled = hdrGate && (videoLooksHdr || hasGainmap)
    // 静图 SDR、仅视频 HDR：停播后必须收回 HDR 角标，禁止一直亮着
    val showHdrBadge = renderHdrStill || (playing && videoHdrEnabled)
    val capabilityFlags = MediaCapabilityBadgeFlags.resolve(
        isVideoComponent = false,
        willRenderHdr = showHdrBadge,
        isLivePhoto = isLive,
    )
    SideEffect { onCapabilityFlags(capabilityFlags) }
    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(1f),
        ) {
            val coverBitmap = cover
            if (showStillLayer) {
                when {
                    coverBitmap == null -> Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    renderHdrStill -> HdrImageSurfaceView(
                        bitmap = coverBitmap,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = contentScale,
                        surfaceKey = sourceId ?: (bytes.size to detection.embeddedMp4Offset),
                    )
                    else -> ReportHdrGlassSampleSlot(
                        key = sourceId ?: (bytes.size to detection.embeddedMp4Offset),
                        bitmap = coverBitmap,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Image(
                            bitmap = coverBitmap.asImageBitmap(),
                            contentDescription = contentDescription,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = contentScale,
                        )
                    }
                }
            }
            val pairedVideo = videoBytes
            val offset = detection.embeddedMp4Offset
            val glassSample = videoGlassFrame ?: coverBitmap
            val videoLayer: @Composable () -> Unit = {
                val onFrame: (Bitmap) -> Unit = { frame ->
                    videoGlassFrame = frame
                }
                // 全页源须录到实况视频帧（经 ReportHdrGlassSampleSlot），不只给角标。
                val sampleGlass = solutionC
                if (pairedVideo != null) {
                    LivePhotoVideoLayer(
                        bytes = pairedVideo,
                        mp4Offset = 0,
                        playing = true,
                        hdrEnabled = videoHdrEnabled,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize(),
                        onPlaybackEnded = onPlaybackEnded,
                        onGlassFrame = onFrame,
                        onFirstFrame = onVideoFirstFrame,
                        enableGlassFrameSample = sampleGlass,
                    )
                } else if (offset != null) {
                    LivePhotoVideoLayer(
                        bytes = bytes,
                        mp4Offset = offset,
                        playing = true,
                        hdrEnabled = videoHdrEnabled,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize(),
                        onPlaybackEnded = onPlaybackEnded,
                        onGlassFrame = onFrame,
                        onFirstFrame = onVideoFirstFrame,
                        enableGlassFrameSample = sampleGlass,
                    )
                }
            }
            if (playing && (pairedVideo != null || offset != null)) {
                if (glassSample != null) {
                    ReportHdrGlassSampleSlot(
                        key = videoGlassKey,
                        bitmap = glassSample,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        videoLayer()
                    }
                } else {
                    videoLayer()
                }
            }
        }
        if (showCapabilityBadges) {
            CompositionLocalProvider(
                LocalSkipNestedGlassSampling provides false,
                LocalOnUnifiedCard provides false,
            ) {
                MediaCapabilityBadgeRow(
                    flags = capabilityFlags,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .zIndex(2f),
                )
            }
        }
        if (showLongPressHint && !playing) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .zIndex(2f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LivePhotoBadgeIcon(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DisplayText(
                    text = "长按播放",
                    kind = DisplayTextKind.Tag,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
