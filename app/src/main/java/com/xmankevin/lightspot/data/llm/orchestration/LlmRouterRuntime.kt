package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
/** Router 对宿主（预向量化 / 保活 / UI 门控）的回调与只读状态；是真实协作者，调用方直接 `runtime.flags.xxx`。 */
data class LlmRouterFlags(
    val syncPreVectorizationBackgroundKeepAlive: () -> Unit,
    val setMainLlmModelLoadActive: (Boolean) -> Unit,
    val isPreVecSchedulerInitialized: () -> Boolean,
    val isPreVectorizationEncodeActive: () -> Boolean,
    val isPreVectorizationEmbeddingLoadActive: () -> Boolean,
    val isOnDeviceTaskQueueInitialized: () -> Boolean,
    val setPreVectorizationEmbeddingLoadActive: (Boolean) -> Unit,
    val refreshPreVectorizationNotificationIfKeepAlive: () -> Unit,
    val setLlmSettingsModelLoadInProgress: (Boolean) -> Unit,
    val uiPerformanceProtected: StateFlow<Boolean>,
    val llmSettingsModelLoadInProgress: StateFlow<Boolean>,
    val resourcePressureState: StateFlow<ResourcePressureState>,
)

/**
 * Router 运行时依赖。队列/驻留/预向量化调度器在 Router 之后才装配，必须 lazy。
 */
class LlmRouterRuntime(
    val flags: LlmRouterFlags,
    private val onDeviceTaskQueueProvider: () -> OnDeviceTaskQueue,
    private val preVecSchedulerProvider: () -> PreVecScheduler,
    private val residencyProvider: () -> OnDeviceModelResidencyController,
    val uiPerformanceCoordinator: UiPerformanceCoordinator,
    val deepSeekDataStore: DeepSeekDataStore,
) {
    val onDeviceTaskQueue: OnDeviceTaskQueue get() = onDeviceTaskQueueProvider()
    val preVecScheduler: PreVecScheduler get() = preVecSchedulerProvider()
    val onDeviceModelResidencyController: OnDeviceModelResidencyController get() = residencyProvider()
}
