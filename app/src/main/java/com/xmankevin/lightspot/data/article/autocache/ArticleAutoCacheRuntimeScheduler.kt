package com.xmankevin.lightspot.data.article.autocache

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 自动缓存运行时调度器（触发权威）：
 * - 前台任意页面：进程切前台时触发一次；
 * - 后台：进程存活期间定时触发；
 * - 节流：避免短时间重复触发造成无效竞争。
 *
 * 架构约定：
 * - **只触发，不运行**：运行一律经 [ArticleContentAutoCache.schedule] 进运行层队列
 *   （合并 + 串行 + 长运行不阻塞后续触发，结束后用最新快照补轮）；
 * - **稳定前后台态**：ON_STOP 后延迟 [BACKGROUND_STABLE_DEBOUNCE_MS] 才提交后台副作用
 *   （取消前台触发 + 后台收尾轮）；期间回到前台则撤销——保活 overlay 摘除等引起的
 *   瞬态 ON_STOP/ON_START 闪烁（实测 27ms）不得误取消前台触发、不得误启动后台运行。
 */
object ArticleAutoCacheRuntimeScheduler {
    private val rt get() = ArticleContentAutoCacheGraph.require()


    private const val TAG = "ArticleAutoCacheScheduler"
    private const val MIN_TRIGGER_INTERVAL_MS = 60_000L
    private const val PERIODIC_BACKGROUND_INTERVAL_MS = 2 * 60_000L
    /** ON_STOP → 提交后台副作用的去抖窗口（须覆盖 ProcessLifecycleOwner 自身 700ms 去抖与 overlay 摘除闪烁）。 */
    internal const val BACKGROUND_STABLE_DEBOUNCE_MS = 1_000L

    private val triggerMutex = Mutex()
    private var lastTriggeredAtMs: Long = 0L
    private var periodicJob: Job? = null
    private var foregroundDeferredJob: Job? = null
    private var backgroundCommitJob: Job? = null
    /** 非首次回到前台：短延迟，与 [MIN_TRIGGER_INTERVAL_MS] 等配合。 */
    private const val FOREGROUND_TRIGGER_DELAY_MS = 2_500L
    /** 非首次进入前台时，给详情页转场和首屏交互让路的保护延迟。 */
    private const val FOREGROUND_INTERACTION_GUARD_WINDOW_MS = 5_000L
    private const val FOREGROUND_INTERACTION_GUARD_EXTRA_DELAY_MS = 4_000L
    /**
     * 进程内**第一次**进入前台（冷启动）：显著拉长，避开 HomeScreen 首次 JIT、Lazy 首帧、
     * [com.xmankevin.lightspot.ui.screens.HomeScreen] 冷启动动画门闩与 autoRefreshOnLaunch 叠峰。
     * 实际延迟由 [com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.articleAutoCacheFirstForegroundDelayMs] 给出。
     */
    private var firstAppForegroundInProcess: Boolean = true
    @Volatile
    private var appInForeground: Boolean = true

    internal fun shouldTriggerAt(nowMs: Long, lastTriggeredAtMs: Long, minIntervalMs: Long): Boolean {
        if (lastTriggeredAtMs <= 0L) return true
        return nowMs - lastTriggeredAtMs >= minIntervalMs
    }

    /**
     * 周期触发仅在**前台**运行：后台不再跑 periodic 预缓存，避免后台持续 CPU/GPU 占用导致发热。
     * 前台预缓存仍保障「始终/WLAN」档位下视窗外文章的秒开；后台补齐由用户下次回到前台触发。
     */
    internal fun shouldRunPeriodicInCurrentState(isInForeground: Boolean): Boolean = isInForeground

    internal fun computeForegroundTriggerDelayMs(
        isFirstForegroundInProcess: Boolean,
        appInteractiveAgeMs: Long,
    ): Long {
        val base = if (isFirstForegroundInProcess) {
            com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.articleAutoCacheFirstForegroundDelayMs()
        } else {
            FOREGROUND_TRIGGER_DELAY_MS
        }
        if (isFirstForegroundInProcess) return base
        val inInteractionGuardWindow =
            appInteractiveAgeMs in 0 until FOREGROUND_INTERACTION_GUARD_WINDOW_MS
        return if (inInteractionGuardWindow) {
            base + FOREGROUND_INTERACTION_GUARD_EXTRA_DELAY_MS
        } else {
            base
        }
    }

    fun start(context: Context) {
        if (periodicJob?.isActive == true) return
        val appCtx = context.applicationContext
        periodicJob = rt.appScope.launch(Dispatchers.IO) {
            delay(com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.articleAutoCacheFirstForegroundDelayMs())
            while (isActive) {
                if (shouldRunPeriodicInCurrentState(appInForeground)) {
                    triggerNow(appCtx, reason = "periodic_background", force = false)
                }
                delay(PERIODIC_BACKGROUND_INTERVAL_MS)
            }
        }
    }

    fun onAppForeground(context: Context) {
        // 回到前台：撤销待提交的后台副作用（闪烁场景下 foregroundDeferredJob 仅被重排，不丢触发）
        backgroundCommitJob?.cancel()
        backgroundCommitJob = null
        appInForeground = true
        foregroundDeferredJob?.cancel()
        val appCtx = context.applicationContext
        foregroundDeferredJob = rt.appScope.launch(Dispatchers.IO) {
            val isFirstForegroundInProcess = firstAppForegroundInProcess
            firstAppForegroundInProcess = false
            val appInteractiveAgeMs = 0L
            val delayMs = computeForegroundTriggerDelayMs(
                isFirstForegroundInProcess = isFirstForegroundInProcess,
                appInteractiveAgeMs = appInteractiveAgeMs
            )
            Log.d(
                TAG,
                "foreground scheduled delayMs=$delayMs first=$isFirstForegroundInProcess appInteractiveAgeMs=$appInteractiveAgeMs uptime=${SystemClock.uptimeMillis()}"
            )
            delay(delayMs)
            if (!appInForeground) return@launch
            triggerNow(appCtx, reason = "lifecycle_foreground", force = true)
        }
    }

    fun onAppBackground(context: Context) {
        // 去抖提交：稳定后台才取消前台触发并跑收尾轮；瞬态闪烁由 onAppForeground 撤销本 job
        val appCtx = context.applicationContext
        backgroundCommitJob?.cancel()
        backgroundCommitJob = rt.appScope.launch(Dispatchers.IO) {
            delay(BACKGROUND_STABLE_DEBOUNCE_MS)
            appInForeground = false
            foregroundDeferredJob?.cancel()
            foregroundDeferredJob = null
            triggerNow(appCtx, reason = "lifecycle_background", force = false)
        }
    }

    /**
     * 触发一轮自动缓存：只做节流判定与取最新快照，运行经 [ArticleContentAutoCache.schedule]
     * 进运行层队列——本函数不得在锁内等待整轮运行（长运行不得阻塞后续触发）。
     */
    fun triggerNow(context: Context, reason: String, force: Boolean) {
        rt.appScope.launch(Dispatchers.IO) {
            val allowed = triggerMutex.withLock {
                val now = System.currentTimeMillis()
                if (!force && !shouldTriggerAt(now, lastTriggeredAtMs, MIN_TRIGGER_INTERVAL_MS)) {
                    false
                } else {
                    lastTriggeredAtMs = now
                    true
                }
            }
            if (!allowed) return@launch
            val items = rt.feedRepository.getCachedOnly()
            if (items.isEmpty()) {
                Log.i(TAG, "round reason=$reason trigger=hit input=0 eligible=0 processed=0 skippedReason=empty_cached_items")
                return@launch
            }
            if (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldDeferArticleAutoCacheWhileListBusy()) {
                var waits = 0
                while (
                    com.xmankevin.lightspot.core.startup.ColdStartFeedGate.homeFeedInteractionBusy &&
                    waits < 40
                ) {
                    delay(500L)
                    waits++
                }
                if (com.xmankevin.lightspot.core.startup.ColdStartFeedGate.homeFeedInteractionBusy) {
                    Log.i(TAG, "skip reason=$reason items=${items.size} listBusy")
                    return@launch
                }
            }
            Log.d(TAG, "trigger reason=$reason items=${items.size}")
            ArticleContentAutoCache.schedule(context.applicationContext, items, reason, force)
        }
    }
}
