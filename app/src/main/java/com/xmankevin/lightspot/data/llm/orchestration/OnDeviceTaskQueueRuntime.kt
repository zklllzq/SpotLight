package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
class OnDeviceTaskQueueRuntime(
    val isInferenceTaskCoordinatorInitialized: () -> Boolean,
    val syncPreVectorizationLaneStatusesForCurrentUi: () -> Unit,
    val isOnDeviceModelResidencyControllerInitialized: () -> Boolean,
    private val onDeviceModelResidencyControllerProvider: () -> OnDeviceModelResidencyController,
    val releaseInferenceServiceIfIdle: () -> Unit,
) {
    val onDeviceModelResidencyController get() = onDeviceModelResidencyControllerProvider()
}
