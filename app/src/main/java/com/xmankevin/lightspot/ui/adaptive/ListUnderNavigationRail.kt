package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 横屏 Navigation Rail 下，父级列表是否把**绘制视口**伸进 Rail 带。
 * 由 [com.xmankevin.lightspot.ui.unified.AdaptiveScaffold] 写入；分栏骨架不变。
 */
val LocalListExtendsUnderNavigationRail = staticCompositionLocalOf { false }

/**
 * 列表视口向 Rail 侧多出的像素。关闭或不合法宽度时为 0。
 * 向父级仍报告原宽，避免左栏/父级/子级栏宽被撑开。
 */
fun navigationRailListViewportExtraPx(railWidthPx: Int, enabled: Boolean): Int =
    if (enabled) railWidthPx.coerceAtLeast(0) else 0

/** 与视口伸进量配套的 start contentPadding，保证卡片静止位置不变。 */
fun listUnderNavigationRailStartPadding(enabled: Boolean): Dp =
    if (enabled) AdaptiveLayoutTokens.NavigationRailWidth else 0.dp

/**
 * 列表视口向 start 伸出 [AdaptiveLayoutTokens.NavigationRailWidth]，伸进 Rail 带。
 *
 * 卡片仍在列表里跟手左移（不搬走、不复印、不留空）。
 * LazyColumn 内部 clip 裁的是自身视口：视口含 Rail 带后，左滑像素画在毛玻璃底下。
 * 调用方须把 contentPadding.start 加上 [listUnderNavigationRailStartPadding]。
 */
fun Modifier.extendListViewportUnderNavigationRail(enabled: Boolean): Modifier {
    if (!enabled) return this
    return this
        .graphicsLayer { clip = false }
        .extendStartUnderNavigationRail(true)
}

/**
 * 本层向 start 多占一个 Rail 宽，对父级仍报原宽，原点左移进 Rail 带。
 * 横屏父栏伸进左栏的列表视口、顶板、采样源、换栏图层都走这一处；
 * 要让子树仍按原宽原位排，接在后面配 [insetStartUnderNavigationRail]。
 */
fun Modifier.extendStartUnderNavigationRail(enabled: Boolean): Modifier =
    if (enabled) shiftStartEdge(AdaptiveLayoutTokens.NavigationRailWidth, grow = true) else this

/** [extendStartUnderNavigationRail] 的反向：子树按原宽、原位置排。 */
fun Modifier.insetStartUnderNavigationRail(enabled: Boolean): Modifier =
    if (enabled) shiftStartEdge(AdaptiveLayoutTokens.NavigationRailWidth, grow = false) else this

private fun Modifier.shiftStartEdge(by: Dp, grow: Boolean): Modifier = layout { measurable, constraints ->
    val extra = navigationRailListViewportExtraPx(railWidthPx = by.roundToPx(), enabled = true)
    if (extra == 0 || !constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
    val delta = if (grow) extra else -extra
    val childMax = (constraints.maxWidth + delta).coerceAtLeast(0)
    val childMin = if (constraints.minWidth == constraints.maxWidth) {
        childMax
    } else {
        constraints.minWidth.coerceAtMost(childMax)
    }
    val placeable = measurable.measure(constraints.copy(minWidth = childMin, maxWidth = childMax))
    val width = if (grow) {
        constraints.maxWidth
    } else {
        (placeable.width + extra).coerceIn(constraints.minWidth, constraints.maxWidth)
    }
    layout(width, placeable.height) { placeable.placeRelative(-delta, 0) }
}
