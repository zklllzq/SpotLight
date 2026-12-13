package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import java.util.concurrent.ConcurrentHashMap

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

/** 只记本次阅读中已耗尽重试的地址。列表项回收后不重复请求，退出正文即释放。 */
internal class ArticleImageFailureStore {
    private val failed = ConcurrentHashMap.newKeySet<String>()

    fun mark(url: String) {
        if (url.isNotBlank()) failed.add(url)
    }

    fun isFailed(url: String): Boolean = failed.contains(url)

    fun clear(url: String) {
        failed.remove(url)
    }
}

internal val LocalArticleImageFailures = staticCompositionLocalOf<ArticleImageFailureStore?> { null }

/** 失败记录跟着正文组合和文章走：同一篇重组沿用，换篇或退出后再进入重新请求。 */
@Composable
internal fun rememberArticleImageFailures(articleLink: String?): ArticleImageFailureStore =
    remember(articleLink) { ArticleImageFailureStore() }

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

