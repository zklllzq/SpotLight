package com.xmankevin.lightspot.data.cleanup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 清理数据时取消进行中的 AI 批量 / 画像任务。从进程容器抽出，避免再堆公开方法。 */
class CleanupCancelHost {
    @Volatile
    private var cancelAiInsightBatchHandler: (suspend () -> Unit)? = null

    @Volatile
    private var cancelAiProfileHandler: (suspend () -> Unit)? = null

    fun registerCancelAiInsightBatchHandler(handler: suspend () -> Unit) {
        cancelAiInsightBatchHandler = handler
    }

    fun unregisterCancelAiInsightBatchHandler() {
        cancelAiInsightBatchHandler = null
    }

    suspend fun requestCancelAiInsightBatchFromCleanup() {
        val h = cancelAiInsightBatchHandler ?: return
        withContext(Dispatchers.IO) { h() }
    }

    fun registerCancelAiProfileHandler(handler: suspend () -> Unit) {
        cancelAiProfileHandler = handler
    }

    fun unregisterCancelAiProfileHandler() {
        cancelAiProfileHandler = null
    }

    suspend fun requestCancelAiProfileFromCleanup() {
        val h = cancelAiProfileHandler ?: return
        withContext(Dispatchers.Main.immediate) { h() }
    }
}
