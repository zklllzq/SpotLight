package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.insight.topic.TopicSourceSelectionSupport
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.prefs.AiCapability
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.UUID

/**
 * 多篇摘要「选源 → 生成」任务卡的生命周期：入队 / 云端流水线标签 / Embedding 选源阶段 / 前台租约 / 取消。
 * 只驱动 [InferenceTaskCoordinator] 与 [ForegroundTaskExecutor]，不持有摘要状态。
 */
internal class SummarySourceSelectionTask(
    private val llmTaskRouter: LlmTaskRouter,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
) {
    private suspend fun summaryMainModelPhaseLabel(useOnDevice: Boolean): String =
        if (useOnDevice) {
            "Main"
        } else {
            llmTaskRouter.resolveCloudPipelineLabelForCapability(AiCapability.MULTI_SUMMARY)
        }

    suspend fun begin(taskType: String, useOnDevice: Boolean): String? {
        val taskId = UUID.randomUUID().toString()
        val backend = if (useOnDevice) "端侧" else "云端"
        val pipeline = if (useOnDevice) null else summaryMainModelPhaseLabel(false)
        currentCoroutineContext().ensureActive()
        val snap = inferenceTaskCoordinator.queueState.value
        val position = snap.runningTasks.size + snap.queuedTasks.size
        if (!inferenceTaskCoordinator.taskEnqueued(taskId, taskType, backend, position)) return null
        if (pipeline != null) inferenceTaskCoordinator.updateModelPipeline(taskId, backend, pipeline)
        return taskId
    }

    suspend fun <T> runEmbeddingSourceSelection(
        selectionTaskId: String,
        keywords: List<String>,
        useOnDevice: Boolean,
        block: suspend (stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)?) -> T,
    ): T = withInferenceContext(selectionTaskId) {
        inferenceTaskCoordinator.updatePhase(selectionTaskId, SummaryInferenceStages.PHASE_SOURCE_SELECTION)
        val useEmbeddingKnn = TopicSourceSelectionSupport.prepareEmbeddingSelection(
            llmTaskRouter = llmTaskRouter,
            matchTokensNonEmpty = keywords,
            taskId = selectionTaskId,
            coordinator = inferenceTaskCoordinator,
        )
        if (useEmbeddingKnn) {
            inferenceTaskCoordinator.markEmbeddingSummaryPipeline(
                selectionTaskId,
                summaryMainModelPhaseLabel(useOnDevice),
            )
        }
        runSourceSelectionTask(selectionTaskId, useEmbeddingKnn, block)
    }

    private suspend fun <T> runSourceSelectionTask(
        taskId: String,
        useEmbeddingKnn: Boolean,
        block: suspend (stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)?) -> T,
    ): T = TopicSourceSelectionSupport.runTopicSelectionStages(
        taskId = taskId,
        useEmbeddingKnn = useEmbeddingKnn,
        coordinator = inferenceTaskCoordinator,
        block = block,
    )

    /** 只有拿到前台租约并进入运行组后才开始选材。 */
    suspend fun <T> runMultiSummaryForegroundTask(
        selectionTaskId: String,
        block: suspend () -> T,
    ): T = foregroundTaskExecutor.runWithLease(
        selectionTaskId,
        SummaryInferenceStages.PHASE_SOURCE_SELECTION,
        block,
    )

    suspend fun cancel(taskId: String) {
        inferenceTaskCoordinator.taskCancelled(taskId)
    }
}
