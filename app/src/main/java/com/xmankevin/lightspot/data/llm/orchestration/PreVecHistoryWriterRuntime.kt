package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
internal object PreVecHistoryWriterGraph {
    @Volatile
    var runtime: PreVecHistoryWriterRuntime? = null

    fun require(): PreVecHistoryWriterRuntime =
        checkNotNull(runtime) { "PreVecHistoryWriterGraph 尚未装配" }
}

class PreVecHistoryWriterRuntime(
    val backgroundPreVectorizationState: StateFlow<BackgroundPreVectorizationState>,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    val llmTaskRouter: LlmTaskRouter,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val updateBackgroundPreVectorizationState: ((BackgroundPreVectorizationState) -> BackgroundPreVectorizationState) -> Unit,
)
