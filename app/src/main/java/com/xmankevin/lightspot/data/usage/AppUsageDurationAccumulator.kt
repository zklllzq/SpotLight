package com.xmankevin.lightspot.data.usage

/**
 * 进程内累计：只加已走过的整段；杀进程后只用上次已存值。
 */
class AppUsageDurationCountPolicy(
    savedMs: Long = 0L,
) {
    var savedMs: Long = savedMs.coerceAtLeast(0L)
        private set
    var unsavedMs: Long = 0L
        private set
    private var counting: Boolean = false
    private var lastTickMs: Long = 0L
    private var lastPersistMs: Long = 0L
    private var hasTick: Boolean = false

    fun displayedMs(): Long = savedMs + unsavedMs

    fun onSample(countingNow: Boolean, nowMs: Long) {
        if (counting && hasTick && nowMs > lastTickMs) {
            unsavedMs += nowMs - lastTickMs
        }
        counting = countingNow
        lastTickMs = nowMs
        if (!hasTick) lastPersistMs = nowMs
        hasTick = true
        if (!countingNow) {
            persistUnsaved()
        } else if (nowMs - lastPersistMs >= 60_000L) {
            persistUnsaved()
            lastPersistMs = nowMs
        }
    }

    fun persistUnsaved() {
        savedMs += unsavedMs
        unsavedMs = 0L
    }

    fun replaceSaved(durationMs: Long) {
        savedMs = durationMs.coerceAtLeast(0L)
        unsavedMs = 0L
    }
}
