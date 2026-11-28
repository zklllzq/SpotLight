package com.xmankevin.lightspot.data.llm.engine
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
/**
 * UI / 设置页订这个，不 import [LlmTaskRouter]。
 * 路由问 [com.xmankevin.lightspot.data.llm.AiCapabilityRunners]；这里只暴露设置与引擎原语。
 */
class LlmEngineOperations(private val router: LlmTaskRouter) {
    suspend fun ensureEmbeddingLoaded() = router.ensureEmbeddingLoaded()

    suspend fun getBalance(apiKey: String) = router.getBalance(apiKey)

    suspend fun validateSlotLoad(slot: ModelSlot): Boolean = router.validateSlotLoad(slot)

    suspend fun validateDraftLoad(slot: ModelSlot): Boolean = router.validateDraftLoad(slot)

    fun clearMmapCacheForSlot(slot: ModelSlot, isMainLitePath: Boolean? = null): Boolean =
        router.clearMmapCacheForSlot(slot, isMainLitePath)

    fun clearAllMmapCache(): Boolean = router.clearAllMmapCache()

    suspend fun openClSerialChunkWarmupForImport(
        modelPath: String,
        isMainLite: Boolean,
    ): String = router.openClSerialChunkWarmupForImport(modelPath, isMainLite)

    suspend fun debugOpenClSerialChunkWarmup(): String = router.debugOpenClSerialChunkWarmup()

    suspend fun retryOpenClChunkWarmup(isMainLite: Boolean): String =
        router.retryOpenClChunkWarmup(isMainLite)

    fun unloadEmbeddingIfBackendMismatch(configuredMode: String) =
        router.unloadEmbeddingIfBackendMismatch(configuredMode)

    suspend fun resolveCloudPipelineLabelForCapability(capability: AiCapability): String =
        router.resolveCloudPipelineLabelForCapability(capability)

    fun cancelCloudTask(taskId: String) = router.cancelCloudTask(taskId)

    fun isCapabilityDisabledNow(capability: AiCapability): Boolean =
        router.isCapabilityDisabledNow(capability)

    suspend fun isCapabilityDisabled(capability: AiCapability): Boolean =
        router.isCapabilityDisabled(capability)

    suspend fun willUseOnDeviceForCapability(capability: AiCapability): Boolean =
        router.willUseOnDeviceForCapability(capability)

    suspend fun willUseOnDeviceForTopicClassify(): Boolean =
        router.willUseOnDeviceForTopicClassify()

    suspend fun snapshotInferenceTaskDisplayLabelsForCapability(
        capability: AiCapability,
    ) = router.snapshotInferenceTaskDisplayLabelsForCapability(capability)
}
