package com.xmankevin.lightspot.util.coroutines

import kotlin.coroutines.cancellation.CancellationException

/**
 * 与 [runCatching] 相同，但协程取消继续上抛（docs/architecture/constraints.md ADR-03）。
 * `runCatching` 包挂起调用会把取消当普通失败吞掉；包挂起调用一律用本函数。inline，lambda 内可直接调挂起函数。
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
