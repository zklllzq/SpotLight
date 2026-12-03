package com.xmankevin.lightspot.cli

import android.os.SystemClock
import android.util.Log
import android.view.WindowInsets
import com.xmankevin.lightspot.ui.unified.ListScrollSession

/**
 * 列表上下滑必须走真机手指甩：DOWN → 逐帧 MOVE → UP，交给 Lazy 自己跟手/惯性/预取。
 * 禁止 [androidx.compose.foundation.gestures.animateScrollBy] 硬挪 offset。
 */
object CliListFling {
    const val GestureMs = 280L
    const val FastMs = 140L
    const val SlowMs = 720L
    const val AfterCoastLookMs = 280L
    const val IdleTimeoutMs = 2_500L
    const val MaxPages = 10
    private const val TAG = "LightSpotCli"

    fun parseTowardEnd(args: Map<String, String>): Boolean {
        val raw = (args["dir"] ?: args["direction"] ?: args["toward"]).orEmpty().lowercase()
        return when (raw) {
            "up", "start", "top", "back", "backward" -> false
            else -> true
        }
    }

    fun parseGestureMs(args: Map<String, String>): Long {
        when (args["speed"]?.lowercase()) {
            "fast", "quick" -> return FastMs
            "slow" -> return SlowMs
        }
        return args["gestureMs"]?.toLongOrNull()?.coerceIn(80L, 1_200L) ?: GestureMs
    }

    fun page(
        surfaceContains: String?,
        towardEnd: Boolean = true,
        gestureMs: Long = GestureMs,
        travelPx: Float? = null,
        travelFraction: Float? = null,
    ): String? {
        CliFinger.checkOffMainForScroll()
        CliFinger.waitUntilInteractive()
        val view = CliHost.windowView ?: return CliFinger.Unwired
        val frame = CliWindowFrame.capture() ?: return CliFinger.Unwired
        val raw = CliHitTargets.viewport(surfaceContains)
            ?: if (surfaceContains.isNullOrBlank()) {
                windowFallback(frame)
            } else {
                return "${CliFinger.MissingHit}:list.viewport.$surfaceContains"
            }
        val lane = CliListFlingLane.open(raw, surfaceContains)
        val salt = CliHumanPointer.salt(surfaceContains ?: "window")
        val startX = CliHumanPointer.flingStartX(lane, salt)
        val endX = CliHumanPointer.flingEndX(startX, lane, salt)
        val startY = CliListFlingLane.startY(lane, towardEnd)
        val naturalEnd = CliListFlingLane.endY(lane, towardEnd)
        val requestedTravel = travelPx ?: travelFraction?.let { fraction ->
            CliListFlingLane.fractionalTravelPx(
                lane.height(),
                kotlin.math.abs(naturalEnd - startY),
                fraction,
            )
        }
        val endY = if (requestedTravel == null) {
            naturalEnd
        } else {
            val maxTravel = kotlin.math.abs(naturalEnd - startY).coerceAtLeast(48f)
            val travel = requestedTravel.coerceIn(48f, maxTravel)
            if (towardEnd) startY - travel else startY + travel
        }
        val requested = gestureMs.coerceIn(80L, 1_200L)
        // 指定行程是把设置行送回中段，用常速，免得快甩的惯性把它带出屏幕。
        // 矮视口的普通甩滑仍走快甩：行程已经顶到空档另一头，280ms 会变成慢拖。
        val duration = if (requestedTravel != null) {
            requested.coerceAtLeast(GestureMs)
        } else if (
            lane.height() < CliListFlingLane.ShortLaneHeightPx &&
            requested <= GestureMs
        ) {
            FastMs
        } else {
            requested
        }
        Log.i(
            TAG,
            "fling surface=$surfaceContains towardEnd=$towardEnd ms=$duration " +
                "raw=${raw.top}-${raw.bottom} lane=${lane.top}-${lane.bottom} " +
                "x=$startX->$endX y=$startY->$endY",
        )
        CliFinger.injectFling(view, startX, startY, endX, endY, duration, salt = salt)
        waitScrollIdle()
        Thread.sleep(AfterCoastLookMs)
        return null
    }

    fun untilVisible(id: String, surfaceContains: String?): String? {
        if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
        if (id.endsWith(".") && CliHitTargets.firstLivePrefix(id) == null) {
            return "${CliFinger.MissingHit}:$id"
        }
        // 按钮已经在树上、只是中心埋在顶栏或底栏里。先往把它送回屏幕中段的方向甩，
        // 不要先往反方向连甩十下把查看更多甩出屏幕。
        val buried = if (id.endsWith(".")) null else CliHitTargets.get(id)
        if (buried != null) {
            val towardEnd = buriedCenterIsLow(buried)
            repeat(8) {
                if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
                val missed = page(surfaceContains, towardEnd = towardEnd, travelFraction = 0.12f)
                if (missed != null) return missed
            }
            return if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) {
                null
            } else {
                "${CliFinger.MissingHit}:$id"
            }
        }
        repeat(MaxPages) {
            if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
            page(surfaceContains, towardEnd = true)?.let { return it }
            if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
        }
        repeat(MaxPages / 2) {
            if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
            page(surfaceContains, towardEnd = false)?.let { return it }
            if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) return null
        }
        return if (CliFinger.isOnScreen(id) || CliHitResolve.isSatisfied(id)) null else "${CliFinger.MissingHit}:$id"
    }

    /**
     * 看设置行自己的命中框，和父栏视口、真正挡住这一列的遮挡。
     * 露出来够点，就返回那一块。不够，就按它离父栏中心的距离滑父栏，滑不动为止。
     */
    fun revealSettingsRow(id: String, surfaceContains: String): CliHitTargets.Box? {
        if (id.isBlank() || id == "nav.settings.back") return null
        var towardEnd = CliListFlingLane.initialAbsentRowTowardEnd(
            parentScrollPos(surfaceContains)?.first ?: 0,
        )
        var flippedDirection = false
        for (attempt in 0 until 16) {
            val visible = settingsRowVisible(id, surfaceContains)
            if (visible != null) {
                Log.i(
                    TAG,
                    "settings row visible $id top=${visible.top} bottom=${visible.bottom} cy=${visible.centerY()}",
                )
                return visible
            }
            val row = CliHitTargets.get(id)
            val viewport = CliHitTargets.viewport(surfaceContains) ?: return null
            if (row == null) {
                val before = parentScrollPos(surfaceContains)
                Log.i(
                    TAG,
                    "reveal settings row $id absent scrollParent attempt=$attempt pos=$before towardEnd=$towardEnd",
                )
                page(surfaceContains, towardEnd = towardEnd)?.let { return null }
                val after = parentScrollPos(surfaceContains)
                if (before != null && before == after) {
                    if (flippedDirection) break
                    towardEnd = !towardEnd
                    flippedDirection = true
                }
                continue
            }
            val before = row.centerY()
            val liftTowardEnd = before > viewport.centerY()
            val lane = CliListFlingLane.open(viewport, surfaceContains)
            val travel = CliListFlingLane.liftTravelPx(before, viewport.centerY(), lane.height())
            Log.i(
                TAG,
                "reveal settings row $id attempt=$attempt cy=$before viewCy=${viewport.centerY()} travel=$travel towardEnd=$liftTowardEnd",
            )
            page(surfaceContains, towardEnd = liftTowardEnd, travelPx = travel)?.let { return null }
            val after = CliHitTargets.get(id)?.centerY() ?: return null
            if (kotlin.math.abs(after - before) < 24f) break
        }
        return settingsRowVisible(id, surfaceContains)
    }

    private fun settingsRowVisible(id: String, surfaceContains: String): CliHitTargets.Box? {
        val row = CliHitTargets.get(id) ?: return null
        val viewport = CliHitTargets.viewport(surfaceContains) ?: return null
        // 设置行自己和同一列表里的其它行不是遮挡。把它们算进去，行的中心会被自己消掉，于是永远不点。
        val blockers = listOfNotNull(
            CliHitTargets.occlusion("top_bar"),
            CliHitTargets.occlusion("nav_rail"),
            bottomSystemBand(),
        )
        return CliListFlingLane.visibleTapBox(row, viewport, blockers)
    }

    private fun bottomSystemBand(): CliHitTargets.Box? {
        val view = CliHost.windowView ?: return null
        return CliMainThread.run {
            val insets = view.rootWindowInsets
            val nav = insets?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
            val mandatory = insets?.getInsets(WindowInsets.Type.mandatorySystemGestures())?.bottom ?: 0
            val gestures = insets?.getInsets(WindowInsets.Type.systemGestures())?.bottom ?: 0
            val threshold = CliHitGeometry.systemGestureStartThresholdPx(view)
            val bottom = maxOf(nav, mandatory, gestures, threshold)
            Log.i(
                TAG,
                "bottom band nav=$nav mandatory=$mandatory gestures=$gestures threshold=$threshold",
            )
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            CliListFlingLane.windowBottomBand(
                CliHitTargets.Box(
                    loc[0].toFloat(),
                    loc[1].toFloat(),
                    (loc[0] + view.width).toFloat(),
                    (loc[1] + view.height).toFloat(),
                ),
                bottom,
            )
        }
    }

    private fun parentScrollPos(surfaceContains: String): Pair<Int, Int>? = CliMainThread.run {
        val scroller = CliHitTargets.scrollers.firstOrNull { it.surface.contains(surfaceContains) }
            ?: return@run null
        scroller.state.firstVisibleItemIndex to scroller.state.firstVisibleItemScrollOffset
    }

    private fun buriedCenterIsLow(box: CliHitTargets.Box): Boolean {
        val frame = CliWindowFrame.capture() ?: return true
        if (frame.height <= 0) return true
        return box.centerY() - frame.top > frame.height / 2f
    }

    fun homeReady(): Boolean =
        CliHitTargets.scrollers.any { it.surface.contains("home") || it.surface.contains("news") }

    fun waitScrollIdle(timeoutMs: Long = IdleTimeoutMs) {
        Thread.sleep(32)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (!isMoving()) {
                Thread.sleep(48)
                if (!isMoving()) return
            }
            Thread.sleep(CliFinger.MoveFrameMs)
        }
    }

    private fun isMoving(): Boolean = CliMainThread.run {
        CliHitTargets.scrollers.any { it.state.isScrollInProgress } || ListScrollSession.inProgress()
    }

    private fun windowFallback(frame: CliWindowFrame): CliHitTargets.Box {
        val w = frame.width.toFloat().coerceAtLeast(1f)
        val h = frame.height.toFloat().coerceAtLeast(1f)
        return CliHitTargets.Box(
            left = frame.left + w * 0.12f,
            top = frame.top + h * 0.22f,
            right = frame.left + w * 0.88f,
            bottom = frame.top + h * 0.82f,
        )
    }
}
