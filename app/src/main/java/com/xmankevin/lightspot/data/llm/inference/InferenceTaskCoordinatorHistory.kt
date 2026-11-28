package com.xmankevin.lightspot.data.llm.inference
import android.util.Log
import com.xmankevin.lightspot.util.power.formatOnDeviceStagePowerDetail
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.WorkTerminalSnapshot
import com.xmankevin.lightspot.data.llm.defaultForegroundHistoryMode
import com.xmankevin.lightspot.data.llm.pipelineLabelFromEmbeddingBackend
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
internal fun InferenceTaskCoordinator.captureWorkTerminalSnapshot(taskId: String) {
    val task = (stateManager.currentQueueState().runningTasks + stateManager.currentQueueState().queuedTasks)
        .firstOrNull { it.taskId == taskId } ?: return
    workTerminalSnapshotByTaskId[taskId] = WorkTerminalSnapshot(
        taskId = task.taskId,
        taskType = task.taskType,
        backend = task.backend,
        articleTitle = task.articleTitle,
        articleLink = task.articleLink,
        modelPipeline = task.modelPipeline,
        pipelineDescription = task.pipelineDescription,
    )
    foregroundHistoryModeByTaskId.putIfAbsent(
        taskId,
        defaultForegroundHistoryMode(task.taskType),
    )
}

    internal fun InferenceTaskCoordinator.writePerItemForegroundHistory(
        snapshot: WorkTerminalSnapshot,
        durationMs: Long,
        success: Boolean,
        partialSuccess: Boolean,
        searchResultLinks: List<String>?,
        failureReason: String? = null,
    ) {
        if (!historyRecorder.hasHistoryStore) return
        val (runMode, pipelineDesc) = taskPipelineMap.remove(snapshot.taskId)
            ?: (snapshot.modelPipeline to snapshot.pipelineDescription)
        val modelPipeline = if (snapshot.backend == "云端+端侧") {
            snapshot.modelPipeline ?: runMode
        } else {
            runMode ?: snapshot.modelPipeline
        }
        val pipelineDescription = pipelineDesc ?: snapshot.pipelineDescription
        val isOpenClCompile = OpenClChunkCompileMetrics.isTask(snapshot.taskType)
        val contextJson = if (isOpenClCompile) {
            mnnContextJsonByTaskId.remove(snapshot.taskId)
            null
        } else {
            resolveMnnContextJson(snapshot.taskId, snapshot.backend)
        }
        InferencePerfLogger.logSample(
            snapshot.taskId,
            snapshot.taskType,
            snapshot.backend,
            durationMs,
            contextJson,
        )
        val mnnMetrics = InferenceTaskCoordinator.parseMnnContextMetrics(contextJson)
        val finalStageEvents = buildStageEventsForCompletedTask(
            taskId = snapshot.taskId,
            mnnMetrics = mnnMetrics,
            taskType = snapshot.taskType,
            modelPipeline = modelPipeline,
        )
        val cloudMetrics = if (snapshot.backend.contains("云端")) {
            cloudMetricsLedger.take(snapshot.taskId)
        } else {
            null
        }
        val derivedCloudTiming = InferenceStageEventMerge.deriveCloudMetricsFromStageEvents(finalStageEvents)
        val (totalTokens, tokensPerSec) = InferenceTaskCoordinator.resolveTokenMetricsForHistory(
            backend = snapshot.backend,
            mnnMetrics = mnnMetrics,
            cloudTotalTokens = cloudMetrics?.totalTokens,
            cloudTokensPerSec = cloudMetrics?.tokensPerSec,
            durationMs = durationMs,
        )
        val aiSearchLinks = searchResultLinks
            ?: if (snapshot.taskType == "AI 搜索") searchResultLinksByTaskId.remove(snapshot.taskId) else null
        val (podcastType, podcastStyle) = podcastInfoByTaskId.remove(snapshot.taskId) ?: (null to null)
        val capturedLogs = if (isOpenClCompile) {
            InferenceTaskExecutionLogCapture.discard(snapshot.taskId)
            emptyList()
        } else {
            // 完成点向执行日志追加热控摘要（与快照同口径）
            val cap = runCatching { com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe.current() }.getOrNull()
            InferenceTaskExecutionLogCapture.append(
                snapshot.taskId,
                android.util.Log.INFO,
                "InferenceThermal",
                "taskDone tier=${runCatching { InferenceThermalGovernor.currentTier() }.getOrNull()} " +
                    "bodyTempC=${runCatching { com.xmankevin.lightspot.util.power.PowerThermalTelemetry.currentBodyTempC() }.getOrNull() ?: "na"} " +
                    "cpuCap=${cap?.let { "%.1f%%".format(it.worstRatio * 100.0) } ?: "na"} " +
                    "thermalStatus=${runCatching { com.xmankevin.lightspot.util.power.PowerThermalTelemetry.currentThermalStatus() }.getOrDefault(-1)}",
            )
            InferenceTaskExecutionLogCapture.takeSnapshot(snapshot.taskId)
        }
        val historyTokens = if (isOpenClCompile) null else totalTokens
        val historyTokensPerSec = if (isOpenClCompile) null else tokensPerSec?.takeIf { it.isFinite() }
        scope.launch {
            historyRecorder.addRecord(
                InferenceTaskRecord(
                    taskId = snapshot.taskId,
                    taskType = snapshot.taskType,
                    backend = snapshot.backend,
                    articleTitle = snapshot.articleTitle,
                    articleLink = snapshot.articleLink,
                    completedAt = System.currentTimeMillis(),
                    durationMs = durationMs,
                    success = success,
                    totalTokens = historyTokens,
                    tokensPerSec = historyTokensPerSec,
                    modelPipeline = modelPipeline,
                    pipelineDescription = pipelineDescription,
                    searchResultLinks = aiSearchLinks,
                    podcastType = podcastType,
                    podcastStyle = podcastStyle,
                    partialSuccess = partialSuccess,
                    stageEvents = finalStageEvents,
                    prefillUs = if (isOpenClCompile) null else mnnMetrics.prefillUs,
                    decodeUs = if (isOpenClCompile) null else mnnMetrics.decodeUs,
                    sampleUs = if (isOpenClCompile) null else mnnMetrics.sampleUs,
                    promptLen = if (isOpenClCompile) null else mnnMetrics.promptLen,
                    genSeqLen = if (isOpenClCompile) null else mnnMetrics.genSeqLen,
                    hardwareBackend = if (isOpenClCompile) {
                        modelPipeline
                    } else {
                        mnnMetrics.hardwareBackend ?: modelPipeline
                    },
                    httpStatus = cloudMetrics?.httpStatus,
                    firstTokenMs = cloudMetrics?.firstTokenMs ?: derivedCloudTiming.first,
                    streamMs = cloudMetrics?.streamMs ?: derivedCloudTiming.second,
                    apiEndpoint = cloudMetrics?.apiEndpoint,
                    traceId = snapshot.taskId.takeIf { it.isNotBlank() },
                    failureReason = failureReason?.takeIf { !success },
                ),
                capturedExecutionLogLines = capturedLogs,
            )
        }
    }

    internal fun InferenceTaskCoordinator.resolveEnabledDependencyChain(chain: List<InferenceTaskState>): List<InferenceTaskState> {
        if (chain.isEmpty()) return chain
        val disabledChecker = capabilityDisabledChecker ?: return chain
        val filtered = ForegroundTaskCapabilityGate.filterEnabledChainTasks(chain, disabledChecker)
        if (filtered.isEmpty()) {
            Log.i(InferenceTaskCoordinator.TAG, "enqueueDependencyChain: all tasks blocked by disabled capabilities")
            return emptyList()
        }
        if (filtered.size != chain.size) {
            Log.i(
                InferenceTaskCoordinator.TAG,
                "enqueueDependencyChain: filtered ${chain.size - filtered.size} disabled-capability task(s); " +
                    "remaining=${filtered.map { it.taskType }}",
            )
        }
        return ForegroundTaskCapabilityGate.rewireDependencyPredecessors(filtered)
    }

    /** 后端字符串转展示用运行模式标签（用于「云端 · 端侧」第二段）。 */
    internal fun InferenceTaskCoordinator.formatBackendForDisplay(backend: String): String =
        pipelineLabelFromEmbeddingBackend(backend)

    internal fun InferenceTaskCoordinator.buildStageEventsForCompletedTask(
        taskId: String,
        mnnMetrics: MnnContextMetrics,
        taskType: String,
        modelPipeline: String?,
    ): List<InferenceStageEvent>? {
        val recorded = stageRecorder?.drainForTask(taskId).orEmpty()
        if (OpenClChunkCompileMetrics.isTask(taskType)) {
            return recorded.filter { it.durationMs > 0L }.takeIf { it.isNotEmpty() }
        }
        val stagePowerDetail = if (taskType.contains("播客")) {
            runCatching {
                formatOnDeviceStagePowerDetail(
                    InferenceExecutionGraph.runtime?.appContext ?: return@runCatching null,
                    taskType,
                    modelPipeline,
                )
            }.getOrNull()
        } else {
            null
        }
        return mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = mnnMetrics,
            stagePowerDetail = stagePowerDetail,
        )
    }
