package com.xmankevin.lightspot.cli

import android.util.Log
import android.view.ViewConfiguration
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.util.perf.PerfTrace

/**
 * 把列表里的一行送进顶栏和底栏之间的空档：量位置 → 慢拖（松手无惯性）→ 再量，过头就拖回，次数封顶。
 * 列表已在顶部时绝不往回拖，那一下会变成下拉刷新。
 */
object CliListRevealRunner {
    const val MaxAttempts = 6
    const val DragMs = 360L
    /** 停住再抬手。超过 40ms 没有移动，列表算出的松手速度为零。 */
    const val ReleaseHoldMs = 120L
    /** 手指起落离空档上下边各留一成，不按到顶栏底栏。 */
    const val FingerInset = 0.10f
    /** 拖完位置几乎没动，说明这一头已经到底。 */
    const val StillPx = 4f
    private const val TAG = "LightSpotCli"

    data class Position(
        val index: Int,
        val offset: Int,
        val canBack: Boolean,
        val canForward: Boolean,
    )

    fun position(surface: String): Position? = CliMainThread.run {
        val state = scroller(surface) ?: return@run null
        Position(
            index = state.firstVisibleItemIndex,
            offset = state.firstVisibleItemScrollOffset,
            canBack = state.canScrollBackward,
            canForward = state.canScrollForward,
        )
    }

    fun describeScrollers(): String = CliMainThread.run {
        CliHitTargets.scrollers.joinToString { s ->
            "${s.surface}#${System.identityHashCode(s.state)}=${s.state.firstVisibleItemIndex}/" +
                "${s.state.firstVisibleItemScrollOffset}/${s.state.layoutInfo.totalItemsCount}"
        }
    }

    /** 首页资讯列表直接认宿主交出的那一份；其它列表先认同名，再认包含该名的。 */
    private fun scroller(surface: String): LazyListState? {
        if (surface == CliPaneModel.SurfaceNews) CliHost.homeFeedList?.let { return it }
        val named = CliHitTargets.scrollers
        return (named.firstOrNull { it.surface == surface } ?: named.firstOrNull { it.surface.contains(surface) })?.state
    }

    /** 卡落在哪个列表的视口里（按横向位置），没有对上就按首页资讯列表。 */
    fun surfaceOf(id: String, candidates: List<String>): String {
        val box = CliHitTargets.get(id) ?: return CliPaneModel.SurfaceNews
        return candidates.firstOrNull { surface ->
            val viewport = CliHitTargets.viewport(surface) ?: return@firstOrNull false
            box.centerX() in viewport.left..viewport.right
        } ?: CliPaneModel.SurfaceNews
    }

    fun intoLane(id: String, surface: String): Boolean = PerfTrace.section("Cli.revealRow") { measureAndDrag(id, surface) }

    private fun measureAndDrag(id: String, surface: String): Boolean {
        CliFinger.checkOffMainForScroll()
        for (attempt in 0..MaxAttempts) {
            val row = CliHitTargets.get(id) ?: return false
            val viewport = CliHitTargets.viewport(surface) ?: return false
            val lane = CliListFlingLane.open(viewport, surface)
            if (CliRowLanePolicy.fits(row, lane) && CliFinger.isOnScreen(id)) return true
            if (attempt == MaxAttempts) break
            val shift = CliRowLanePolicy.shift(row, lane)
            val pos = position(surface) ?: return false
            Log.i(
                TAG,
                "reveal row $id attempt=$attempt top=${row.top} bottom=${row.bottom} " +
                    "lane=${lane.top}-${lane.bottom} shift=$shift pos=${pos.index}/${pos.offset} " +
                    "back=${pos.canBack} forward=${pos.canForward}",
            )
            if (shift < 0f && !pos.canBack) return false
            if (shift > 0f && !pos.canForward) return false
            drag(surface, lane, towardEnd = shift > 0f, distance = kotlin.math.abs(shift))?.let { return false }
            val after = CliHitTargets.get(id) ?: return false
            if (kotlin.math.abs(after.centerY() - row.centerY()) < StillPx) return false
        }
        Log.i(TAG, "reveal row $id gave up after $MaxAttempts drags")
        return false
    }

    /**
     * 在空档里慢拖 [distance]（内容要移动的像素）。拖动先吃掉一段触摸阈值，所以手指多走这一段。
     * 单次行程不超过空档去掉上下余量后的长度，剩下的留给下一轮量完再拖。
     */
    fun drag(surface: String, lane: CliHitTargets.Box, towardEnd: Boolean, distance: Float): String? {
        val view = CliHost.windowView ?: return CliFinger.Unwired
        CliFinger.waitUntilInteractive()
        val slop = CliMainThread.run { ViewConfiguration.get(view.context).scaledTouchSlop.toFloat() }
        val h = lane.height().coerceAtLeast(1f)
        val travel = (distance + slop).coerceAtMost(h * (1f - 2f * FingerInset))
        val startY = if (towardEnd) lane.bottom - h * FingerInset else lane.top + h * FingerInset
        val endY = if (towardEnd) startY - travel else startY + travel
        val salt = CliHumanPointer.salt(surface)
        val startX = CliHumanPointer.flingStartX(lane, salt)
        val endX = CliHumanPointer.flingEndX(startX, lane, salt)
        Log.i(TAG, "drag surface=$surface towardEnd=$towardEnd distance=$distance slop=$slop y=$startY->$endY")
        CliFinger.injectDrag(view, startX, startY, endX, endY, DragMs, ReleaseHoldMs, salt = salt)
        CliListFling.waitScrollIdle()
        return null
    }
}

/** 一行和列表空档的纯几何。 */
object CliRowLanePolicy {
    /** 行不高于空档时整行在空档里；比空档还高时铺满空档。 */
    fun fits(row: CliHitTargets.Box, lane: CliHitTargets.Box): Boolean {
        if (!row.isValid() || !lane.isValid()) return false
        return if (row.height() <= lane.height()) {
            row.top >= lane.top && row.bottom <= lane.bottom
        } else {
            row.top <= lane.top && row.bottom >= lane.bottom
        }
    }

    /**
     * 内容要往上挪的像素（负数往下挪）。矮行把中心对到空档中线；高行把上沿对到空档上沿。
     */
    fun shift(row: CliHitTargets.Box, lane: CliHitTargets.Box): Float =
        if (row.height() <= lane.height()) {
            row.centerY() - lane.centerY()
        } else {
            row.top - lane.top
        }

    /**
     * 回顶慢拖这一下内容要往下挪多少。首行已露出时剩余像素就是它的滚动偏移，正好拖到顶；
     * 还隔着整行时剩余像素未知，按空档的 [farFraction] 拖，下一轮再量。
     */
    fun backToTopDistance(firstIndex: Int, firstOffset: Int, laneHeight: Float, farFraction: Float): Float =
        if (firstIndex <= 0) firstOffset.toFloat() else laneHeight * farFraction
}
