package com.xmankevin.lightspot.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import com.xmankevin.lightspot.ui.unified.icon.LivePhotoBadgeIcon
import com.xmankevin.lightspot.ui.unified.IconScaffolding
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.CompositionLocalProvider
import com.xmankevin.lightspot.ui.business.UnifiedImageGallerySaver
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
internal fun BoxScope.FullscreenGalleryChromeBar(
    isLivePhoto: Boolean,
    livePlaying: Boolean,
    onToggleLivePlaying: () -> Unit,
    pages: List<ArticleMediaGalleryItem>,
    pagerState: PagerState,
    liveBytes: ByteArray?,
    liveDetection: LivePhotoDetectResult?,
    decodedByPage: SnapshotStateMap<Int, FullscreenPageImage>,
    context: Context,
    articleLink: String?,
    galleryChromeBackdrop: LayerBackdrop,
) {
            val scope = rememberCoroutineScope()
            // 全屏看图不显示 HDR/LIVE 角标（与资讯正文列表角标分工）。
            // 本栏必须是 overlay layerBackdrop 的兄弟：在源外采画廊内容，禁止再塞回源子树。
            CompositionLocalProvider(
                LocalTopBarBackdrop provides galleryChromeBackdrop,
                LocalPageContentBackdrop provides galleryChromeBackdrop,
                LocalInsidePageHazeSource provides false,
                LocalInsidePageBackdropSource provides false,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 16.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { /* 消费点击，不关闭 */ }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isLivePhoto) {
                            val liveIconTint = IconScaffolding.toolbarIconTint()
                            UnifiedCircleButton(
                                onClick = onToggleLivePlaying,
                                icon = Icons.Outlined.SaveAlt,
                                contentDescription = if (livePlaying) "停止实况" else "播放实况",
                                iconTint = liveIconTint,
                                cliId = "article.gallery.live",
                            ) {
                                LivePhotoBadgeIcon(
                                    size = 24.dp,
                                    color = liveIconTint,
                                )
                            }
                        }
                        UnifiedCircleButton(
                            cliId = "article.gallery.save",
                            onClick = {
                                val pageUrl = (pages.getOrNull(pagerState.currentPage)
                                    as? ArticleMediaGalleryItem.RemoteImage)?.url
                                val liveSnap = pageUrl?.let {
                                    com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(it)
                                }
                                val still = liveBytes ?: liveSnap?.stillBytes
                                val video = liveSnap?.videoBytes
                                    ?: pageUrl?.let {
                                        com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(it)?.videoBytes
                                    }
                                val detect = liveDetection ?: liveSnap?.detection
                                scope.launch {
                                    val saved = if (
                                        isLivePhoto &&
                                        still != null &&
                                        detect != null &&
                                        (detect.embeddedMp4Offset != null || video != null || detect.isLive)
                                    ) {
                                        val ok = UnifiedImageGallerySaver.saveLivePhotoToGallery(
                                            context = context,
                                            stillBytes = still,
                                            videoBytes = video,
                                            detection = detect,
                                        )
                                        if (!ok) {
                                            withContext(Dispatchers.Main) {
                                                showDisplayToast(
                                                    context,
                                                    "实况保存失败（缺少视频或封装失败）",
                                                    Toast.LENGTH_SHORT,
                                                )
                                            }
                                        }
                                        ok
                                    } else {
                                        val saveBitmap = when (val pageImage = decodedByPage[pagerState.currentPage]) {
                                            is FullscreenPageImage.StaticBitmap -> pageImage.bitmap
                                            else -> null
                                        }
                                        if (saveBitmap == null || saveBitmap.isRecycled) {
                                            false
                                        } else {
                                            UnifiedImageGallerySaver.saveBitmapToGallery(
                                                context = context,
                                                bitmap = saveBitmap,
                                            )
                                        }
                                    }
                                    if (saved) {
                                        withContext(Dispatchers.Main) {
                                            showDisplayToast(
                                                context,
                                                if (isLivePhoto) "已保存实况到相册" else "已保存到相册",
                                                Toast.LENGTH_SHORT,
                                            )
                                        }
                                    }
                                }
                            },
                            icon = Icons.Outlined.SaveAlt,
                            contentDescription = if (isLivePhoto) "保存实况照片" else "保存图片",
                        )
                    }
                }
            }
}
