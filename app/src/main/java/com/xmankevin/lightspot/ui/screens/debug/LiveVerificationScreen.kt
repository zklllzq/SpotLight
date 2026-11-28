package com.xmankevin.lightspot.ui.screens.debug

import com.xmankevin.lightspot.ui.article.toRectPx
import com.xmankevin.lightspot.ui.article.toIntRect

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.adaptive.rememberShellLazyScroll
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.shell.AppShellScrollKeys
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoCoverCache
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache
import com.xmankevin.lightspot.ui.article.LivePhotoStillHost
import com.xmankevin.lightspot.data.article.livephoto.liveCoverDecodeCapPx
import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.ui.screens.LocalArticleFullscreenGalleryController
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.rememberListItemMotionSpecs
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class LiveSample(
    val stillAsset: String,
    val title: String,
    val source: String,
    val videoAsset: String? = null,
    val expectHdrStill: Boolean = false,
)

private val SdrLiveSamples = listOf(
    LiveSample(
        stillAsset = "livephoto-samples/apple_iphone12mini_sdr.heic",
        title = "Apple iPhone 12 mini · SDR Live Photo",
        source = "PhotoPrism 真机 HEIC + MOV 成对",
        videoAsset = "livephoto-samples/apple_iphone12mini_sdr.mov",
    ),
    LiveSample(
        stillAsset = "livephoto-samples/google_pixel6_sdr_mp.jpg",
        title = "Google Pixel 6 · SDR Motion Photo",
        source = "PhotoPrism 真机 JPEG + GCamera:MotionPhoto 尾嵌 MP4",
    ),
    LiveSample(
        stillAsset = "livephoto-samples/samsung_s20fe.jpg",
        title = "三星 Galaxy S20 FE · SDR Motion Photo",
        source = "NightMean 真机 JPEG + Motion Photo XMP + Samsung SEFT",
    ),
    LiveSample(
        stillAsset = "livephoto-samples/xiaomi_microvideo.jpg",
        title = "小米 · SDR MicroVideo",
        source = "fluttercandies/mvimg 真机 JPEG + GCamera:MicroVideo + MiCamera，视频 HEVC",
    ),
)

private val HdrLiveSamples = listOf(
    LiveSample(
        stillAsset = "livephoto-samples/apple_iphone15.heic",
        title = "Apple iPhone 15 · HDR Live Photo",
        source = "NightMean 真机 HEIC gainmap + HEVC MOV；封面走 ImageDecoder 全尺寸再缩放，禁止 setTargetSize 剥 gainmap",
        videoAsset = "livephoto-samples/apple_iphone15.mov",
        expectHdrStill = true,
    ),
    LiveSample(
        stillAsset = "livephoto-samples/google_pixel9_ultrahdr.jpg",
        title = "Google Pixel 9 Pro XL · Ultra HDR Motion Photo",
        source = "NightMean 真机 JPEG/R gainmap + 嵌入 HEVC，未拼接两张现成图",
        expectHdrStill = true,
    ),
    LiveSample(
        stillAsset = "livephoto-samples/mvimg_test2.jpg",
        title = "OPPO · HDR 实况（OLive Photo v2）",
        source = "真机 JPEG + OpCamera:OLivePhotoVersion=2 + 嵌入 HEVC，与 vivo 分开",
        expectHdrStill = true,
    ),
)

private val AllLiveSamples = SdrLiveSamples + HdrLiveSamples

internal fun liveVerificationAssetUrl(stillAsset: String): String =
    "file:///android_asset/$stillAsset"

@Composable
fun LiveVerificationScreen(
    onBack: () -> Unit,
) {
    val navVm: AppShellNavigationViewModel = viewModel()
    val listState = rememberShellLazyScroll(AppShellScrollKeys.LIVE_VERIFICATION, navVm.scrollStore)
    val context = LocalContext.current
    val coverDecodeWidthPx = LocalWindowInfo.current.containerSize.width.coerceIn(720, 1440)
    val galleryItems = remember {
        AllLiveSamples.map { ArticleMediaGalleryItem.RemoteImage(liveVerificationAssetUrl(it.stillAsset)) }
    }
    val gallery = LocalArticleFullscreenGalleryController.current
    val listMotion = rememberListItemMotionSpecs()
    val skipListMotion =
        LocalProgrammaticScrollInProgress.current || LocalListScrollInProgress.current
    SettingsSubpageLazyScaffold(
        title = "实况照片验证",
        onBack = onBack,
        listState = listState,
        modifier = Modifier.fillMaxSize(),
        backToTopCliId = "list.top.live",
        listSurface = "live",
        systemBackCoveredByUpperLayer = false,
    ) {
        item(key = "live_verify_intro") {
            UnifiedCard(
                onClick = {},
                groupPosition = UnifiedCardGroupPosition.Single,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        placementSpec = if (skipListMotion) null else listMotion.placementSpec,
                        fadeInSpec = if (skipListMotion) null else listMotion.fadeInSpec,
                        fadeOutSpec = if (skipListMotion) null else listMotion.fadeOutSpec,
                    ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DisplayText(
                        text = "本页只挂公开真机原件，不用生成图，不用本机私人相册。资讯正文与本页共用 LivePhotoStillHost：封面局部 HDR、视频 HdrLayerController、LIVE 角标采封面。点击进全屏走 ArticleFullscreenGalleryCoordinator，与资讯正文同一套。",
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DisplayText(
                        text = "每家只挂一张公开真机原件：Apple SDR/HDR 成对、Google Pixel SDR Motion Photo、Pixel Ultra HDR、三星 S20 FE SEFT、小米 MicroVideo、OPPO OLive Photo HDR。华为 / vivo SDR、三星 / 华为 / 小米 / vivo HDR 实况在公开仓库没有未改动原件（NightMean 也在征三星 HDR 实况），检测器已认厂商键，禁止生成图或拼接充数。",
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "live_verify_sdr_label") {
            UnifiedSectionLabelItem(
                text = "SDR 实况",
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        placementSpec = if (skipListMotion) null else listMotion.placementSpec,
                        fadeInSpec = if (skipListMotion) null else listMotion.fadeInSpec,
                        fadeOutSpec = if (skipListMotion) null else listMotion.fadeOutSpec,
                    ),
            )
        }
        SdrLiveSamples.forEach { sample ->
            item(key = sample.stillAsset) {
                LiveSampleBlock(
                    sample = sample,
                    decodeWidthPx = coverDecodeWidthPx,
                    onOpenFullscreen = { url, bounds, aspect ->
                        ArticleFullscreenGalleryCoordinator.openRemoteImage(
                            controller = gallery,
                            url = url,
                            galleryItems = galleryItems,
                            sourceBlocks = null,
                            articleLink = null,
                            boundsInWindow = bounds.toRectPx(),
                            aspectRatio = aspect,
                            seedContext = context,
                        )
                    },
                )
            }
        }
        item(key = "live_verify_hdr_label") {
            UnifiedSectionLabelItem(
                text = "HDR 实况",
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        placementSpec = if (skipListMotion) null else listMotion.placementSpec,
                        fadeInSpec = if (skipListMotion) null else listMotion.fadeInSpec,
                        fadeOutSpec = if (skipListMotion) null else listMotion.fadeOutSpec,
                    ),
            )
        }
        HdrLiveSamples.forEach { sample ->
            item(key = sample.stillAsset) {
                LiveSampleBlock(
                    sample = sample,
                    decodeWidthPx = coverDecodeWidthPx,
                    onOpenFullscreen = { url, bounds, aspect ->
                        ArticleFullscreenGalleryCoordinator.openRemoteImage(
                            controller = gallery,
                            url = url,
                            galleryItems = galleryItems,
                            sourceBlocks = null,
                            articleLink = null,
                            boundsInWindow = bounds.toRectPx(),
                            aspectRatio = aspect,
                            seedContext = context,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveSampleBlock(
    sample: LiveSample,
    decodeWidthPx: Int,
    onOpenFullscreen: (url: String, bounds: IntRect, aspect: Float) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceId = liveVerificationAssetUrl(sample.stillAsset)
    var snap by remember(sourceId) {
        mutableStateOf(LivePhotoSourceCache.peek(sourceId))
    }
    var playing by remember(sourceId) { mutableStateOf(false) }
    var boundsInWindow by remember { mutableStateOf(IntRect.Zero) }
    val listScrolling = LocalListScrollInProgress.current
    LaunchedEffect(sourceId, decodeWidthPx, listScrolling) {
        val existing = LivePhotoSourceCache.peek(sourceId)
        if (existing != null && existing.cover != null &&
            (existing.coverHasGainmap || !sample.expectHdrStill)
        ) {
            snap = existing
            return@LaunchedEffect
        }
        if (listScrolling) {
            if (existing != null) snap = existing
            return@LaunchedEffect
        }
        snap = withContext(Dispatchers.IO) {
            runCatching {
                LivePhotoSourceCache.loadStill(
                    context = context,
                    sourceId = sourceId,
                    stillAsset = sample.stillAsset,
                    videoAsset = sample.videoAsset,
                    decodeWidthPx = decodeWidthPx,
                    loadVideoNow = false,
                    decodeCover = true,
                )
            }.onFailure { err ->
                android.util.Log.e(
                    "LightSpot/LivePhoto",
                    "item still failed asset=${sample.stillAsset}",
                    err,
                )
            }.getOrNull()
        }
    }
    LaunchedEffect(sourceId, sample.videoAsset) {
        if (sample.videoAsset == null) return@LaunchedEffect
        if (LivePhotoSourceCache.peek(sourceId)?.videoBytes != null) return@LaunchedEffect
        val video = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(sample.videoAsset).use { it.readBytes() } }.getOrNull()
        } ?: return@LaunchedEffect
        LivePhotoSourceCache.putVideo(sourceId, video)
        snap = LivePhotoSourceCache.peek(sourceId) ?: snap
    }
    LaunchedEffect(playing, sourceId, sample.videoAsset) {
        if (!playing || sample.videoAsset == null) return@LaunchedEffect
        if (snap?.videoBytes != null) return@LaunchedEffect
        val video = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(sample.videoAsset).use { it.readBytes() } }.getOrNull()
        } ?: return@LaunchedEffect
        LivePhotoSourceCache.putVideo(sourceId, video)
        snap = LivePhotoSourceCache.peek(sourceId)
    }
    val detected = snap?.detection
    val data = snap?.stillBytes
    val paired = snap?.videoBytes
    val canPlay = detected?.isLive == true || sample.videoAsset != null
    val frameRatio = snap?.displayAspectRatio?.takeIf { it.isFinite() && it > 0f } ?: 1f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DisplayText(
            text = sample.title,
            kind = DisplayTextKind.Subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 8.dp),
        )
        DisplayText(
            text = sample.source,
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        DisplayText(
            text = buildString {
                append("检出=${detected?.vendor}  live=${detected?.isLive}")
                append("  mp4=${detected?.embeddedMp4Offset}")
                append("  成对视频=${paired != null}")
                append("  hdrVideo=${snap?.hdrVideo}")
                append("  期望静图HDR=${sample.expectHdrStill}  封面gainmap=${snap?.coverHasGainmap}")
            },
            kind = DisplayTextKind.Raw,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(frameRatio)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .onGloballyPositioned { coordinates ->
                    boundsInWindow = coordinates.boundsInWindow().roundToIntRect()
                },
        ) {
            if (data != null && detected != null) {
                LivePhotoStillHost(
                    bytes = data,
                    detection = detected,
                    playing = playing,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    contentDescription = sample.title,
                    showLongPressHint = true,
                    maxDecodeWidthPx = decodeWidthPx,
                    videoBytes = paired,
                    sourceId = sourceId,
                    onCoverReady = {
                        snap = LivePhotoSourceCache.peek(sourceId) ?: snap
                    },
                )
            } else {
                DisplayText(
                    text = if (data == null) "样本未加载" else "未检出",
                    kind = DisplayTextKind.Description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(sourceId, canPlay, data != null, frameRatio) {
                        detectTapGestures(
                            onTap = {
                                if (data == null) return@detectTapGestures
                                val aspect = frameRatio.takeIf { it.isFinite() && it > 0f }
                                    ?: boundsInWindow.takeIf { it.width > 0 && it.height > 0 }
                                        ?.let { it.width.toFloat() / it.height.toFloat() }
                                    ?: 1f
                                val cap = liveCoverDecodeCapPx(decodeWidthPx)
                                val cover = snap?.cover
                                    ?: LivePhotoCoverCache.get(LivePhotoCoverCache.key(sourceId, cap))
                                cover?.let { putArticleImageHdBitmap(sourceId, it) }
                                scope.launch {
                                    if (sample.videoAsset != null && snap?.videoBytes == null) {
                                        withContext(Dispatchers.IO) {
                                            LivePhotoSourceCache.loadStill(
                                                context = context,
                                                sourceId = sourceId,
                                                stillAsset = sample.stillAsset,
                                                videoAsset = sample.videoAsset,
                                                decodeWidthPx = decodeWidthPx,
                                                loadVideoNow = true,
                                                decodeCover = true,
                                            )
                                        }
                                    }
                                    onOpenFullscreen(sourceId, boundsInWindow, aspect)
                                }
                            },
                            onLongPress = { if (canPlay) playing = true },
                            onPress = {
                                tryAwaitRelease()
                                playing = false
                            },
                        )
                    },
            )
        }
    }
}
