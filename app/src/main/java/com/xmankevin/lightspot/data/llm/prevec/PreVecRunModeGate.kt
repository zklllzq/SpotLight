package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "LightSpot/VectorPrecompute"

/**
 * 预向量化运行模式（三态，单一事实来源）：
 * - [PAUSED_INTERACTIVE]：应用前台且用户可见（系统已解锁进入）且「前台继续预向量化」开关关闭 → 必须暂停；
 * - [RUNNING_CONCESSION]：前台可见但开关开启 → 低占用继续（1 线程、排除超大核、nice 19）；
 * - [RUNNING_FULL]：后台、或系统锁屏（亮屏锁屏/息屏均算）→ 全速执行（4 线程、power normal、nice 0）。
 */
enum class PreVecRunMode {
    PAUSED_INTERACTIVE,
    RUNNING_CONCESSION,
    RUNNING_FULL,
}

/**
 * 用户可交互态（纯函数）：MainActivity 已 Resume，且进程仍算前台。
 *
 * Activity 已停一律非交互。1px 保活浮层或 ColorOS 会把 ProcessLifecycle 拉回 STARTED，
 * 若只看 appForeground+亮屏，会在退后台后误判可交互，把 Live Update / FGS 拆掉。
 * Keyguard 解锁滞后：onResume 已到而 screenInteractive 仍 false，仍算可交互。
 */
internal fun computePreVecUiInteractive(
    appForeground: Boolean,
    screenInteractive: Boolean,
    activityResumed: Boolean,
    keepAliveOverlayShowing: Boolean = false,
): Boolean {
    if (!activityResumed) return false
    if (keepAliveOverlayShowing) return appForeground
    return appForeground && (screenInteractive || activityResumed)
}

/** 三态运行模式（纯函数）：非交互 → FULL；交互且开关开 → CONCESSION；交互且开关关 → PAUSED。 */
internal fun computePreVecRunMode(
    uiInteractive: Boolean,
    foregroundConcessionAllowed: Boolean,
): PreVecRunMode = when {
    !uiInteractive -> PreVecRunMode.RUNNING_FULL
    foregroundConcessionAllowed -> PreVecRunMode.RUNNING_CONCESSION
    else -> PreVecRunMode.PAUSED_INTERACTIVE
}

/** 模式转移对应的编排事件（纯函数）；同模式无事件。 */
internal enum class PreVecModeTransitionEvent { NONE, ENTER_PAUSED, ENTER_CONCESSION, ENTER_FULL }

internal fun resolvePreVecModeTransition(
    prev: PreVecRunMode,
    now: PreVecRunMode,
): PreVecModeTransitionEvent = when {
    now == prev -> PreVecModeTransitionEvent.NONE
    now == PreVecRunMode.PAUSED_INTERACTIVE -> PreVecModeTransitionEvent.ENTER_PAUSED
    now == PreVecRunMode.RUNNING_CONCESSION -> PreVecModeTransitionEvent.ENTER_CONCESSION
    else -> PreVecModeTransitionEvent.ENTER_FULL
}

/**
 * L1 运行模式门控：聚合「进程前后台 / 亮屏未锁 / Activity Resumed / 前台继续开关」四路信号，
 * 合成 [mode] 单一三态流。原装配层中分散的 uiInteractive 推导逻辑统一迁移至此。
 *
 * 信号源：
 * - [setAppForeground]：[androidx.lifecycle.ProcessLifecycleOwner] ON_START/ON_STOP（LightSpotApp 注册）；
 * - [applyScreenInteractive]：[com.xmankevin.lightspot.data.llm.orchestration.ScreenStateMonitor] 广播 + Activity onResume 补刷；
 * - [setActivityResumed]：MainActivity onResume/onPause（弥补 OEM Keyguard 滞后）；
 * - [setForegroundConcessionAllowed]：DataStore `prevec_foreground_allowed` 开关（装配层收集）。
 */
object PreVecRunModeGate {

    /** 模式转移与解锁事件的编排回调（由 core/graph 装配层在调度器创建后注册，构造期解耦）。 */
    interface Listener {
        /** 进入 [PreVecRunMode.PAUSED_INTERACTIVE]：必须停止 encode 并把车道同步为 Paused。 */
        fun onEnterPausedInteractive(wasAppForeground: Boolean)

        /** 进入 [PreVecRunMode.RUNNING_CONCESSION]：前台低占用继续（不取消进行中的批，唤醒主循环）。 */
        fun onEnterConcession(wasAppForeground: Boolean)

        /** 进入 [PreVecRunMode.RUNNING_FULL]：恢复车道并唤醒主循环全速执行。 */
        fun onEnterFull(wasInteractive: Boolean, appForegroundChanged: Boolean)

        /** 锁屏 → 亮屏未锁（解锁）转移：恢复 defer 暂停的车道并唤醒主循环。 */
        fun onScreenUnlocked()

        /** force 刷新且已处于暂停态：再次确保 encode 已停（Activity onResume 补刷）。 */
        fun onForcedPausedRefresh()
    }

    private val _appForeground = MutableStateFlow(false)

    /** App 是否在进程级前台（ProcessLifecycleOwner ON_START/ON_STOP）。 */
    val appForeground: StateFlow<Boolean> = _appForeground.asStateFlow()

    /** 屏幕亮且未锁（PowerManager.isInteractive && !KeyguardManager.isKeyguardLocked）。冷启动默认 false。 */
    private val _screenInteractive = MutableStateFlow(false)
    val screenInteractive: StateFlow<Boolean> = _screenInteractive.asStateFlow()

    /** MainActivity 处于 onResume 可见态：弥补部分 OEM Keyguard 滞后。 */
    private val _activityResumed = MutableStateFlow(false)
    val activityResumed: StateFlow<Boolean> = _activityResumed.asStateFlow()

    /** 1px 保活 overlay 是否挂着（会污染 ProcessLifecycle STARTED）。 */
    private val _keepAliveOverlayShowing = MutableStateFlow(false)
    val keepAliveOverlayShowing: StateFlow<Boolean> = _keepAliveOverlayShowing.asStateFlow()

    /** 「前台继续预向量化」开关（默认关）；开启后前台可见时进入 CONCESSION 而非 PAUSED。 */
    private val _foregroundConcessionAllowed = MutableStateFlow(false)
    val foregroundConcessionAllowed: StateFlow<Boolean> = _foregroundConcessionAllowed.asStateFlow()

    /** 用户可交互态：进程前台且（亮屏未锁 或 Activity 已 Resume）。 */
    private val _uiInteractive = MutableStateFlow(false)
    val uiInteractive: StateFlow<Boolean> = _uiInteractive.asStateFlow()

    /** 三态运行模式（单一事实来源）；冷启动 appForeground=false → RUNNING_FULL，主循环开工前需 [awaitStartWindow] 对齐。 */
    private val _mode = MutableStateFlow(PreVecRunMode.RUNNING_FULL)
    val mode: StateFlow<PreVecRunMode> = _mode.asStateFlow()

    @Volatile
    private var listener: Listener? = null

    fun setListener(l: Listener?) {
        listener = l
    }

    /** 当前是否必须暂停预向量化（取批与 encode 均不允许）。 */
    fun isPaused(): Boolean = _mode.value == PreVecRunMode.PAUSED_INTERACTIVE

    /** 当前是否允许全速执行（后台/锁屏）。 */
    fun isRunningFull(): Boolean = _mode.value == PreVecRunMode.RUNNING_FULL

    fun setAppForeground(foreground: Boolean) {
        if (_appForeground.value == foreground) return
        val wasAppForeground = _appForeground.value
        _appForeground.value = foreground
        recompute(wasAppForeground = wasAppForeground)
    }

    /** 冷启动时与 ProcessLifecycleOwner 当前状态对齐，避免默认 false 导致前台误跑。 */
    fun syncAppForegroundFromProcessLifecycle() {
        val started = androidx.lifecycle.ProcessLifecycleOwner.get()
            .lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        setAppForeground(started)
    }

    /** 由 MainActivity onResume/onPause 驱动，与 Keyguard 广播互补。 */
    fun setActivityResumed(resumed: Boolean) {
        if (_activityResumed.value == resumed) return
        _activityResumed.value = resumed
        if (resumed) {
            _appForeground.value = true
            _keepAliveOverlayShowing.value = false
        }
        recompute()
    }

    /** LightSpotApp 加减 1px 保活窗时写入；浮层引起的 ON_START 不得把预向量化打回暂停。 */
    fun setKeepAliveOverlayShowing(showing: Boolean) {
        if (_keepAliveOverlayShowing.value == showing) return
        _keepAliveOverlayShowing.value = showing
        recompute()
    }

    /**
     * 写入亮屏/未锁状态并重算模式。
     * @param force true 时即使值未变也重算，并在暂停态再次强制停止 encode（Activity.onResume 补刷）。
     */
    fun applyScreenInteractive(screenInteractive: Boolean, force: Boolean) {
        val wasScreenInteractive = _screenInteractive.value
        if (wasScreenInteractive == screenInteractive) {
            // 仅 Activity onResume 的 force 补刷在暂停态再停 encode；主循环实查不得每轮误停。
            if (force && isPaused()) listener?.onForcedPausedRefresh()
            return
        }
        _screenInteractive.value = screenInteractive
        recompute(wasScreenInteractive = wasScreenInteractive)
    }

    /** 「前台继续预向量化」开关变化（装配层从 DataStore 收集后写入）。 */
    fun setForegroundConcessionAllowed(allowed: Boolean) {
        if (_foregroundConcessionAllowed.value == allowed) return
        _foregroundConcessionAllowed.value = allowed
        recompute()
    }

    private fun recompute(
        wasScreenInteractive: Boolean = _screenInteractive.value,
        wasAppForeground: Boolean = _appForeground.value,
    ) {
        val wasInteractive = _uiInteractive.value
        val prevMode = _mode.value
        val nowInteractive = computePreVecUiInteractive(
            appForeground = _appForeground.value,
            screenInteractive = _screenInteractive.value,
            activityResumed = _activityResumed.value,
            keepAliveOverlayShowing = _keepAliveOverlayShowing.value,
        )
        _uiInteractive.value = nowInteractive
        val nowMode = computePreVecRunMode(
            uiInteractive = nowInteractive,
            foregroundConcessionAllowed = _foregroundConcessionAllowed.value,
        )
        _mode.value = nowMode
        val appForegroundChanged = wasAppForeground != _appForeground.value
        if (prevMode != nowMode || appForegroundChanged) {
            Log.i(
                TAG,
                "uiGate: mode $prevMode -> $nowMode interactive=$nowInteractive " +
                    "appForeground=${_appForeground.value} screenInteractive=${_screenInteractive.value} " +
                    "activityResumed=${_activityResumed.value} overlay=${_keepAliveOverlayShowing.value} " +
                    "concessionAllowed=${_foregroundConcessionAllowed.value}",
            )
            if (prevMode != nowMode) {
                com.xmankevin.lightspot.util.power.PowerThermalTelemetry.updatePrevecMode(nowMode.name)
            }
        }
        val l = listener ?: return
        when (resolvePreVecModeTransition(prev = prevMode, now = nowMode)) {
            PreVecModeTransitionEvent.ENTER_PAUSED -> l.onEnterPausedInteractive(wasAppForeground)
            PreVecModeTransitionEvent.ENTER_CONCESSION -> l.onEnterConcession(wasAppForeground)
            PreVecModeTransitionEvent.ENTER_FULL ->
                l.onEnterFull(wasInteractive = wasInteractive, appForegroundChanged = appForegroundChanged)
            PreVecModeTransitionEvent.NONE -> Unit
        }
        // 锁屏 → 亮屏未锁（解锁），与应用前后台无关：恢复 defer 暂停的车道。
        if (!wasScreenInteractive && _screenInteractive.value) {
            l.onScreenUnlocked()
        }
    }
}
