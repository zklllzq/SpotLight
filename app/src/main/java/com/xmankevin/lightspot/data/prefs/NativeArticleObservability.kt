package com.xmankevin.lightspot.data.prefs

import java.util.concurrent.atomic.AtomicInteger

/**
 * 原生资讯正文埋点计数器（内存，进程内有效）。
 * 用于开发调试与可观测，不持久化。
 */
object NativeArticleObservability {
    val parseSuccessCount = AtomicInteger(0)
    val parsePartialCount = AtomicInteger(0)
    val parseFailedCount = AtomicInteger(0)
    val blockRenderFailedCount = AtomicInteger(0)
    val migrateSuccessCount = AtomicInteger(0)

    fun recordParseSuccess() = parseSuccessCount.incrementAndGet()
    fun recordParsePartial() = parsePartialCount.incrementAndGet()
    fun recordParseFailed() = parseFailedCount.incrementAndGet()
    fun recordBlockRenderFailed() = blockRenderFailedCount.incrementAndGet()
    fun recordMigrateSuccess() = migrateSuccessCount.incrementAndGet()
}
