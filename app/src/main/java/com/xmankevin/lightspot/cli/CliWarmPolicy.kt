package com.xmankevin.lightspot.cli

data class CliWarmState(
    val homeInteractive: Boolean,
    val pageLogicBound: Boolean,
    val glassReady: Boolean,
)

/**
 * 焦点 ≠ 可发令。握手永远可回；其它命令在套接字线程等到首页可点且页面逻辑已接上。
 */
object CliWarmPolicy {
    const val DispatchWaitMs = 8_000L
    const val DispatchPollMs = 50L
    const val ObserveWaitMs = 2_000L

    fun isHandshake(name: String): Boolean =
        name == "ping" ||
            name.startsWith("observe.") ||
            CliAgentGuide.isGuideCommand(name)

    fun canDispatch(state: CliWarmState): Boolean =
        state.homeInteractive && state.pageLogicBound

    fun blockedByGlass(state: CliWarmState): Boolean {
        state.glassReady
        return false
    }

    fun shouldLaunchWarmActivity(mainHasFocus: Boolean): Boolean = !mainHasFocus

    fun waitUntilDispatchReady(
        timeoutMs: Long = DispatchWaitMs,
        pollMs: Long = DispatchPollMs,
        sleep: (Long) -> Unit = { Thread.sleep(it) },
        clockMs: () -> Long = { System.currentTimeMillis() },
        state: () -> CliWarmState,
    ): Boolean {
        if (canDispatch(state())) return true
        val deadline = clockMs() + timeoutMs
        while (clockMs() < deadline) {
            sleep(pollMs)
            if (canDispatch(state())) return true
        }
        return canDispatch(state())
    }

    /**
     * 只给观察栏等探针，不挡握手成败。
     * 发令门仍是 [canDispatch]；这里齐的是 route + 玻璃探针。
     */
    fun waitUntilObserveReady(
        timeoutMs: Long = ObserveWaitMs,
        pollMs: Long = DispatchPollMs,
        sleep: (Long) -> Unit = { Thread.sleep(it) },
        clockMs: () -> Long = { System.currentTimeMillis() },
        probes: () -> Boolean,
    ): Boolean {
        if (probes()) return true
        val deadline = clockMs() + timeoutMs
        while (clockMs() < deadline) {
            sleep(pollMs)
            if (probes()) return true
        }
        return probes()
    }
}
