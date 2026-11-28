package com.xmankevin.lightspot.core.concurrent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 同键单飞：后到的调用加入进行中的那一次，不另开一轮。
 * 加入方被取消不会取消共享执行；只有 owner 取消才取消共享结果。
 */
class JoinableSingleFlight<T> {
    private val mutex = Mutex()
    private var inFlight: CompletableDeferred<T>? = null

    suspend fun joinOrRun(
        onJoin: (() -> Unit)? = null,
        block: suspend () -> T,
    ): T {
        val (deferred, owner) = mutex.withLock {
            val existing = inFlight
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<T>()
                inFlight = created
                created to true
            }
        }
        if (!owner) {
            onJoin?.invoke()
            return deferred.await()
        }
        try {
            val result = block()
            deferred.complete(result)
            return result
        } catch (e: CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Throwable) {
            deferred.completeExceptionally(e)
            throw e
        } finally {
            mutex.withLock {
                if (inFlight === deferred) inFlight = null
            }
        }
    }
}
