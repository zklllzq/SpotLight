package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.Flow

/**
 * 列表级左滑收回代次。
 * 进入搜索、打开文章各加一次；已经处于该状态时不加。
 * 这样搜索结果里可以保持左滑，直到真正打开文章才收回。
 * 离开搜索、关闭文章不加代次。首次采样不加代次，页面进入和冷启动不播收回动画。
 */
internal data class SwipeCollapseEpochCursor(
    val epoch: Int = 0,
    val searchMode: Boolean? = null,
    val articleOpen: Boolean? = null,
)

internal fun advanceSwipeCollapseEpoch(
    cursor: SwipeCollapseEpochCursor,
    searchMode: Boolean,
    articleOpen: Boolean,
): SwipeCollapseEpochCursor {
    var epoch = cursor.epoch
    if (cursor.searchMode == false && searchMode) epoch++
    if (cursor.articleOpen == false && articleOpen) epoch++
    return SwipeCollapseEpochCursor(
        epoch = epoch,
        searchMode = searchMode,
        articleOpen = articleOpen,
    )
}

/** 代次前进，或另一张卡已展开时，本卡收回。 */
internal fun shouldCollapseSwipe(
    epoch: Int,
    seenEpoch: Int,
    expandedKey: String?,
    selfKey: String,
): Boolean = epoch != seenEpoch || (expandedKey != null && expandedKey != selfKey)

internal data class SwipeCollapseDecision(
    val collapse: Boolean,
    val seenEpoch: Int,
)

/**
 * 第一帧把当前代次记为已应用，只处理「另一张卡已展开」。
 * 之后代次变化才收回，避免卡片刚组合就空播归位。
 */
internal fun collapseSwipeOnSample(
    seenEpoch: Int?,
    epoch: Int,
    expandedKey: String?,
    selfKey: String,
): SwipeCollapseDecision {
    val seen = seenEpoch ?: epoch
    return SwipeCollapseDecision(
        collapse = shouldCollapseSwipe(epoch, seen, expandedKey, selfKey),
        seenEpoch = epoch,
    )
}

private class SwipeCollapseEpochCursorStore {
    var cursor: SwipeCollapseEpochCursor = SwipeCollapseEpochCursor()
}

/**
 * 首页、专题已经在组合里订了文章会话和搜索状态，这里只复用那次读取。
 * 布尔只做副作用的键，不传进列表项。
 */
@Composable
internal fun rememberSwipeCollapseEpoch(
    articleOpen: Boolean,
    searchMode: Boolean = false,
): () -> Int {
    val epochState = remember { mutableIntStateOf(0) }
    val holder = remember { SwipeCollapseEpochCursorStore() }
    LaunchedEffect(searchMode, articleOpen) {
        publishSwipeCollapseEpoch(holder, epochState, searchMode, articleOpen)
    }
    return remember(epochState) { { epochState.intValue } }
}

/**
 * 列表自己还没订文章会话时用这条。只在副作用里收集「是否打开」的边沿，
 * 不 collectAsState，翻译和正文更新不会让列表或卡片重组。
 */
@Composable
internal fun rememberSwipeCollapseEpoch(
    articlePresented: Flow<Boolean>,
): () -> Int {
    val epochState = remember { mutableIntStateOf(0) }
    val holder = remember { SwipeCollapseEpochCursorStore() }
    LaunchedEffect(articlePresented) {
        articlePresented.collect { open ->
            publishSwipeCollapseEpoch(
                holder = holder,
                epochState = epochState,
                searchMode = holder.cursor.searchMode == true,
                articleOpen = open,
            )
        }
    }
    return remember(epochState) { { epochState.intValue } }
}

private fun publishSwipeCollapseEpoch(
    holder: SwipeCollapseEpochCursorStore,
    epochState: MutableIntState,
    searchMode: Boolean,
    articleOpen: Boolean,
) {
    val next = advanceSwipeCollapseEpoch(
        cursor = holder.cursor,
        searchMode = searchMode,
        articleOpen = articleOpen,
    )
    holder.cursor = next
    if (epochState.intValue != next.epoch) {
        epochState.intValue = next.epoch
    }
}
