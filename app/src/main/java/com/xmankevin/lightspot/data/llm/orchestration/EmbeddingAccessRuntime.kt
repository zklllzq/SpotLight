package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
internal object EmbeddingAccessGraph {
    @Volatile
    var runtime: EmbeddingAccessRuntime? = null

    fun require(): EmbeddingAccessRuntime =
        checkNotNull(runtime) { "EmbeddingAccessGraph 尚未装配" }
}

class EmbeddingAccessRuntime(
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val vectorStore: VectorStore,
    val onDeviceEmbedding: OnDeviceEmbedding,
    private val onDeviceModelResidencyControllerProvider: () -> OnDeviceModelResidencyController,
    val resourcePressureState: StateFlow<ResourcePressureState>,
) {
    val onDeviceModelResidencyController get() = onDeviceModelResidencyControllerProvider()
}
