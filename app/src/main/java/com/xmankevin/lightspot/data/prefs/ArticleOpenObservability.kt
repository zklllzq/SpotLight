package com.xmankevin.lightspot.data.prefs

import android.util.Log
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * 资讯 openArticle 可观测（进程内计数 + logcat，供 P2 snapshot 决策）。
 * 不持久化；Debug/内测通过 `adb logcat -s ArticleOpenObs` 查看汇总。
 */
object ArticleOpenObservability {
    private const val TAG = "ArticleOpenObs"

    val openAttemptCount = AtomicInteger(0)
    val duplicateSkipCount = AtomicInteger(0)
    val snapshotBlocksHitCount = AtomicInteger(0)
    val snapshotPresentNoBlocksCount = AtomicInteger(0)
    val snapshotMissCount = AtomicInteger(0)
    val blockCacheHitCount = AtomicInteger(0)
    val blockCacheMissCount = AtomicInteger(0)

    private val totalOpenDurationMs = AtomicLong(0)
    private val openDurationSampleCount = AtomicInteger(0)
    private val totalEarlyIoDurationMs = AtomicLong(0)
    private val earlyIoSampleCount = AtomicInteger(0)

    enum class SnapshotOutcome {
        /** 快照 JSON 命中且 blocks 可用 */
        HIT_BLOCKS,
        /** 快照文件存在但 blocks 不可用 */
        PRESENT_NO_BLOCKS,
        /** 无快照或读失败 */
        MISS,
    }

    fun recordOpenAttempt() {
        openAttemptCount.incrementAndGet()
    }

    fun recordDuplicateSkip() {
        duplicateSkipCount.incrementAndGet()
    }

    fun recordBlockCacheHit(hit: Boolean) {
        if (hit) blockCacheHitCount.incrementAndGet() else blockCacheMissCount.incrementAndGet()
    }

    fun recordSnapshotOutcome(outcome: SnapshotOutcome) {
        when (outcome) {
            SnapshotOutcome.HIT_BLOCKS -> snapshotBlocksHitCount.incrementAndGet()
            SnapshotOutcome.PRESENT_NO_BLOCKS -> snapshotPresentNoBlocksCount.incrementAndGet()
            SnapshotOutcome.MISS -> snapshotMissCount.incrementAndGet()
        }
    }

    fun recordOpenCompleted(totalMs: Long, earlyIoMs: Long) {
        if (totalMs >= 0) {
            totalOpenDurationMs.addAndGet(totalMs)
            openDurationSampleCount.incrementAndGet()
        }
        if (earlyIoMs >= 0) {
            totalEarlyIoDurationMs.addAndGet(earlyIoMs)
            earlyIoSampleCount.incrementAndGet()
        }
        logSummaryIfSample(totalMs, earlyIoMs)
    }

    fun snapshotHitRatePercent(): Double? {
        val denom = snapshotBlocksHitCount.get() +
            snapshotPresentNoBlocksCount.get() +
            snapshotMissCount.get()
        if (denom == 0) return null
        return snapshotBlocksHitCount.get() * 100.0 / denom
    }

    fun avgOpenDurationMs(): Double? {
        val n = openDurationSampleCount.get()
        if (n == 0) return null
        return totalOpenDurationMs.get().toDouble() / n
    }

    fun avgEarlyIoDurationMs(): Double? {
        val n = earlyIoSampleCount.get()
        if (n == 0) return null
        return totalEarlyIoDurationMs.get().toDouble() / n
    }

    /** 单测重置进程内计数（不用于生产路径）。 */
    internal fun resetForTest() {
        openAttemptCount.set(0)
        duplicateSkipCount.set(0)
        snapshotBlocksHitCount.set(0)
        snapshotPresentNoBlocksCount.set(0)
        snapshotMissCount.set(0)
        blockCacheHitCount.set(0)
        blockCacheMissCount.set(0)
        totalOpenDurationMs.set(0)
        openDurationSampleCount.set(0)
        totalEarlyIoDurationMs.set(0)
        earlyIoSampleCount.set(0)
    }

    private fun logSummaryIfSample(totalMs: Long, earlyIoMs: Long) {
        val snapRate = snapshotHitRatePercent()?.roundToInt()
        val avgOpen = avgOpenDurationMs()?.roundToInt()
        val avgEarly = avgEarlyIoDurationMs()?.roundToInt()
        runCatching {
            Log.i(
                TAG,
                "open total=${totalMs}ms earlyIO=${earlyIoMs}ms " +
                    "snapHit=${snapshotBlocksHitCount.get()} snapNoBlocks=${snapshotPresentNoBlocksCount.get()} " +
                    "snapMiss=${snapshotMissCount.get()} snapRate=${snapRate ?: "—"}% " +
                    "blockHit=${blockCacheHitCount.get()} blockMiss=${blockCacheMissCount.get()} " +
                    "avgOpen=${avgOpen ?: "—"}ms avgEarlyIO=${avgEarly ?: "—"}ms " +
                    "dupSkip=${duplicateSkipCount.get()} attempts=${openAttemptCount.get()}",
            )
        }
    }
}
