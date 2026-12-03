package com.xmankevin.lightspot.cli

/**
 * 列表甩滑只能走「没被顶栏/底栏盖住」的空档。
 * 首页列表是整屏 [fillMaxSize]，顶栏筛选叠在上面；按整屏 18% 起手会按到筛选按钮。
 */
object CliListFlingLane {
    const val MinHeight = 160f
    const val EdgeSlop = 8f
    const val StartInset = 0.22f
    const val TravelFraction = 0.50f
    /** 矮视口（横屏）再按半截甩，手指只走一两百像素，列表几乎不动。 */
    const val ShortLaneHeightPx = 960f
    /** 终点留一点，避免手指戳进对面的顶栏或底栏。 */
    const val EndClearance = 0.06f
    /** 一次回中最多走父栏视口的四成，单次手指还停在空档里。 */
    const val LiftTravelCap = 0.40f
    /** 露出来不到这一截就先把行送上来。25px 贴在手势区上沿时，点下去页面不会开。 */
    const val MinRowTapHeight = 48f

    fun isChromeHitId(id: String): Boolean {
        val key = id.lowercase()
        // 下拉刷新的命中框就是整块列表。把它当顶栏会把空档挤成中间 160 像素，列表几乎不动。
        // 刷新中的停止钮仍是盖在列表上的小控件，要让开。
        if (key == "home.refresh") return false
        return key.startsWith("home.filter") ||
            key.startsWith("home.search") ||
            key.startsWith("home.refresh") ||
            key.startsWith("nav.tab") ||
            key.startsWith("nav.settings") ||
            key.startsWith("podcast.filter") ||
            key.startsWith("podcast.search") ||
            key.startsWith("list.top") ||
            key == "article.close" ||
            key.startsWith("article.menu") ||
            key.startsWith("dialog.")
    }

    fun open(raw: CliHitTargets.Box, surface: String? = null): CliHitTargets.Box {
        var top = raw.top
        var bottom = raw.bottom
        for (occ in CliHitTargets.snapshotOcclusions()) {
            if (!occ.isValid() || !overlapsY(raw, occ)) continue
            val mid = occ.centerY()
            if (mid < raw.top + raw.height() * 0.40f && occ.bottom > top) {
                top = occ.bottom
            }
            if (mid > raw.bottom - raw.height() * 0.32f && occ.top < bottom) {
                bottom = occ.top
            }
        }
        val upperBand = raw.top + raw.height() * 0.34f
        val lowerBand = raw.bottom - raw.height() * 0.22f
        for ((id, box) in CliHitTargets.snapshotHits()) {
            if (!box.isValid() || !overlapsX(raw, box)) continue
            if (!hitCoversThisList(id, surface)) continue
            // 整块盖住列表的是下拉表面本身，不是贴在顶上的按钮。按顶边 96 像素规则会把空档顶到屏幕底。
            if (box.top <= raw.top + 96f && box.bottom >= raw.bottom - 96f) continue
            val chrome = isChromeHitId(id)
            if ((chrome || box.top < raw.top + 96f) && box.top < upperBand && box.bottom > top) {
                top = box.bottom
            }
            if (chrome && box.bottom > lowerBand && box.top < bottom && box.top > raw.top) {
                bottom = box.top
            }
        }
        if (bottom - top < MinHeight) {
            val mid = (raw.top + raw.bottom) / 2f
            top = mid - MinHeight / 2f
            bottom = mid + MinHeight / 2f
        }
        return CliHitTargets.Box(raw.left, top, raw.right, bottom)
    }

    /**
     * 另外两个栏目停在原地、只是画到屏幕外。它们的命中框仍落在这块列表上，
     * 不能拿来挤当前列表的空档。底栏 [nav.tab] 是真盖在上面的，三个栏目都让。
     */
    internal fun hitCoversThisList(id: String, surface: String?): Boolean {
        if (surface.isNullOrBlank()) return true
        val key = id.lowercase()
        val foreign = when {
            surface.contains("news") ->
                key.startsWith("nav.settings") || key.startsWith("podcast.") ||
                    (key.startsWith("list.top.") && key != "list.top.home")
            surface.contains("podcast") ->
                key.startsWith("nav.settings") || key.startsWith("home.") ||
                    (key.startsWith("list.top.") && key != "list.top.podcast")
            surface.contains("settings") ->
                key.startsWith("home.") || key.startsWith("podcast.") ||
                    key == "list.top.home" || key == "list.top.podcast" || key == "list.top.article"
            else -> false
        }
        return !foreign
    }

    fun startY(lane: CliHitTargets.Box, towardEnd: Boolean): Float {
        val h = lane.height().coerceAtLeast(1f)
        return if (towardEnd) {
            lane.bottom - h * StartInset
        } else {
            lane.top + h * StartInset
        }
    }

    /**
     * 高视口维持半程。矮视口把手指从起手拉到空档另一头，上划距离按视口能容纳的最大行程走。
     */
    fun travelDistance(laneHeight: Float): Float {
        val h = laneHeight.coerceAtLeast(1f)
        val maxInside = h * (1f - StartInset - EndClearance)
        val fraction = if (h < ShortLaneHeightPx) 1f - StartInset - EndClearance else TravelFraction
        return (h * fraction).coerceAtMost(maxInside.coerceAtLeast(1f))
    }

    /**
     * 调用方给的是整段行程的比例。高视口按这个比例走。
     * 矮视口里 12% 只剩几十像素，贴在屏幕下方的入口几乎不动；至少走空档高度的 45%，
     * 仍不超过整段行程，避免一下甩过紧挨在下面的入口。
     */
    fun fractionalTravelPx(laneHeight: Float, naturalSpan: Float, fraction: Float): Float {
        val span = naturalSpan.coerceAtLeast(1f)
        val asked = span * fraction.coerceIn(0.05f, 1f)
        if (laneHeight >= ShortLaneHeightPx) return asked
        val notch = laneHeight.coerceAtLeast(1f) * 0.45f
        return asked.coerceAtLeast(notch).coerceAtMost(span)
    }

    /** 把行中心送回 [targetY]，单次行程封顶，免得一次甩出父栏。 */
    fun liftTravelPx(centerY: Float, targetY: Float, laneHeight: Float): Float {
        val need = kotlin.math.abs(centerY - targetY)
        val cap = (laneHeight * LiftTravelCap).coerceAtLeast(48f)
        return need.coerceIn(48f, cap)
    }

    /**
     * 这一行在父栏里真正露出来、而且中心那一列没被挡住的区域。
     * 点这个区域的中心。没有按屏幕高度比例去猜。
     */
    fun visibleTapBox(
        row: CliHitTargets.Box,
        viewport: CliHitTargets.Box,
        blockers: List<CliHitTargets.Box>,
    ): CliHitTargets.Box? {
        if (!row.isValid() || !viewport.isValid()) return null
        val left = maxOf(row.left, viewport.left)
        val right = minOf(row.right, viewport.right)
        var top = maxOf(row.top, viewport.top)
        var bottom = minOf(row.bottom, viewport.bottom)
        if (right - left < 24f || bottom - top < MinRowTapHeight) return null
        val cx = (left + right) / 2f
        for (blocker in blockers) {
            if (!blocker.isValid()) continue
            if (cx < blocker.left || cx > blocker.right) continue
            if (blocker.bottom <= top || blocker.top >= bottom) continue
            val above = blocker.top - top
            val below = bottom - blocker.bottom
            if (above >= MinRowTapHeight && above >= below) {
                bottom = minOf(bottom, blocker.top)
            } else if (below >= MinRowTapHeight) {
                top = maxOf(top, blocker.bottom)
            } else {
                return null
            }
        }
        if (bottom - top < MinRowTapHeight) return null
        return CliHitTargets.Box(left, top, right, bottom)
    }

    /**
     * 这一行还没出现在父栏里。父栏停在顶部时往下找；已经离开顶部时先往回找。
     * 定下的方向要保持到父栏滑不动，不能每滑一截就按新的下标改方向。
     */
    fun initialAbsentRowTowardEnd(firstVisibleIndex: Int): Boolean = firstVisibleIndex <= 0

    /** 窗口最底下系统手势/导航栏占住的一条。点进去系统会吃掉，不算这一行露出来。 */
    fun windowBottomBand(window: CliHitTargets.Box, insetBottom: Int): CliHitTargets.Box? {
        if (insetBottom <= 0 || !window.isValid()) return null
        val top = window.bottom - insetBottom
        if (top >= window.bottom) return null
        return CliHitTargets.Box(window.left, top, window.right, window.bottom)
    }

    fun endY(lane: CliHitTargets.Box, towardEnd: Boolean): Float {
        val travel = travelDistance(lane.height())
        val start = startY(lane, towardEnd)
        return if (towardEnd) start - travel else start + travel
    }

    private fun overlapsY(a: CliHitTargets.Box, b: CliHitTargets.Box): Boolean =
        a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    private fun overlapsX(a: CliHitTargets.Box, b: CliHitTargets.Box): Boolean =
        a.left < b.right && a.right > b.left
}
