package com.xmankevin.lightspot.data.llm.engine

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 端侧 generate 超时门闩。
 *
 * 超时只认计时器自己跑满后置位的 [timedOut]。生成结束后取消计时器不算超时：
 * 协程取消收尾后 [Job.isCompleted] 也会变成 true，不能拿它当超时信号。
 */
internal class OnDeviceGenerateTimeoutGate(
    private val timeoutMs: Long,
    private val onTimeout: () -> Unit,
) {
    private val timedOut = AtomicBoolean(false)
    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        job = scope.launch {
            delay(timeoutMs)
            timedOut.set(true)
            onTimeout()
        }
    }

    /** 生成已返回：停表。仅当计时器已经跑满才返回 true。 */
    fun finishAndWasTimedOut(): Boolean {
        job?.cancel()
        return timedOut.get()
    }

    fun cancel() {
        job?.cancel()
    }
}
