package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.util.perf.PerfTrace
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 进程级：DeepSeek / 火山账号 / 端侧部署「从有变无」时，按 [CapabilityAvailabilityPolicy] 强制 DISABLED。
 * 不依赖设置页是否打开；首帧只记快照不写（mem-143）。
 */
object AiCapabilityRunModeCoordinator {

    private val previousSnapshot = AtomicReference<CapabilityAvailabilityPolicy.Snapshot?>(null)

    suspend fun reconcileNow(
        deepSeekDataStore: DeepSeekDataStore,
        volcEngineTtsDataStore: VolcEngineTtsDataStore,
        onDeviceLlmManager: OnDeviceLlmManager,
        onDeviceLlmDataStore: OnDeviceLlmDataStore,
    ): Unit = PerfTrace.asyncSection("AiCapabilityRunModeCoordinator.reconcileNow") {
        val current = snapshotPolicy(
            deepSeekDataStore = deepSeekDataStore,
            volcEngineTtsDataStore = volcEngineTtsDataStore,
            onDeviceLlmManager = onDeviceLlmManager,
        )
        val previous = previousSnapshot.get()
        if (previous == null) {
            previousSnapshot.set(current)
            return@asyncSection
        }
        val choices = AiCapability.entries.associate { cap ->
            cap.key to onDeviceLlmDataStore.getModelChoiceForCapability(cap)
        }
        val toDisable = CapabilityAvailabilityPolicy.capabilitiesToForceDisable(
            previous = previous,
            current = current,
            currentChoiceByCapabilityKey = choices,
        )
        for (key in toDisable) {
            val cap = AiCapability.fromKey(key) ?: continue
            onDeviceLlmDataStore.setModelChoiceForCapability(cap, ModelChoice.DISABLED)
        }
        previousSnapshot.set(current)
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

    private suspend fun snapshotPolicy(
        deepSeekDataStore: DeepSeekDataStore,
        volcEngineTtsDataStore: VolcEngineTtsDataStore,
        onDeviceLlmManager: OnDeviceLlmManager,
    ): CapabilityAvailabilityPolicy.Snapshot =
        CapabilityAvailabilityPolicy.Snapshot(
            deepSeekKeyPresent = deepSeekDataStore.getEffectiveApiKey().isNotBlank(),
            volcReady = volcEngineTtsDataStore.getAccount().isComplete,
            mainDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.SUMMARY) ||
                onDeviceLlmManager.isMainLiteDeployed(ModelSlot.SUMMARY),
            embedDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED),
        )
}
