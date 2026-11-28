package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceTelemetry
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
import com.xmankevin.lightspot.data.llm.inference.MnnContextMetrics
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
/**
 * 单卡批量前台推理任务的历史落库：整批仅一条 [InferenceTaskRecord]。
 * 与 [InferenceTaskCoordinator] 内 skipPerItemHistory 的类型配合，由业务层在终止前调用。
 */
object BatchForegroundInferenceHistoryWriter {
    suspend fun flushAiInsightBatchRun(
        batchRecordId: String,
        sumMs: Long,
        executedCount: Int,
        aiInsightArticleLinks: List<String>,
        outcome: BatchForegroundTerminalOutcome,
        /** 终止时已有处理进度但成功子项为 0 时，仍落一条「部分运行成功」历史。 */
        processedItemCount: Int = executedCount,
    ) {
        val rt = ForegroundWorkResumeGraph.runtime ?: return
        if (!BatchForegroundInferenceHistory.shouldWriteHistory(processedItemCount.coerceAtLeast(executedCount))) return
        val (success, partialSuccess) = BatchForegroundInferenceHistory.recordSuccessFlags(outcome)
        val labels = rt.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
            AiCapability.ARTICLE_QUICK_READ,
        )
        val isCloudBatch = labels.first.contains("云端")
        val coordinator = rt.inferenceTaskCoordinator
        val onDeviceMnnMetrics = if (!isCloudBatch) {
            InferenceTaskCoordinator.parseMnnContextMetrics(
                coordinator.takeMnnContextJsonForHistory(batchRecordId, labels.first),
            )
        } else {
            null
        }
        val stageEvents = if (isCloudBatch) {
            InferenceStageEventMerge.resolveCloudStagesForRecord(
                stageEvents = coordinator.drainMergedCloudStageEvents(batchRecordId),
                durationMs = sumMs,
            )
        } else {
            val rawOnDeviceStages = coordinator.drainRawStageEventsForHistory(batchRecordId)
            InferenceStageEventMerge.resolveOnDeviceStagesForRecord(
                InferenceTaskRecord(
                    taskId = batchRecordId,
                    taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
                    backend = labels.first,
                    articleTitle = null,
                    articleLink = null,
                    completedAt = System.currentTimeMillis(),
                    durationMs = sumMs,
                    stageEvents = rawOnDeviceStages,
                    prefillUs = onDeviceMnnMetrics?.prefillUs,
                    decodeUs = onDeviceMnnMetrics?.decodeUs,
                    sampleUs = onDeviceMnnMetrics?.sampleUs,
                ),
            ) ?: InferenceStageEventMerge.buildOnDeviceInsightFallbackStages(sumMs)
        }
        val cloudMetrics = if (isCloudBatch) {
            coordinator.snapshotCloudMetricsForTask(batchRecordId)
        } else {
            null
        }
        val (batchTotalTokens, batchTokensPerSec) = if (isCloudBatch) {
            coordinator.cloudTokenFieldsForHistoryRecord(batchRecordId, sumMs)
        } else {
            InferenceTaskCoordinator.resolveTokenMetricsForHistory(
                backend = labels.first,
                mnnMetrics = onDeviceMnnMetrics
                    ?: MnnContextMetrics(
                        totalTokens = null,
                        tokensPerSec = null,
                        prefillUs = null,
                        decodeUs = null,
                        sampleUs = null,
                        promptLen = null,
                        genSeqLen = null,
                        hardwareBackend = null,
                    ),
                cloudTotalTokens = null,
                cloudTokensPerSec = null,
                durationMs = sumMs,
            )
        }
        val firstByteMs = stageEvents.firstOrNull { it.stageId == "first_byte" }?.durationMs
        val streamMs = stageEvents.firstOrNull { it.stageId == "stream" }?.durationMs
        val capturedInsightLogs = InferenceTaskExecutionLogCapture.takeSnapshot(batchRecordId)
        rt.inferenceTaskHistoryDataStore.addRecord(
            InferenceTaskRecord(
                taskId = batchRecordId,
                taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
                backend = labels.first,
                articleTitle = null,
                articleLink = null,
                completedAt = System.currentTimeMillis(),
                durationMs = sumMs,
                success = success,
                partialSuccess = partialSuccess,
                totalTokens = batchTotalTokens,
                tokensPerSec = batchTokensPerSec,
                modelPipeline = labels.second,
                pipelineDescription = labels.third,
                itemCount = executedCount,
                aiInsightArticleLinks = aiInsightArticleLinks,
                traceId = batchRecordId,
                stageEvents = stageEvents,
                prefillUs = onDeviceMnnMetrics?.prefillUs,
                decodeUs = onDeviceMnnMetrics?.decodeUs,
                sampleUs = onDeviceMnnMetrics?.sampleUs,
                promptLen = onDeviceMnnMetrics?.promptLen,
                genSeqLen = onDeviceMnnMetrics?.genSeqLen,
                hardwareBackend = onDeviceMnnMetrics?.hardwareBackend ?: labels.second.takeIf { !isCloudBatch },
                httpStatus = cloudMetrics?.httpStatus ?: if (isCloudBatch && success) 200 else null,
                firstTokenMs = firstByteMs ?: cloudMetrics?.firstTokenMs,
                streamMs = streamMs ?: cloudMetrics?.streamMs,
                apiEndpoint = if (isCloudBatch) {
                    cloudMetrics?.apiEndpoint ?: CloudInferenceTelemetry.CHAT_COMPLETIONS_ENDPOINT
                } else {
                    null
                },
            ),
            capturedExecutionLogLines = capturedInsightLogs,
        )
        if (isCloudBatch) {
            coordinator.discardCloudMetricsForTask(batchRecordId)
        }
    }

    suspend fun flushInboxTriageBatchRun(
        taskId: String,
        durationMs: Long,
        processedItemCount: Int,
        articleTitle: String?,
        outcome: BatchForegroundTerminalOutcome,
        usedCloud: Boolean,
        failureReason: String? = null,
    ) {
        val stats = com.xmankevin.lightspot.data.llm.BatchWorkStats(
            durationMs = durationMs,
            processedItemCount = processedItemCount,
            articleTitle = articleTitle,
            usedCloud = usedCloud,
            failureReason = failureReason,
        )
        if (!BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats,
                outcome = outcome,
                taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            )
        ) {
            return
        }
        val rt = ForegroundWorkResumeGraph.runtime ?: return
        val (success, partialSuccess) = BatchForegroundInferenceHistory.recordSuccessFlags(outcome)
        val labels = if (usedCloud) {
            Triple("云端", "云端", rt.llmTaskRouter.resolveCloudPipelineLabelForCapability(AiCapability.HOME_INBOX_TRIAGE))
        } else {
            rt.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
                AiCapability.HOME_INBOX_TRIAGE,
            )
        }
        val backend = labels.first
        val coordinator = rt.inferenceTaskCoordinator
        val onDeviceMnnMetrics = if (!usedCloud) {
            InferenceTaskCoordinator.parseMnnContextMetrics(
                coordinator.takeMnnContextJsonForHistory(taskId, backend),
            )
        } else {
            null
        }
        val stageEvents = if (usedCloud) {
            InferenceStageEventMerge.resolveCloudStagesForRecord(
                stageEvents = coordinator.drainMergedCloudStageEvents(taskId),
                durationMs = durationMs,
            )
        } else {
            val rawOnDeviceStages = coordinator.drainRawStageEventsForHistory(taskId)
            InferenceStageEventMerge.resolveOnDeviceStagesForRecord(
                InferenceTaskRecord(
                    taskId = taskId,
                    taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                    backend = backend,
                    articleTitle = articleTitle,
                    articleLink = null,
                    completedAt = System.currentTimeMillis(),
                    durationMs = durationMs,
                    stageEvents = rawOnDeviceStages,
                    prefillUs = onDeviceMnnMetrics?.prefillUs,
                    decodeUs = onDeviceMnnMetrics?.decodeUs,
                    sampleUs = onDeviceMnnMetrics?.sampleUs,
                ),
            )
        }
        val cloudMetrics = if (usedCloud) {
            coordinator.snapshotCloudMetricsForTask(taskId)
        } else {
            null
        }
        val (totalTokens, tokensPerSec) = if (usedCloud) {
            coordinator.cloudTokenFieldsForHistoryRecord(taskId, durationMs)
        } else {
            InferenceTaskCoordinator.resolveTokenMetricsForHistory(
                backend = backend,
                mnnMetrics = onDeviceMnnMetrics
                    ?: MnnContextMetrics(
                        totalTokens = null,
                        tokensPerSec = null,
                        prefillUs = null,
                        decodeUs = null,
                        sampleUs = null,
                        promptLen = null,
                        genSeqLen = null,
                        hardwareBackend = null,
                    ),
                cloudTotalTokens = null,
                cloudTokensPerSec = null,
                durationMs = durationMs,
            )
        }
        val firstByteMs = stageEvents?.firstOrNull { it.stageId == "first_byte" }?.durationMs
        val streamMs = stageEvents?.firstOrNull { it.stageId == "stream" }?.durationMs
        val capturedLogs = InferenceTaskExecutionLogCapture.takeSnapshot(taskId)
        rt.inferenceTaskHistoryDataStore.addRecord(
            InferenceTaskRecord(
                taskId = taskId,
                taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                backend = backend,
                articleTitle = articleTitle,
                articleLink = null,
                completedAt = System.currentTimeMillis(),
                durationMs = durationMs,
                success = success,
                partialSuccess = partialSuccess,
                totalTokens = totalTokens,
                tokensPerSec = tokensPerSec,
                modelPipeline = labels.second,
                pipelineDescription = labels.third,
                itemCount = processedItemCount,
                traceId = taskId,
                stageEvents = stageEvents,
                prefillUs = onDeviceMnnMetrics?.prefillUs,
                decodeUs = onDeviceMnnMetrics?.decodeUs,
                sampleUs = onDeviceMnnMetrics?.sampleUs,
                promptLen = onDeviceMnnMetrics?.promptLen,
                genSeqLen = onDeviceMnnMetrics?.genSeqLen,
                hardwareBackend = onDeviceMnnMetrics?.hardwareBackend ?: labels.second.takeIf { !usedCloud },
                httpStatus = cloudMetrics?.httpStatus ?: if (usedCloud && success) 200 else null,
                firstTokenMs = firstByteMs ?: cloudMetrics?.firstTokenMs,
                streamMs = streamMs ?: cloudMetrics?.streamMs,
                failureReason = failureReason,
                apiEndpoint = if (usedCloud) {
                    cloudMetrics?.apiEndpoint ?: CloudInferenceTelemetry.CHAT_COMPLETIONS_ENDPOINT
                } else {
                    null
                },
            ),
            capturedExecutionLogLines = capturedLogs,
        )
        if (usedCloud) {
            coordinator.discardCloudMetricsForTask(taskId)
        }
    }
}
