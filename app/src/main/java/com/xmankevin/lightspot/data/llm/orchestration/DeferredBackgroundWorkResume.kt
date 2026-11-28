package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 端侧/前台推理占用变化后的统一续跑入口（不绑定具体 AI 能力或任务类型）。
 *
 * 调用方：前台任务终态、端侧队列 worker finally、主 LLM load 结束、云端队列空闲等。
 * 阻塞解除后经 [ForegroundWorkResumeRegistry] 恢复各 batch Provider，再恢复预向量化。
 */
object DeferredBackgroundWorkResume {
    private const val TAG = "ForegroundWorkResume"
    private val rtOrNull get() = ForegroundWorkResumeGraph.runtime
    private val resumeHandler = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "notifyInferenceWorkStateChanged failed", e)
    }

    fun notifyInferenceWorkStateChanged(source: String) {
        val rt = rtOrNull ?: return
        if (!rt.isInferenceTaskCoordinatorInitialized() &&
            !rt.isOnDeviceTaskQueueInitialized()
        ) {
            return
        }
        rt.appScope.launch(Dispatchers.IO + resumeHandler) {
            val blocked = PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true)
            if (!blocked) {
                ForegroundWorkResumeRegistry.resumeAllAfterBlockingWork(source)
                if (rt.isPreVecSchedulerInitialized()) {
                    rt.preVecScheduler.resumePendingPreVectorizationAfterBlockingWork(source)
                }
            } else if (rt.isPreVecSchedulerInitialized()) {
                rt.preVecScheduler.wakeIncrementalPreVectorization()
            }
        }
    }
}
