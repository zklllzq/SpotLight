package com.xmankevin.lightspot.data.llm.orchestration
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecListStructure
internal object InferenceQueueBindingsGraph {
    @Volatile
    var runtime: InferenceQueueBindingsRuntime? = null

    fun require(): InferenceQueueBindingsRuntime =
        checkNotNull(runtime) { "InferenceQueueBindingsGraph 尚未装配" }
}

class InferenceQueueBindingsRuntime(
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val backgroundPreVectorizationListStructure: StateFlow<BackgroundPreVecListStructure>,
    val backgroundPreVectorizationState: StateFlow<BackgroundPreVectorizationState>,
)
