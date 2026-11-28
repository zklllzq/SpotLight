package com.xmankevin.lightspot.data.llm.aisearch
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
class SemanticSearchRuntime(
    val llmTaskRouter: LlmTaskRouter,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val uiPerformanceProtected: StateFlow<Boolean>,
    val setPreVectorizationEncodeActive: (Boolean) -> Unit,
    val touchPreVectorizationNativeEncodeStarted: () -> Unit,
    val onPreVectorizationItemsEncoded: (SemanticSearchHelper.PreVecPhase, Int) -> Unit,
    val refreshPreVectorizationNotificationIfKeepAlive: () -> Unit,
)
