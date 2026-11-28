package com.xmankevin.lightspot.data.article

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 关正文时等页面收回动画播完。卸正文、清会话都等它，不按固定时长猜：
 * 系统动画倍速、掉帧都会拉长收回，正文和会话要留到页面真正收回。
 * 每次关闭 [arm] 一轮，新一轮会作废上一轮；页面播完调 [finish]。
 */
internal class ArticleCloseAnimationGate {
    @Volatile
    private var pending: CompletableDeferred<Unit>? = null

    fun arm(): CompletableDeferred<Unit> {
        val next = CompletableDeferred<Unit>()
        pending?.cancel()
        pending = next
        return next
    }

    fun finish() {
        pending?.complete(Unit)
    }

    /** 等到播完或超过 [maxMs]；超时照常往下走，不让关闭卡死。播完返回 true。 */
    suspend fun await(round: CompletableDeferred<Unit>, maxMs: Long): Boolean {
        return withTimeoutOrNull(maxMs) { round.await() } != null
    }
}
