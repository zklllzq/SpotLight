package com.xmankevin.lightspot.data.article

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield

/**
 * 与 [rememberArticleHeavyContentReady] 对齐的重正文 / blocks merge 提交门控。
 */
object ArticleEnterIdleCommitGate {

    suspend fun awaitBeforeCommit(
        openUptimeMs: Long,
        fastPath: Boolean,
        shouldAbort: () -> Boolean,
    ) {
        if (shouldAbort()) return
        val targetMs = TransitionGate.enterIdleCommitDelayMs(fastPath)
        val elapsed = SystemClock.uptimeMillis() - openUptimeMs
        val waitMs = (targetMs - elapsed).coerceAtLeast(0L)
        if (waitMs > 0L) delay(waitMs)
        if (shouldAbort()) return
        yield()
    }

    fun shouldCommitMerge(stateLink: String?, targetLink: String, isArticleClosing: Boolean): Boolean {
        if (isArticleClosing) return false
        if (stateLink != targetLink) return false
        return true
    }
}
