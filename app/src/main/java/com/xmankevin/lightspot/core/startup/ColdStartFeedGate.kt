package com.xmankevin.lightspot.core.startup

import android.os.SystemClock

/**
 * 冷启动 feed 展示门控：已有磁盘预热快照时，在静默窗内禁止二次 load/全量替列表。
 * 不挡后台 [refreshFeeds] 网络拉取；仅延迟 UI 列表替换（与 [uiPerformanceProtected] 同类 pending 路径）。
 */
object ColdStartFeedGate {

    /**
     * 与 HomeScreen 冷启动后 [autoRefreshOnLaunch] 同一时钟：进程起来后 1 秒。
     * 仅 UI 整表替换，不挡网络 fetch / 分流 / 预向量化。
     */
    const val FEED_LIST_STABLE_MS: Long = 1_000L

    private val processStartedElapsedMs = SystemClock.elapsedRealtime()

    @Volatile
    var launchedWithWarmFeedCache: Boolean = false

    /** 首屏已就位的 AI 组序：静默窗内冻结；空闲时完整组写入 LazyColumn，禁止滑到底再补段。 */
    @Volatile
    var heapOrderLocked: Boolean = false

    /** 落盘首屏分流时用的关注组标题；首页算组时写入，避免 persist 再走 DataStore merge 序。 */
    @Volatile
    var persistFollowedTitles: Set<String> = emptySet()

    /** 首页列表跟手/惯性中：后台预缓存与整表副作用必须让开，不限第一次划动。 */
    @Volatile
    var homeFeedInteractionBusy: Boolean = false

    fun isWithinFeedListStableWindow(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        launchedWithWarmFeedCache && nowMs - processStartedElapsedMs < FEED_LIST_STABLE_MS

    fun remainingFeedListStableMs(nowMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!launchedWithWarmFeedCache) return 0L
        return (FEED_LIST_STABLE_MS - (nowMs - processStartedElapsedMs)).coerceAtLeast(0L)
    }

    fun processUptimeMs(nowMs: Long = SystemClock.elapsedRealtime()): Long =
        nowMs - processStartedElapsedMs
}
