package com.xmankevin.lightspot.ui.screens.debug

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.ImageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeFlags
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 页面内局部 HDR：用 Coil 加载 HDR bitmap，传 HdrImageSurfaceView per-layer HDR 渲染。
 *
 * 「画廊混杂」（HDR/SDR 左右切换 + per-image colorMode）由 [HdrVerificationScreen] 经
 * [com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator.openRemoteImage] 走统一全屏画廊，本文件不再自绘 Pager。
 * 验证 HDR 图片在非全屏页面内局部 HDR（不切窗口 colorMode）。
 *
 * 1.4.7.09：受 HDR 显示总开关门控（[com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled]），
 * 开关关或设备非 capable 时回落 SDR 位图 [androidx.compose.foundation.Image]，与资讯正文内联图片同语义。
 */
@Composable
fun InlineHdrImageBlock(imageUrl: String) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hdrDisplayEnabled = com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled.current
    val isHdrCapable = com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities.current
    val shouldHdr = hdrDisplayEnabled && isHdrCapable &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    // 跨横竖 remount：优先命中页级 HD 缓存，避免 bitmap 变 null → 占位 → 重解码闪一下
    var bitmap by remember(imageUrl) {
        mutableStateOf(com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap(imageUrl))
    }
    var loaded by remember(imageUrl) { mutableStateOf(bitmap != null) }

    LaunchedEffect(imageUrl) {
        val cached = com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap(imageUrl)
        if (cached != null) {
            bitmap = cached
            loaded = true
            return@LaunchedEffect
        }
        loaded = false
        try {
            val bmp = withContext(Dispatchers.IO) {
                val assetPath = if (imageUrl.startsWith("file:///android_asset/")) {
                    imageUrl.removePrefix("file:///android_asset/")
                } else null
                if (assetPath != null) {
                    context.assets.open(assetPath).use { android.graphics.BitmapFactory.decodeStream(it) }
                } else {
                    val loader = ImageLoader.Builder(context).build()
                    val request = ImageRequest.Builder(context).data(imageUrl).build()
                    val result = loader.execute(request)
                    if (result is SuccessResult) result.image.asDrawable(resources).toBitmap()
                    else null
                }
            }
            bitmap = bmp
            if (bmp != null) {
                com.xmankevin.lightspot.data.article.putArticleImageHdBitmap(imageUrl, bmp)
            }
            android.util.Log.i(
                "LightSpot/InlineHdr",
                "loaded OK bmp=${bmp?.config} hasGainmap=${com.xmankevin.lightspot.data.image.HdrImageDetector.hasGainmap(bmp)}",
            )
        } catch (e: Throwable) {
            android.util.Log.e("LightSpot/InlineHdr", "load fail: ${e.message}", e)
        }
        loaded = true
    }
    DisplayText(
        text = "上：SDR 参考图 / 下：HDR per-layer 渲染（开关关或非 capable 回落 SDR）",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp),
    )
    // 双 4:3 槽位始终占位：加载前/后高度不变，避免父级滚动「假触底」
    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        val bmp = bitmap
        val slotModifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
        Box(
            modifier = slotModifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "SDR 参考",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                DisplayText(
                    text = if (loaded) "加载失败" else "加载中⋯",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = slotModifier.background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val renderingHdr = bmp != null && shouldHdr && HdrImageDetector.hasGainmap(bmp)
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
                        contentDescription = "HDR（SDR 回落）",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
                else -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        DisplayText(
                            text = if (loaded) "加载失败" else "加载中⋯",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
