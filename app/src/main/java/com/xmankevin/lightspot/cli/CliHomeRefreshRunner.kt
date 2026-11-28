package com.xmankevin.lightspot.cli

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.util.perf.PerfTrace

/**
 * 首页下拉刷新：列表先回到顶部，再从空档里往下拉，松手后核对刷新真的发起了。
 * 列表没在顶部时那一拉只是把列表往回滚，不会刷新，不能报成功。
 */
object CliHomeRefreshRunner {
    const val PullFraction = 0.45f
    const val StartTimeoutMs = 1_500L
    const val MaxTopAttempts = 12
    /** 回顶钮不在时，离顶部还有整行以上就按空档的四成慢拖，不一口拖过头变成下拉。 */
    const val FarDragFraction = 0.40f
    const val NotStarted = "下拉没有发起刷新"
    const val NotAtTop = "列表回不到顶部，没法下拉"
    const val BusyTimeoutMs = 30_000L
    const val StillRefreshing = "上一轮刷新 30 秒还没结束，没法再下拉"
    private const val TAG = "LightSpotCli"
    private const val Surface = CliPaneModel.SurfaceNews

    fun run(): String? = PerfTrace.section("Cli.homeRefresh") { pullAtTop() }

    private fun pullAtTop(): String? {
        CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")?.let { return it }
        backToTop()?.let { return it }
        waitIdleRefresh()?.let { return it }
        val counter = CliHost.homePullRefreshes ?: return CliFinger.Unwired
        val before = CliMainThread.run { counter() }
        CliFinger.swipe("home.refresh", PullFraction, vertical = true)?.let { return it }
        val deadline = SystemClock.elapsedRealtime() + StartTimeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (CliMainThread.run { counter() } > before) {
                Log.i(TAG, "home.refresh started")
                return null
            }
            Thread.sleep(32)
        }
        Log.w(TAG, "home.refresh pull released but no refresh started pos=${CliListRevealRunner.position(Surface)} " +
            "scrollers=${CliListRevealRunner.describeScrollers()}")
        return NotStarted
    }

    /** 正在刷新（如启动自动刷新）时下拉不会再发起，等这一轮结束再拉。 */
    private fun waitIdleRefresh(): String? {
        val refreshing = CliHost.homeRefreshing ?: return CliFinger.Unwired
        val deadline = SystemClock.elapsedRealtime() + BusyTimeoutMs
        while (CliMainThread.run { refreshing() }) {
            if (SystemClock.elapsedRealtime() >= deadline) return StillRefreshing
            Thread.sleep(100)
        }
        return null
    }

    /** 回顶钮在就点它（产品的回顶）；不在就慢拖，最后一段按剩余像素拖，不越过顶部。 */
    private fun backToTop(): String? {
        repeat(MaxTopAttempts) { attempt ->
            val pos = CliListRevealRunner.position(Surface) ?: return "${CliFinger.MissingHit}:list.viewport.$Surface"
            if (!pos.canBack) return null
            Log.i(TAG, "home.refresh back to top attempt=$attempt pos=${pos.index}/${pos.offset}")
            if (CliFinger.isOnScreen("list.top.home")) {
                CliFinger.tap("list.top.home")?.let { return it }
                CliListFling.waitScrollIdle()
                return@repeat
            }
            val viewport = CliHitTargets.viewport(Surface) ?: return "${CliFinger.MissingHit}:list.viewport.$Surface"
            val lane = CliListFlingLane.open(viewport, Surface)
            val distance = CliRowLanePolicy.backToTopDistance(pos.index, pos.offset, lane.height(), FarDragFraction)
            CliListRevealRunner.drag(Surface, lane, towardEnd = false, distance = distance)?.let { return it }
        }
        val pos = CliListRevealRunner.position(Surface)
        return if (pos != null && !pos.canBack) null else NotAtTop
    }
}
