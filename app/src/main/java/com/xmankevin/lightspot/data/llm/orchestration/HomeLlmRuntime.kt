package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore

/** 首页端侧 / 云端运行时，不是商店袋。 */
class HomeLlmRuntime(
    val llmTaskRouter: LlmTaskRouter,
    val aiRunners: AiCapabilityRunners,
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val foregroundTaskExecutor: ForegroundTaskExecutor,
    val vectorStore: VectorStore,
    val onDeviceEmbedding: OnDeviceEmbedding,
    val semanticSearchHelper: SemanticSearchHelper,
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val interruptedTaskDataStore: InterruptedTaskDataStore,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
) {
    val engine: LlmEngineOperations = LlmEngineOperations(llmTaskRouter)

    fun cancelQueuedCloudTasks(taskIds: Iterable<String>) {
        for (taskId in taskIds) {
            llmTaskRouter.cancelCloudTask(taskId)
            inferenceTaskCoordinator.requestTaskCancelled(taskId)
        }
    }

    fun cancelOnDeviceTask(taskId: String) = onDeviceTaskQueue.cancelTask(taskId)

    suspend fun snapshotRecentPreVecChunkSummary(windowMs: Long) =
        semanticSearchHelper.snapshotRecentPreVecChunkSummary(windowMs)
}
