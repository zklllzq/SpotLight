package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.insight.topic.TopicSourceSelectionSupport
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.prefs.AiCapability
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

    data class BeginResult(
        val taskId: String,
        /** 入队时队列里已有其它任务：摘要卡应显示 waiting，而非 generating。 */
        val waitingBehindOtherTasks: Boolean,
    )

    suspend fun begin(taskType: String, useOnDevice: Boolean): BeginResult {
        val taskId = UUID.randomUUID().toString()
        val backend = if (useOnDevice) "端侧" else "云端"
        val snap = inferenceTaskCoordinator.queueState.value
        val tasksAhead = (snap.runningTasks + snap.queuedTasks).size
        inferenceTaskCoordinator.taskEnqueued(taskId, taskType, backend, tasksAhead)
        if (!useOnDevice) {
            inferenceTaskCoordinator.updateModelPipeline(
                taskId,
                "云端",
                llmTaskRouter.resolveCloudPipelineLabelForCapability(AiCapability.MULTI_SUMMARY),
            )
        }
        return BeginResult(taskId = taskId, waitingBehindOtherTasks = tasksAhead > 0)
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

    /** [onTurnAcquired] 在排到本任务、开始执行前回调：摘要卡由 waiting 转 generating 的唯一时机。 */
    suspend fun <T> runMultiSummaryForegroundTask(
        selectionTaskId: String,
        onTurnAcquired: () -> Unit,
        block: suspend () -> T,
    ): T = foregroundTaskExecutor.runWithLease(
        selectionTaskId,
        SummaryInferenceStages.PHASE_SOURCE_SELECTION,
    ) {
        onTurnAcquired()
        block()
    }

    fun cancel(taskId: String) {
        inferenceTaskCoordinator.taskCancelled(taskId)
    }
}
