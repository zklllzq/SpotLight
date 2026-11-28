package com.xmankevin.lightspot.data.llm

import java.util.concurrent.atomic.AtomicInteger

/**
 * 端侧摘要 Map-Reduce 占用窗口：任意 return / 异常都必须把计数扣回。
 * 云端摘要排队/HTTP **禁止**走这里（否则预向量化会把「等云端租约」误当成端侧工作）。
 */
internal suspend inline fun <T> withAiSummaryNativeOccupancy(
    count: AtomicInteger,
    block: suspend () -> T,
): T {
    count.incrementAndGet()
    return try {
        block()
    } finally {
        val left = count.decrementAndGet()
        if (left < 0) count.set(0)
    }
}
