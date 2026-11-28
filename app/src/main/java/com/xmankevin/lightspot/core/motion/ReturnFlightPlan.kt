package com.xmankevin.lightspot.core.motion

import androidx.compose.ui.geometry.Rect

/**
 * 转屏后返回落点。入口有任何一部分在眼前就缩回入口；否则朝入口所在的一侧飞，距离有上限。
 * 设置一行、播客一条、再下一层用同一套输入，不另分支。
 */
enum class OffscreenSide {
    Above,
    Below,
}

data class ReturnFlightPlan(
    val shrinkToEntry: Boolean,
    /** 不缩回时：true 朝上，false 朝下。 */
    val flyUp: Boolean?,
    /** 飞出可视区域外的最大距离（px）。缩回时为 0。 */
    val maxOvershootPx: Float,
)

fun planReturnFlight(
    entryIntersectsViewport: Boolean,
    toPortrait: Boolean,
    entrySide: OffscreenSide,
    screenHeightPx: Float,
    parentPaneHeightPx: Float,
): ReturnFlightPlan {
    if (entryIntersectsViewport) {
        return ReturnFlightPlan(shrinkToEntry = true, flyUp = null, maxOvershootPx = 0f)
    }
    val cap = if (toPortrait) screenHeightPx / 4f else parentPaneHeightPx / 4f
    return ReturnFlightPlan(
        shrinkToEntry = false,
        flyUp = entrySide == OffscreenSide.Above,
        maxOvershootPx = cap,
    )
}

/** 新入口中心不高于上一个时，新页从下方进入（含一样高）。 */
fun childPaneEntersFromBelow(previousCenterY: Float, nextCenterY: Float): Boolean =
    nextCenterY >= previousCenterY

/**
 * 收回用的窗口矩形。
 * 入口还挂在列表里并且和可视区相交：缩回它现在的位置。
 * 已经卸掉（滑出列表）：朝它离开的一侧飞，横屏时水平也落到父栏里，不能只在子栏里上下缩。
 */
fun returnFlightRect(
    entry: Rect,
    attached: Boolean,
    viewport: Rect,
    toPortrait: Boolean,
    screen: Rect,
    exitSide: OffscreenSide? = null,
): Rect {
    // 还组合着就是眼前这张卡，直接缩回去。滑出后才按离开的一侧飞。
    val visible = attached
    val side = when {
        !attached && exitSide != null -> exitSide
        entry.center.y < viewport.center.y -> OffscreenSide.Above
        else -> OffscreenSide.Below
    }
    val plan = planReturnFlight(
        entryIntersectsViewport = visible,
        toPortrait = toPortrait,
        entrySide = side,
        screenHeightPx = screen.height,
        parentPaneHeightPx = viewport.height,
    )
    if (plan.shrinkToEntry) return entry
    val edge = if (plan.flyUp == true) viewport.top else viewport.bottom
    val y = if (plan.flyUp == true) edge - plan.maxOvershootPx else edge
    val x = if (toPortrait || entry.center.x <= viewport.right) {
        // 卡片中心还在父栏里：保持它自己的列，只改垂直位置。
        entry.left
    } else {
        (viewport.right - entry.width).coerceAtLeast(viewport.left)
    }
    val width = entry.width.coerceAtLeast(1f)
    val height = entry.height.coerceAtLeast(1f)
    return Rect(x, y, x + width, y + height)
}
