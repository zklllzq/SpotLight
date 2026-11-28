package com.xmankevin.lightspot.data.insight.topic
import android.util.Log
import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessGraph
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages

/**
 * 有主题 Embedding 选材的 preload 与推理卡 stage 记录，供多文摘要与话题播客共用。
 * 加载与编码均经 [LlmTaskRouter.ensureEmbeddingReadyForTopicSelection]，严格跟随设置页「向量化后端」。
 */
object TopicSourceSelectionSupport {

    private const val TAG = "TopicSourceSelection"

    /**
     * 按向量化后端设置预载 Embedding，并写入加载耗时 stage（若本次发生 load）。
     * 须在 [com.xmankevin.lightspot.data.llm.withInferenceContext] 内调用，避免与已入队的同 taskId 端侧任务在 [EmbeddingNpuGate] 上自阻塞；
     * InferenceContext 仅影响并发门禁，不改变 [com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy] 解析结果。
     */
    suspend fun prepareEmbeddingSelection(
        llmTaskRouter: LlmTaskRouter,
        matchTokensNonEmpty: List<String>,
        taskId: String? = null,
        coordinator: InferenceTaskCoordinator? = null,
    ): Boolean {
        if (matchTokensNonEmpty.isEmpty()) return false
        val rt = EmbeddingAccessGraph.require()
        val vectorStore = rt.vectorStore
        if (!vectorStore.isAvailable() || vectorStore.getDimension() <= 0) return false
        val configuredMode = rt.onDeviceLlmDataStore.getEmbeddingBackendMode()
        val wasLoaded = rt.onDeviceEmbedding.isLoaded()
        val loadStartedAt = System.currentTimeMillis()
        val loaded = llmTaskRouter.ensureEmbeddingReadyForTopicSelection()
        val readyForKnn = loaded &&
            TopicSourceMatcher.canUseEmbeddingKnn(vectorStore, rt.onDeviceEmbedding) &&
            llmTaskRouter.isEmbeddingLoadedForConfiguredBackend(configuredMode)
        Log.i(
            TAG,
            "prepareEmbeddingSelection: mode=$configuredMode wasLoaded=$wasLoaded loaded=$loaded " +
                "readyForKnn=$readyForKnn backend=${rt.onDeviceEmbedding.loadedBackendLabel()} " +
                "loadMs=${System.currentTimeMillis() - loadStartedAt}",
        )
        if (loaded && !wasLoaded && !taskId.isNullOrBlank() && coordinator != null) {
            coordinator.recordStage(
                taskId = taskId,
                stageId = SummaryInferenceStages.STAGE_EMBED_LOAD,
                label = SummaryInferenceStages.LABEL_EMBED_LOAD,
                durationMs = (System.currentTimeMillis() - loadStartedAt).coerceAtLeast(1L),
                detail = SummaryInferenceStages.embeddingSelectionStageDetail(
                    rt.onDeviceEmbedding.loadedBackendLabel(),
                    configuredMode,
                ),
            )
        }
        return readyForKnn
    }

    suspend fun <T> runTopicSelectionStages(
        taskId: String,
        useEmbeddingKnn: Boolean,
        coordinator: InferenceTaskCoordinator,
        block: suspend (stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)?) -> T,
    ): T {
        val rt = EmbeddingAccessGraph.require()
        val configuredMode = rt.onDeviceLlmDataStore.getEmbeddingBackendMode()
        fun embeddingStageDetailNow(): String? =
            SummaryInferenceStages.embeddingSelectionStageDetail(
                rt.onDeviceEmbedding.loadedBackendLabel(),
                configuredMode,
            )

        val stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)? =
            if (useEmbeddingKnn) {
                { stageId, label, durationMs ->
                    coordinator.recordStage(
                        taskId = taskId,
                        stageId = stageId,
                        label = label,
                        durationMs = durationMs,
                        detail = embeddingStageDetailNow(),
                    )
                }
            } else {
                null
            }
        val startedAt = System.currentTimeMillis()
        try {
            return block(stageRecorder)
        } finally {
            if (!useEmbeddingKnn) {
                coordinator.recordStage(
                    taskId = taskId,
                    stageId = SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                    label = SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                    durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
                )
            }
            coordinator.awaitMinSourceSelectionPhaseElapsed(taskId)
        }
    }
}
