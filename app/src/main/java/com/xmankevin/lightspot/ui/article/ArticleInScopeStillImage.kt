package com.xmankevin.lightspot.ui.article

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia

/**
 * 资讯范围内嵌静图（段落 inline / 表格单元格）：与正文 ImageBlock 同一套
 * HDR 叠层 + [MediaCapabilityBadgeRow]；静图像素走 [ArticleImageBlockContent] painter，
 * [allowLowMemoryDecode] 固定 false，避免 RGB_565 丢掉 gainmap。
 */
@Composable
internal fun ArticleInScopeStillImage(
    url: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    preferredReferer: String? = null,
    previewTargetWidthDp: androidx.compose.ui.unit.Dp = 120.dp,
    /** 大于 0 时直接用这个像素宽算缓存键，不经 dp 来回换算（换算截断会落到相邻分桶）。 */
    previewTargetWidthPx: Int = 0,
    onImageCached: ((String, String) -> Unit)? = null,
    livePlaying: Boolean = false,
    onImageSizeResolved: (Int, Int) -> Unit = { _, _ -> },
    displayFile: java.io.File? = null,
    onImageLoadFailed: () -> Unit = {},
) {
    val density = LocalDensity.current
    val paneWidthPx = remember(density, previewTargetWidthDp, previewTargetWidthPx) {
        if (previewTargetWidthPx > 0) {
            previewTargetWidthPx
        } else {
            with(density) { previewTargetWidthDp.toPx().roundToInt() }
        }
    }
    val media = LocalArticleMedia.current
    val repositoryCached = ArticleImagePipeline.exists(media, url)
    val previewCacheKey = remember(url, paneWidthPx) {
        ArticleImageCacheKeys.preview(url, paneWidthPx)
    }
    ArticleImageBlockContent(
        url = url,
        contentDescription = contentDescription,
        isAnimated = com.xmankevin.lightspot.data.image.ArticleImageUrls.isLikelyGifUrl(url),
        loadPhase = if (repositoryCached) {
            ArticleImageLoadPhase.Cached
        } else {
            ArticleImageLoadPhase.FirstLoad
        },
        previewCacheKey = previewCacheKey,
        paneWidthPx = paneWidthPx,
        preferredReferer = preferredReferer,
        allowLowMemoryDecode = false,
        animationPlaying = false,
        modifier = modifier,
        onImageSizeResolved = onImageSizeResolved,
        onImageCached = onImageCached,
        livePlaying = livePlaying,
        // Uri.fromFile 只拼字符串；File.toURI 会查一次磁盘（isDirectory），不能放在组合里。
        sdrModelOverride = remember(displayFile) { displayFile?.let { android.net.Uri.fromFile(it).toString() } },
        sdrDiskCacheKey = displayFile?.let { "$previewCacheKey#disp" },
        onImageLoadFailed = onImageLoadFailed,
    )
}
