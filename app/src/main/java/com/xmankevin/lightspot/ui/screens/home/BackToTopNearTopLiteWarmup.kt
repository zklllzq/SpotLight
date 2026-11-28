package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.previewArticles
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.business.feed.FeedCardScrollLite
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipUnifiedCardSolutionCBackdrop

/** 与 [com.xmankevin.lightspot.ui.unified.buildBackToTopScrollPlan] 近顶落点 idx=8 对齐，预组 0..8。 */
internal const val BackToTopNearTopLiteWarmupCount = 9

internal data class FeedLiteWarmupItem(
    val title: String,
    val isRead: Boolean,
)

internal fun topFeedLiteWarmupItems(
    sections: List<Pair<String, List<FeedItem>>>,
    readLinks: Set<String>,
    limit: Int = BackToTopNearTopLiteWarmupCount,
): List<FeedLiteWarmupItem> {
    if (limit <= 0) return emptyList()
    val out = ArrayList<FeedLiteWarmupItem>(limit)
    for ((_, items) in sections) {
        for (item in items) {
            out.add(
                FeedLiteWarmupItem(
                    title = item.title,
                    isRead = item.link in readLinks,
                ),
            )
            if (out.size >= limit) return out
        }
    }
    return out
}

internal fun topHeapLiteWarmupItems(
    heaps: List<HomeTopicVisibleHeap>,
    readLinks: Set<String>,
    limit: Int = BackToTopNearTopLiteWarmupCount,
): List<FeedLiteWarmupItem> {
    if (limit <= 0 || heaps.isEmpty()) return emptyList()
    val out = ArrayList<FeedLiteWarmupItem>(limit)
    for (heap in heaps) {
        for (article in heap.previewArticles()) {
            val item = article.item
            out.add(
                FeedLiteWarmupItem(
                    title = item.title,
                    isRead = item.link in readLinks,
                ),
            )
            if (out.size >= limit) return out
        }
    }
    return out
}

/**
 * 回顶按钮可见且列表静止时，在 0 尺寸层预组近顶 Lite 卡。
 * 不挂方案 C 采样（不可见，符合「不可见不双采」）；可见列表仍走完整玻璃。
 * 用于把第一次 preJump 的 JIT / 测高从点击当帧挪到空闲期。
 */
@Composable
internal fun BackToTopNearTopLiteWarmup(
    items: List<FeedLiteWarmupItem>,
) {
    if (items.isEmpty()) return
    CompositionLocalProvider(LocalSkipUnifiedCardSolutionCBackdrop provides true) {
        Box(
            modifier = Modifier
                .size(0.dp)
                .graphicsLayer {
                    alpha = 0f
                    clip = true
                },
        ) {
            Column {
                items.forEach { item ->
                    FeedCardScrollLite(
                        title = item.title,
                        isRead = item.isRead,
                        onClick = {},
                    )
                }
            }
        }
    }
}
