package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

private const val ArticleImageLoadTimeoutMs = 12_000L

/**
 * 正文 [ImageBlock] 加载阶段。
 *
 * - [Cached]：已成功解码过 → AsyncImage 直出，无 placeholder / loading / crossfade
 * - [FirstLoadReliableHtml]：HTML 有可信块级宽高 → 首次加载 + loading，无 crossfade
 * - [FirstLoad]：完整首次路径 → placeholder + loading + crossfade
 */
internal enum class ArticleImageLoadPhase {
    Cached,
    FirstLoadReliableHtml,
    FirstLoad,
}

internal fun resolveArticleImageLoadPhase(
    cachedRatio: Float?,
    hasReliableHtmlRatio: Boolean,
    repositoryCached: Boolean = false,
): ArticleImageLoadPhase = when {
    cachedRatio != null || repositoryCached -> ArticleImageLoadPhase.Cached
    hasReliableHtmlRatio -> ArticleImageLoadPhase.FirstLoadReliableHtml
    else -> ArticleImageLoadPhase.FirstLoad
}

/** 同一地址解码失败后，重新进入正文不再无限转圈。 */
internal object ArticleImageDecodeFailureCache {
    private val failed = ConcurrentHashMap.newKeySet<String>()

    fun mark(url: String) {
        if (url.isNotBlank()) failed.add(url)
    }

    fun isFailed(url: String): Boolean = failed.contains(url)
}

@Composable
internal fun ArticleImageLoadFailedLabel() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        DisplayText(
            text = "图片无法显示",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 解码迟迟没有结果（含无回调的解码器）时按失败收口，结束转圈。 */
@Composable
internal fun ArticleImageLoadTimeoutEffect(url: String, mediaLoaded: Boolean, loadFailed: Boolean, onTimeout: () -> Unit) {
    LaunchedEffect(url, mediaLoaded, loadFailed) {
        if (mediaLoaded || loadFailed) return@LaunchedEffect
        delay(ArticleImageLoadTimeoutMs)
        onTimeout()
    }
}
