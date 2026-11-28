package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.unified.CardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy

/**
 * 播客列表滚动包装：薄封装委托 [ProvideUnifiedListScroll]（FastScrolling + 方案 C 卡池）。
 *
 * 故意不在滑动起停时改 animateItem 规格、也不打 UI 交互保护窗。
 * 筛选 / 新增 / 删除走卡片列表柔和档，不在本文件另写时长。
 */
@Composable
fun ProvidePodcastListScroll(
    listState: LazyListState,
    content: @Composable () -> Unit,
) {
    ProvideUnifiedListScroll(
        listState = listState,
        enableCardPool = true,
        surface = "podcast",
        content = content,
    )
}

internal fun podcastListLazyKeysForMotion(
    sectionsByDate: List<Pair<String, List<PodcastEntry>>>,
): List<String> {
    val keys = ArrayList<String>(sectionsByDate.sumOf { 1 + it.second.size } + (sectionsByDate.size - 1).coerceAtLeast(0))
    sectionsByDate.forEachIndexed { sectionIndex, (dateLabel, entries) ->
        if (sectionIndex > 0) keys.add("spacer_$dateLabel")
        keys.add("header_$dateLabel")
        entries.forEach { keys.add(it.id) }
    }
    return keys
}

@Composable
internal fun rememberPodcastListMotionPolicy(
    sectionsByDate: List<Pair<String, List<PodcastEntry>>>,
    listState: LazyListState? = null,
): CardListSoftMotionPolicy {
    val lazyKeys = remember(sectionsByDate) { podcastListLazyKeysForMotion(sectionsByDate) }
    return rememberCardListSoftMotionPolicy(lazyKeys = lazyKeys, listState = listState)
}

@Suppress("ModifierFactoryExtensionFunction")
internal fun LazyItemScope.podcastListAnimateItemModifier(
    policy: CardListSoftMotionPolicy,
    lazyKey: String,
    base: Modifier = Modifier,
): Modifier = cardListSoftAnimateItemModifier(
    motion = policy.motionForKey(lazyKey),
    motionSuppress = false,
    base = base,
)
