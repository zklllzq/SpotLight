package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 进程级：DeepSeek / 火山账号 / 端侧部署变化时，按 [aiCapabilityReconcileChoice] 纠偏各能力运行方式。
 * 不依赖设置页是否打开。
 */
object AiCapabilityRunModeCoordinator {

    suspend fun reconcileNow(
        deepSeekDataStore: DeepSeekDataStore,
        volcEngineTtsDataStore: VolcEngineTtsDataStore,
        onDeviceLlmManager: OnDeviceLlmManager,
        onDeviceLlmDataStore: OnDeviceLlmDataStore,
    ): Unit = PerfTrace.asyncSection("AiCapabilityRunModeCoordinator.reconcileNow") {
        val availability = snapshotAvailability(
            deepSeekDataStore = deepSeekDataStore,
            volcEngineTtsDataStore = volcEngineTtsDataStore,
            onDeviceLlmManager = onDeviceLlmManager,
        )
        for (capability in AiCapability.entries) {
            val rowId = aiCapabilityReconcileRowId(capability.key)
            val current = onDeviceLlmDataStore.getModelChoiceForCapability(capability)
            val next = aiCapabilityReconcileChoice(rowId, current, availability)
            if (next != current) {
                onDeviceLlmDataStore.setModelChoiceForCapability(capability, next)
            }
        }
    }

    /** [ioDispatcher]：判定端侧部署要读模型文件，不得落在进程作用域的主线程上。 */
    fun startObserving(
        scope: CoroutineScope,
        ioDispatcher: CoroutineDispatcher,
        deepSeekDataStore: DeepSeekDataStore,
        volcEngineTtsDataStore: VolcEngineTtsDataStore,
        onDeviceLlmManager: OnDeviceLlmManager,
        onDeviceLlmDataStore: OnDeviceLlmDataStore,
    ) {
        scope.launch(ioDispatcher) {
            val deepSeekReady = deepSeekDataStore.apiKey
                .map { it.isNotBlank() }
                .distinctUntilChanged()
            val volcReady = combine(
                volcEngineTtsDataStore.apiKey,
                volcEngineTtsDataStore.appId,
                volcEngineTtsDataStore.accessKey,
                volcEngineTtsDataStore.instanceId,
            ) { key, appId, accessKey, instanceId ->
                VolcEngineTtsDataStore.SavedAccount(key, appId, accessKey, instanceId).isComplete
            }.distinctUntilChanged()
            val deployTick = combine(
                onDeviceLlmDataStore.deployProgress(ModelSlot.SUMMARY),
                onDeviceLlmDataStore.deployProgress(ModelSlot.EMBED),
                onDeviceLlmDataStore.deployProgressForMainLite(ModelSlot.SUMMARY),
            ) { summaryProgress, embedProgress, mainLiteProgress ->
                Triple(summaryProgress, embedProgress, mainLiteProgress)
            }.distinctUntilChanged()
            combine(deepSeekReady, volcReady, deployTick) { _, _, _ -> }
                .collect {
                    reconcileNow(
                        deepSeekDataStore = deepSeekDataStore,
                        volcEngineTtsDataStore = volcEngineTtsDataStore,
                        onDeviceLlmManager = onDeviceLlmManager,
                        onDeviceLlmDataStore = onDeviceLlmDataStore,
                    )
                }
        }
    }

    private suspend fun snapshotAvailability(
        deepSeekDataStore: DeepSeekDataStore,
        volcEngineTtsDataStore: VolcEngineTtsDataStore,
        onDeviceLlmManager: OnDeviceLlmManager,
    ): AiCapabilityRunAvailability {
        return AiCapabilityRunAvailability(
            deepSeekReady = deepSeekDataStore.getEffectiveApiKey().isNotBlank(),
            volcReady = volcEngineTtsDataStore.getAccount().isComplete,
            mainReady = onDeviceLlmManager.isModelDeployed(ModelSlot.SUMMARY) ||
                onDeviceLlmManager.isMainLiteDeployed(ModelSlot.SUMMARY),
            embedReady = onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED),
        )
    }
}
