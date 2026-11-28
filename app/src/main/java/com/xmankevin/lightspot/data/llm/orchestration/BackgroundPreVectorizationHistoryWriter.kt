package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.NOT_INTERESTED_CONSOLIDATION_RUN_MODE
import com.xmankevin.lightspot.data.llm.NOT_INTERESTED_CONSOLIDATION_TASK
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceTelemetry
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
import com.xmankevin.lightspot.data.llm.inference.PreVecStageEvents
import com.xmankevin.lightspot.data.llm.inference.mergeInferenceStageEvents
private const val TAG = "LightSpot/PreVecHistory"

/**
 * 后台预向量化 / 增强预向量化完成后写入推理任务历史，避免循环 break 时漏记。
 */
object BackgroundPreVectorizationHistoryWriter {
    private val rt get() = PreVecHistoryWriterGraph.require()

    /**
     * 合并全局车道 state 与本轮批处理累加器；任一侧有有效执行量即可写入历史。
     * 避免车道 reset / [transitionStandardPreVectorTaskToRunning] 清零后 finally 漏记。
     */
    internal fun resolvePreVecFlushMetrics(
        stateExecutedCount: Int,
        stateTotalSumMs: Long,
        batchProcessedItemCount: Int,
        batchTotalDurationMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
    ): Pair<Int, Long>? {
        val itemCount = maxOf(stateExecutedCount, batchProcessedItemCount)
        var durationMs = maxOf(stateTotalSumMs, batchTotalDurationMs)
        if (durationMs <= 0L && encodeStageEvents.isNotEmpty()) {
            durationMs = encodeStageEvents.sumOf { it.durationMs }.coerceAtLeast(1L)
        }
        if (itemCount <= 0 || durationMs <= 0L) return null
        return itemCount to durationMs
    }

    /** 是否有可写入历史的有效执行量（与 flush 早退条件一致）。 */
    internal fun shouldFlushLane(executedCount: Int, totalSumMs: Long): Boolean =
        executedCount > 0 && totalSumMs > 0L

    suspend fun flushStandardRun(
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        captureBatchIds: Set<String> = emptySet(),
        batchProcessedItemCount: Int = 0,
        batchTotalDurationMs: Long = 0L,
    ): Boolean {
        val st = rt.backgroundPreVectorizationState.value.standard
        val metrics = resolvePreVecFlushMetrics(
            stateExecutedCount = st.executedCount,
            stateTotalSumMs = st.totalSumMs,
            batchProcessedItemCount = batchProcessedItemCount,
            batchTotalDurationMs = batchTotalDurationMs,
            encodeStageEvents = encodeStageEvents,
        )
        if (metrics == null) {
            Log.w(
                TAG,
                "flushStandardRun skipped: state=${st.executedCount}/${st.totalSumMs}ms " +
                    "batch=$batchProcessedItemCount/${batchTotalDurationMs}ms events=${encodeStageEvents.size}",
            )
            return false
        }
        val (itemCount, durationMs) = metrics
        val captured = InferenceTaskExecutionLogCapture.takeSnapshotsForTaskIds(captureBatchIds)
        rt.inferenceTaskHistoryDataStore.addRecord(
            buildHistoryRecord(
                taskIdPrefix = "bg_prevec",
                taskType = "后台预向量化",
                durationMs = durationMs,
                itemCount = itemCount,
                totalLoadMs = totalLoadMs,
                encodeStageEvents = encodeStageEvents,
                encodePhase = SemanticSearchHelper.PreVecPhase.STANDARD,
                backend = st.backend,
                modelPipeline = st.modelPipeline,
            ),
            capturedExecutionLogLines = captured.takeIf { it.isNotEmpty() },
        )
        Log.i(TAG, "flushStandardRun: wrote history items=$itemCount durationMs=$durationMs")
        rt.updateBackgroundPreVectorizationState { s ->
            s.copy(standard = BackgroundPreVectorizationState.default().standard)
        }
        return true
    }

    suspend fun flushEnhancementRun(
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        captureBatchIds: Set<String> = emptySet(),
        batchProcessedItemCount: Int = 0,
        batchTotalDurationMs: Long = 0L,
    ): Boolean {
        val enh = rt.backgroundPreVectorizationState.value.enhancement
        val metrics = resolvePreVecFlushMetrics(
            stateExecutedCount = enh.executedCount,
            stateTotalSumMs = enh.totalSumMs,
            batchProcessedItemCount = batchProcessedItemCount,
            batchTotalDurationMs = batchTotalDurationMs,
            encodeStageEvents = encodeStageEvents,
        )
        if (metrics == null) {
            Log.w(
                TAG,
                "flushEnhancementRun skipped: state=${enh.executedCount}/${enh.totalSumMs}ms " +
                    "batch=$batchProcessedItemCount/${batchTotalDurationMs}ms events=${encodeStageEvents.size}",
            )
            return false
        }
        val (itemCount, durationMs) = metrics
        val captured = InferenceTaskExecutionLogCapture.takeSnapshotsForTaskIds(captureBatchIds)
        rt.inferenceTaskHistoryDataStore.addRecord(
            buildHistoryRecord(
                taskIdPrefix = "bg_enhance",
                taskType = "后台增强预向量化",
                durationMs = durationMs,
                itemCount = itemCount,
                totalLoadMs = totalLoadMs,
                encodeStageEvents = encodeStageEvents,
                encodePhase = SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
                backend = enh.backend,
                modelPipeline = enh.modelPipeline,
            ),
            capturedExecutionLogLines = captured.takeIf { it.isNotEmpty() },
        )
        Log.i(TAG, "flushEnhancementRun: wrote history items=$itemCount durationMs=$durationMs")
        rt.updateBackgroundPreVectorizationState { s ->
            s.copy(enhancement = BackgroundPreVectorizationState.default().enhancement)
        }
        return true
    }

    suspend fun flushNotInterestedConsolidationRun(
        durationMs: Long,
        loadMs: Long,
        mergedRows: Int,
        scopeCount: Int,
        powerMw: Long,
        captureTaskId: String,
    ) {
        val effectiveDuration = durationMs.coerceAtLeast(1L)
        val itemCount = maxOf(scopeCount, mergedRows, 1)
        val captured = InferenceTaskExecutionLogCapture.takeSnapshot(captureTaskId)
        rt.inferenceTaskHistoryDataStore.addRecord(
            InferenceTaskRecord(
                taskId = captureTaskId,
                taskType = NOT_INTERESTED_CONSOLIDATION_TASK,
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = System.currentTimeMillis(),
                durationMs = effectiveDuration,
                success = true,
                modelPipeline = NOT_INTERESTED_CONSOLIDATION_RUN_MODE,
                pipelineDescription = "Embedding",
                hardwareBackend = NOT_INTERESTED_CONSOLIDATION_RUN_MODE,
                itemCount = itemCount,
                stageEvents = PreVecStageEvents.buildNotInterestedConsolidationStages(
                    durationMs = effectiveDuration,
                    loadMs = loadMs,
                    mergedRows = mergedRows,
                    powerMw = powerMw,
                    scopeCount = itemCount,
                ),
            ),
            capturedExecutionLogLines = captured.takeIf { it.isNotEmpty() },
        )
    }

    suspend fun flushAiUserProfileRun(
        durationMs: Long,
        usedCloud: Boolean,
        stageCollectMs: Long,
        stageNiMs: Long,
        stageLlmMs: Long,
        captureTaskId: String,
        success: Boolean = true,
        profileBefore: com.xmankevin.lightspot.data.insight.profile.AiUserProfile? = null,
        profileAfter: com.xmankevin.lightspot.data.insight.profile.AiUserProfile? = null,
        cloudPipelineDescription: String? = null,
    ) {
        val effectiveDuration = durationMs.coerceAtLeast(1L)
        val labels = rt.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
            com.xmankevin.lightspot.data.prefs.AiCapability.AI_USER_PROFILE,
        )
        val backend = labels.first
        val isCloudBatch = backend.contains("云端")
        val coordinator = rt.inferenceTaskCoordinator
        val llmMs = stageLlmMs.coerceAtLeast(1L)
        val contextJson = if (!isCloudBatch) {
            coordinator.takeMnnContextJsonForHistory(captureTaskId, backend)
        } else {
            null
        }
        val mnnMetrics = InferenceTaskCoordinator.parseMnnContextMetrics(contextJson)

        val llmExecutionStages = if (isCloudBatch) {
            coordinator.drainMergedCloudStageEvents(captureTaskId)
                ?: InferenceStageEventMerge.synthesizeCloudStagesFromTotalDuration(llmMs)
        } else {
            val recorded = coordinator.drainRawStageEventsForHistory(captureTaskId)
            mergeInferenceStageEvents(recorded, mnnMetrics)
                ?: InferenceStageEventMerge.buildOnDeviceInsightFallbackStages(llmMs)
        }
        val stageEvents = InferenceStageEventMerge.buildAiProfileHistoryStageEvents(
            durationMs = effectiveDuration,
            stageCollectMs = stageCollectMs,
            stageNiMs = stageNiMs,
            llmExecutionStages = llmExecutionStages,
        )

        val cloudMetrics = if (isCloudBatch) {
            coordinator.snapshotCloudMetricsForTask(captureTaskId)
        } else {
            null
        }
        val (totalTokens, tokensPerSec) = if (isCloudBatch) {
            coordinator.cloudTokenFieldsForHistoryRecord(captureTaskId, effectiveDuration)
        } else {
            InferenceTaskCoordinator.resolveTokenMetricsForHistory(
                backend = backend,
                mnnMetrics = mnnMetrics,
                cloudTotalTokens = null,
                cloudTokensPerSec = null,
                durationMs = effectiveDuration,
            )
        }
        val firstByteMs = llmExecutionStages.firstOrNull { it.stageId == "first_byte" }?.durationMs
        val streamMsFromStages = llmExecutionStages.firstOrNull { it.stageId == "stream" }?.durationMs
        val derivedCloudTiming = InferenceStageEventMerge.deriveCloudMetricsFromStageEvents(stageEvents)
        val captured = InferenceTaskExecutionLogCapture.takeSnapshot(captureTaskId)
        val aiProfileBeforeSnapshot = if (success) {
            com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot.from(profileBefore)
        } else {
            null
        }
        val aiProfileAfterSnapshot = if (success) {
            com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot.from(profileAfter)
        } else {
            null
        }
        rt.inferenceTaskHistoryDataStore.addRecord(
            InferenceTaskRecord(
                taskId = captureTaskId,
                taskType = "AI 画像",
                backend = backend,
                articleTitle = null,
                articleLink = null,
                completedAt = System.currentTimeMillis(),
                durationMs = effectiveDuration,
                success = success,
                totalTokens = totalTokens,
                tokensPerSec = tokensPerSec,
                modelPipeline = labels.second,
                pipelineDescription = cloudPipelineDescription ?: labels.third,
                hardwareBackend = mnnMetrics.hardwareBackend ?: labels.second.takeIf { !isCloudBatch },
                itemCount = 1,
                stageEvents = stageEvents,
                prefillUs = mnnMetrics.prefillUs,
                decodeUs = mnnMetrics.decodeUs,
                sampleUs = mnnMetrics.sampleUs,
                promptLen = mnnMetrics.promptLen,
                genSeqLen = mnnMetrics.genSeqLen,
                httpStatus = cloudMetrics?.httpStatus ?: if (isCloudBatch && success) 200 else null,
                firstTokenMs = firstByteMs ?: cloudMetrics?.firstTokenMs ?: derivedCloudTiming.first,
                streamMs = streamMsFromStages ?: cloudMetrics?.streamMs ?: derivedCloudTiming.second,
                apiEndpoint = cloudMetrics?.apiEndpoint
                    ?: if (isCloudBatch) CloudInferenceTelemetry.CHAT_COMPLETIONS_ENDPOINT else null,
                traceId = captureTaskId.takeIf { it.isNotBlank() },
            ),
            capturedExecutionLogLines = captured.takeIf { it.isNotEmpty() },
            aiProfileBefore = aiProfileBeforeSnapshot,
            aiProfileAfter = aiProfileAfterSnapshot,
        )
        if (isCloudBatch) {
            coordinator.discardCloudMetricsForTask(captureTaskId)
        }
    }

    internal fun buildHistoryRecord(
        taskIdPrefix: String,
        taskType: String,
        durationMs: Long,
        itemCount: Int,
        totalLoadMs: Long,
        encodeStageEvents: List<InferenceStageEvent>,
        encodePhase: SemanticSearchHelper.PreVecPhase,
        completedAtMs: Long = System.currentTimeMillis(),
        backend: String = "端侧",
        modelPipeline: String? = null,
    ): InferenceTaskRecord {
        val pipelineLabel = modelPipeline?.takeIf { it.isNotBlank() } ?: backend.ifBlank { "端侧" }
        return InferenceTaskRecord(
        taskId = "${taskIdPrefix}_$completedAtMs",
        taskType = taskType,
        backend = backend,
        articleTitle = null,
        articleLink = null,
        completedAt = completedAtMs,
        durationMs = durationMs,
        success = true,
        totalTokens = null,
        tokensPerSec = null,
        modelPipeline = pipelineLabel,
        pipelineDescription = "Embedding",
        itemCount = itemCount,
        stageEvents = PreVecStageEvents.buildPreVecRunStageEvents(
            totalDurationMs = durationMs,
            totalLoadMs = totalLoadMs,
            encodeStages = encodeStageEvents,
            itemCount = itemCount,
            encodePhase = encodePhase,
        ),
    )
    }
}
