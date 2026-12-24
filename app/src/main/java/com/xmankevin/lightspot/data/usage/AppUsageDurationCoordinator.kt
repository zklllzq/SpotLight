package com.xmankevin.lightspot.data.usage

import com.xmankevin.lightspot.util.perf.PerfTrace

/** 只收「正在跑」的信号；排队中的任务由装配处滤掉，不进这里。 */
data class AppUsageDurationSignals(
    val foreground: Boolean,
    val podcastAudible: Boolean,
    val inferenceRunning: Boolean,
    val preVecRunning: Boolean,
)

/**
 * 进程内计时单一所有者：约定状态才累计；离开立刻存；计时期间每分钟再存。
 */
class AppUsageDurationCoordinator(
    savedMs: Long = 0L,
    private val onPersist: (Long) -> Unit = {},
) {
    private val accumulator = AppUsageDurationCountPolicy(savedMs)

    fun displayedMs(): Long = accumulator.displayedMs()

    fun savedMs(): Long = accumulator.savedMs

    fun onSignals(signals: AppUsageDurationSignals, nowMs: Long) {
        PerfTrace.asyncSection("AppUsageDuration.sample") {
            val counting = shouldCountUsage(
                foreground = signals.foreground,
                podcastAudible = signals.podcastAudible,
                inferenceRunning = signals.inferenceRunning,
                preVecRunning = signals.preVecRunning,
            )
            val beforeSaved = accumulator.savedMs
            accumulator.onSample(countingNow = counting, nowMs = nowMs)
            if (accumulator.savedMs != beforeSaved) {
                onPersist(accumulator.savedMs)
            }
        }
    }

    fun replaceSaved(durationMs: Long) {
        accumulator.replaceSaved(durationMs)
    }
}
