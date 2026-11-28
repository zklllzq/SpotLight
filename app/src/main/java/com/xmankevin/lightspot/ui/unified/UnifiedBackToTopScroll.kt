package com.xmankevin.lightspot.ui.unified
/**
 * 「回到顶部」滚动内核：显隐判定、预跳滚动计划、距顶距离估算与一次 380ms [animateScrollBy]。
 * 按钮视觉见 [UnifiedBackToTop.kt] / [UnifiedButton.kt]。
 */

import android.util.Log
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState

/** 「回到顶部」按钮出现/消失动画时长（与首页、资讯页一致） */
const val BackToTopVisibilityDurationMs = 450

/** 「回到顶部」滚动动效时长（与资讯首页一致：固定时长 + FastOutSlowInEasing，避免过快/弹簧感过强） */
internal const val BackToTopScrollDurationMs = 380

private val BackToTopScrollTween: AnimationSpec<Float> =
    tween(durationMillis = BackToTopScrollDurationMs, easing = FastOutSlowInEasing)

internal data class BackToTopScrollPlan(
    val preJumpIndex: Int?,
    val preJumpScrollOffsetPx: Int,
    val targetIndex: Int,
    val targetScrollOffsetPx: Int,
)

internal fun shouldShowBackToTopForLazyList(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    viewportHeightPx: Int,
    layoutInfo: LazyListLayoutInfo? = null,
): Boolean {
    val viewportHeight = when {
        viewportHeightPx > 0 -> viewportHeightPx
        layoutInfo != null -> {
            (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(0)
        }
        else -> 0
    }
    if (viewportHeight <= 0) {
        return firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0
    }
    if (firstVisibleItemIndex > 0) return true
    return firstVisibleItemScrollOffset > viewportHeight / 2
}

internal fun buildBackToTopScrollPlan(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    targetItemScrollOffsetPx: Int,
    preJumpTriggerIndex: Int = 8,
    preJumpLandingIndex: Int = 8,
): BackToTopScrollPlan {
    // 远距先落到近顶第 8 项；可见段只走一次 380ms 估算距离，禁止改落点来掩盖分轮减速。
    val preJumpIndex = if (firstVisibleItemIndex > preJumpTriggerIndex) {
        preJumpLandingIndex.coerceAtMost(firstVisibleItemIndex - 1).coerceAtLeast(0)
    } else {
        null
    }
    return BackToTopScrollPlan(
        preJumpIndex = preJumpIndex,
        preJumpScrollOffsetPx = targetItemScrollOffsetPx,
        targetIndex = 0,
        targetScrollOffsetPx = if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= targetItemScrollOffsetPx) {
            firstVisibleItemScrollOffset
        } else {
            targetItemScrollOffsetPx
        }
    )
}

/**
 * 距顶滚动像素：用 [LazyListLayoutInfo.beforeContentPadding] 校正 contentPadding，并按 [firstVisibleItemIndex] 对齐 anchor。
 */
internal fun computeLazyListScrollDistanceToTopPx(
    layoutInfo: LazyListLayoutInfo,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    targetScrollOffsetPx: Int,
): Int {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= targetScrollOffsetPx) {
        return 0
    }
    val anchor = layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex }
        ?: layoutInfo.visibleItemsInfo.firstOrNull()
        ?: return 0
    return (
        anchor.offset +
            firstVisibleItemScrollOffset -
            layoutInfo.beforeContentPadding -
            targetScrollOffsetPx
        ).coerceAtLeast(0)
}

/**
 * 回到顶部总滚动像素估算：顶栏 contentPadding + 上方未可见项高度 + 当前项内偏移。
 * 走过的 item 优先用本列表记下的真实高度（分流组头/间隔与资讯卡不同高）；未走过的才回退均高。
 * 已滚过第 0 项时必须加回 [LazyListLayoutInfo.beforeContentPadding]，禁止用 offset-padding 把顶栏高减没。
 * 供 [animateScrollToTopUnified] 单段 [animateScrollBy]（380ms tween）使用。
 */
internal fun estimateLazyListScrollDistanceToTopPx(
    layoutInfo: LazyListLayoutInfo,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    targetScrollOffsetPx: Int,
    firstItemSizePx: Int = 0,
    recordedItemSizePx: (Int) -> Int = { 0 },
): Int {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= targetScrollOffsetPx) {
        return 0
    }
    if (firstVisibleItemIndex == 0) {
        return (firstVisibleItemScrollOffset - targetScrollOffsetPx).coerceAtLeast(0)
    }
    val avgItemSizePx = layoutInfo.visibleItemsInfo
        .map { it.size }
        .average()
        .toInt()
        .coerceAtLeast(1)
    var sizesAbovePx = 0
    for (i in 0 until firstVisibleItemIndex) {
        val recorded = recordedItemSizePx(i)
        sizesAbovePx += when {
            recorded > 0 -> recorded
            i == 0 && firstItemSizePx > 0 -> firstItemSizePx
            else -> avgItemSizePx
        }
    }
    // 绝对滚动位置 ≈ 顶栏 contentPadding + 上方 item + 当前项内偏移。
    // 已滚过第 0 项时 padding 已离开视口；用 offset-padding 会把这一截减成 0，
    // 380ms 停在临近 1–2 张卡，再 leftover scrollToItem 才到顶。
    val spacingPx = layoutInfo.mainAxisItemSpacing.coerceAtLeast(0) * firstVisibleItemIndex
    return (
        layoutInfo.beforeContentPadding +
            sizesAbovePx +
            spacingPx +
            firstVisibleItemScrollOffset -
            targetScrollOffsetPx
        ).coerceAtLeast(0)
}

/** 本列表走过的 item 高度；按 [LazyListState] + 列表身份记住，禁止进程级单例。 */
internal class LazyListBackToTopSizeLedger {
    private var sizes: IntArray = EmptySizes

    fun recordVisible(layoutInfo: LazyListLayoutInfo) {
        val vis = layoutInfo.visibleItemsInfo
        if (vis.isEmpty()) return
        var maxIndex = -1
        for (item in vis) {
            if (item.index > maxIndex) maxIndex = item.index
        }
        if (maxIndex < 0) return
        if (maxIndex >= sizes.size) {
            val next = (maxIndex + 1).coerceAtLeast((sizes.size * 2).coerceAtLeast(16))
            sizes = if (sizes.isEmpty()) IntArray(next) else sizes.copyOf(next)
        }
        for (item in vis) {
            if (item.index >= 0 && item.size > 0) sizes[item.index] = item.size
        }
    }

    fun sizePx(index: Int): Int =
        if (index in sizes.indices) sizes[index] else 0

    private companion object {
        val EmptySizes = IntArray(0)
    }
}

/**
 * 回到顶部：落地后按估算总距只播一次 [BackToTopScrollDurationMs]；剩余像素一次对齐。
 * 禁止分轮重算剩余时间（近顶/摘要卡会越走越慢）。
 */
internal suspend fun LazyListState.animateScrollToTopUnified(
    targetScrollOffsetPx: Int = 0,
    animationSpec: AnimationSpec<Float> = BackToTopScrollTween,
    firstItemSizePx: Int = 0,
    recordedItemSizePx: (Int) -> Int = { 0 },
) {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= targetScrollOffsetPx) {
        return
    }
    if (UnifiedHostHookStore.debugDiagnostics) {
        Log.d(
            "BackToTopDebug",
            "animateUnified index=$firstVisibleItemIndex offset=$firstVisibleItemScrollOffset " +
                "target=$targetScrollOffsetPx mode=oneShot380 durationMs=$BackToTopScrollDurationMs",
        )
    }
    val distancePx = estimateLazyListScrollDistanceToTopPx(
        layoutInfo = layoutInfo,
        firstVisibleItemIndex = firstVisibleItemIndex,
        firstVisibleItemScrollOffset = firstVisibleItemScrollOffset,
        targetScrollOffsetPx = targetScrollOffsetPx,
        firstItemSizePx = firstItemSizePx,
        recordedItemSizePx = recordedItemSizePx,
    ).toFloat()
    if (distancePx > 0f) {
        animateScrollBy(-distancePx, animationSpec)
    }
    if (firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > targetScrollOffsetPx) {
        scrollToItem(0, targetScrollOffsetPx)
    }
}
