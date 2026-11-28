package com.xmankevin.lightspot.ui.screens.debug

import com.xmankevin.lightspot.ui.article.toRectPx
import com.xmankevin.lightspot.ui.article.toIntRect

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.ui.VideoPlayerActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.adaptive.rememberShellColumnScroll
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.shell.AppShellScrollKeys
import com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap
import com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryController
import com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryHost
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.chrome.HdrVerificationPressGlowChromeTuning
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeFlags
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeRow
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.util.video.VideoSource
import kotlinx.coroutines.withContext

/** 验证页图片位固定宽高比：加载前后高度不变，避免 Column/Lazy 滚动范围中途膨胀把惯性滚截断。 */
private const val HdrVerifyImageAspect = 4f / 3f

@Composable
fun HdrVerificationScreen(
    hdrDisplayEnabled: Boolean,
    isHdrCapable: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val fullscreenGalleryController = remember { ArticleFullscreenGalleryController() }
    // 栏目滚动唯一真源：导航所有者进程内 Store；横竖屏 remount 可恢复，杀进程回默认位置。
    val navVm: AppShellNavigationViewModel = viewModel()
    val resolvedScroll = rememberShellColumnScroll(AppShellScrollKeys.HDR_VERIFICATION, navVm.scrollStore)
    val glowChromeState = rememberUnifiedInteractiveChromeState()
    val glowPressing = glowChromeState.isFingerDown || glowChromeState.releaseAnimProgress >= 0f

    val hdrSampleItems = remember {
        listOf(
            ArticleMediaGalleryItem.RemoteImage(HdrVerificationSamples.HDR_IMAGE_URL_01),
            ArticleMediaGalleryItem.RemoteImage(HdrVerificationSamples.SDR_IMAGE_URL),
            ArticleMediaGalleryItem.RemoteImage(HdrVerificationSamples.HDR_IMAGE_URL_02),
        )
    }

    // 1.4.7.09：进入验证页时预解码所有本地 asset bitmap 放入 HD 缓存，
    // 全屏画廊 loadFullscreenRemoteImage 第一行 peekArticleImageHdBitmap 命中直接返回，无 loading
    LaunchedEffect(Unit) {
        hdrSampleItems.forEach { item ->
            val url = item.url
            if (!url.startsWith("file:///android_asset/")) return@forEach
            if (com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap(url) != null) {
                android.util.Log.i("LightSpot/HdrPredecode", "cache hit skip url=$url")
                return@forEach
            }
            val assetPath = url.removePrefix("file:///android_asset/")
            runCatching {
                val bmp = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.assets.open(assetPath).use { android.graphics.BitmapFactory.decodeStream(it) }
                }
                if (bmp != null) {
                    com.xmankevin.lightspot.data.article.putArticleImageHdBitmap(url, bmp)
                    android.util.Log.i(
                        "LightSpot/HdrPredecode",
                        "decoded OK url=$url w=${bmp.width} h=${bmp.height} hasGainmap=${com.xmankevin.lightspot.data.image.HdrImageDetector.hasGainmap(bmp)}",
                    )
                } else {
                    android.util.Log.e("LightSpot/HdrPredecode", "decoded null url=$url")
                }
            }.onFailure {
                android.util.Log.e("LightSpot/HdrPredecode", "decode fail url=$url", it)
            }
        }
    }

    fun openFullscreen(index: Int, boundsInWindow: IntRect = IntRect.Zero) {
        val url = hdrSampleItems[index].url
        val aspect = boundsInWindow.takeIf { it.width > 0 && it.height > 0 }
            ?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
            ?: HdrVerifyImageAspect
        ArticleFullscreenGalleryCoordinator.openRemoteImage(
            controller = fullscreenGalleryController,
            url = url,
            galleryItems = hdrSampleItems,
            sourceBlocks = null,
            articleLink = null,
            boundsInWindow = boundsInWindow.toRectPx(),
            aspectRatio = aspect,
            seedContext = context,
        )
    }

    Box(Modifier.fillMaxSize()) {
        SettingsSubpageScaffold(
            title = "HDR 验证",
            onBack = onBack,
            scrollState = resolvedScroll,
            modifier = Modifier.fillMaxSize(),
            systemBackCoveredByUpperLayer = false,
            backToTopCliId = "list.top.hdr",
            listSurface = "hdr",
        ) {
            UnifiedCard(
                onClick = {},
                groupPosition = UnifiedCardGroupPosition.Single,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DisplayText(
                        text = "HDR 显示开关：${if (hdrDisplayEnabled) "开" else "关"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    DisplayText(
                        text = "设备 HDR capable：${if (isHdrCapable) "是" else "否"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    DisplayText(
                        text = "API：${Build.VERSION.SDK_INT}（per-layer HDR 需 34+）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!hdrDisplayEnabled || !isHdrCapable) {
                        DisplayText(
                            text = "提示：开关关或非 capable 时 HDR 路径回落 SDR",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            UnifiedSectionLabel(
                text = "HDR 图片",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )
            HdrImageTestCard(
                imageUrl = HdrVerificationSamples.HDR_IMAGE_URL_01,
                title = "样本 01",
                subtitle = "点击图片全屏查看（切窗口 HDR）",
                groupPosition = UnifiedCardGroupPosition.First,
                onClick = { bounds -> openFullscreen(0, bounds) },
            )
            HdrImageTestCard(
                imageUrl = HdrVerificationSamples.HDR_IMAGE_URL_02,
                title = "样本 02",
                subtitle = "点击图片全屏查看（切窗口 HDR）",
                groupPosition = UnifiedCardGroupPosition.Last,
                onClick = { bounds -> openFullscreen(2, bounds) },
            )

            UnifiedSectionLabel(
                text = "HDR 视频",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )
            UnifiedCard(
                onClick = {
                    context.startActivity(
                        VideoPlayerActivity.intentFor(
                            context = context,
                            blockId = "hdr_verify_video",
                            source = VideoSource.DirectStream(
                                url = HdrVerificationSamples.HDR_VIDEO_URL,
                                container = VideoSource.DirectStream.Container.Mp4,
                                mimeHint = null,
                            ),
                            coverUrl = null,
                        )
                    )
                },
                groupPosition = UnifiedCardGroupPosition.Single,
                cliId = "debug.hdr.verification",
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DisplayText(
                        text = "播放 HDR 视频",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    DisplayText(
                        text = "全屏 VideoPlayerActivity 窗口 HDR + SurfaceView passthrough",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            UnifiedSectionLabel(
                text = "画廊混杂",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )
            UnifiedCard(
                onClick = { openFullscreen(0) },
                groupPosition = UnifiedCardGroupPosition.Single,
                cliId = "debug.hdr.verification",
            ) {
                UnifiedCardRow(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    leading = {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            DisplayText(
                                text = "打开画廊混杂",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            DisplayText(
                                text = "HDR 01 → SDR → HDR 02，左右滑动观察 per-image colorMode 切换",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    trailing = {
                        UnifiedCircleButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            onClick = { openFullscreen(0) },
                            cliId = "debug.hdr.verification",
                        )
                    },
                )
            }

            UnifiedSectionLabel(
                text = "页面内局部 HDR",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )
            UnifiedCard(
                onClick = {},
                groupPosition = UnifiedCardGroupPosition.Single,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    InlineHdrImageBlock(HdrVerificationSamples.HDR_IMAGE_URL_01)
                }
            }

            UnifiedSectionLabel(
                text = "按压光晕",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )
            UnifiedCard(
                onClick = {},
                groupPosition = UnifiedCardGroupPosition.Single,
            ) {
                // 走统一 chrome：跟手归一化 + PressGlow → HdrGlow*；禁止 Screen 直调 SurfaceView
                UnifiedInteractiveChromeHost(
                    profile = UnifiedInteractiveChromeProfile.FrostedPanel,
                    enabled = true,
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = RectangleShape,
                    tuning = HdrVerificationPressGlowChromeTuning,
                    state = glowChromeState,
                    transformEnabled = false,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        DisplayText(
                            text = if (glowPressing) {
                                "按压中⋯（观察本卡 HDR 白光晕）"
                            } else {
                                "长按此处测试按压光晕"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        ArticleFullscreenGalleryHost(controller = fullscreenGalleryController)
    }
}

@Composable
private fun HdrImageTestCard(
    imageUrl: String,
    title: String,
    subtitle: String,
    groupPosition: UnifiedCardGroupPosition,
    onClick: (IntRect) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hdrDisplayEnabled = com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled.current
    val isHdrCapable = com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities.current
    val shouldHdr = hdrDisplayEnabled && isHdrCapable &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    // 跨横竖 remount：先吃 HD 缓存，避免 bitmap=null → 转圈/空槽再解码造成闪一下
    var bitmap by remember(imageUrl) { mutableStateOf(peekArticleImageHdBitmap(imageUrl)) }
    var imageBoundsInWindow by remember(imageUrl) { mutableStateOf(IntRect.Zero) }
    LaunchedEffect(imageUrl) {
        val cached = peekArticleImageHdBitmap(imageUrl)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        try {
            val bmp = withContext(kotlinx.coroutines.Dispatchers.IO) {
                val assetPath = if (imageUrl.startsWith("file:///android_asset/")) {
                    imageUrl.removePrefix("file:///android_asset/")
                } else null
                if (assetPath != null) {
                    context.assets.open(assetPath).use { android.graphics.BitmapFactory.decodeStream(it) }
                } else {
                    val loader = coil3.ImageLoader.Builder(context).build()
                    val request = coil3.request.ImageRequest.Builder(context).data(imageUrl).build()
                    val result = loader.execute(request)
                    if (result is coil3.request.SuccessResult) result.image.asDrawable(resources).toBitmap()
                    else null
                }
            }
            bitmap = bmp
            if (bmp != null) putArticleImageHdBitmap(imageUrl, bmp)
        } catch (e: Throwable) {
            android.util.Log.e("LightSpot/HdrTestCard", "load fail: ${e.message}", e)
        }
    }
    UnifiedCard(
        onClick = {},
        groupPosition = groupPosition,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DisplayText(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DisplayText(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val bmp = bitmap
            val renderingHdr = bmp != null && shouldHdr && HdrImageDetector.hasGainmap(bmp)
            // 固定 4:3 槽位：禁止按真实 bitmap 比例改高，否则滚动范围中途膨胀
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(HdrVerifyImageAspect)
                    .onGloballyPositioned { coordinates ->
                        imageBoundsInWindow = coordinates.boundsInWindow().roundToIntRect()
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = { onClick(imageBoundsInWindow) }),
            ) {
                when {
                    renderingHdr -> {
                        com.xmankevin.lightspot.ui.unified.hdr.HdrImageSurfaceView(
                            bitmap = bmp,
                            surfaceKey = imageUrl,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    bmp != null -> {
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp,
                            )
                        }
                    }
                }
                if (renderingHdr) {
                    MediaCapabilityBadgeRow(
                        flags = MediaCapabilityBadgeFlags.resolve(
                            isVideoComponent = false,
                            willRenderHdr = true,
                            isLivePhoto = false,
                        ),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}
