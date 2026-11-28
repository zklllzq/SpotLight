package com.xmankevin.lightspot.data.llm.residency
import android.util.Log
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
/**
 * 模型驻留：设置开启、无资源压力、且配置侧存在「始终端侧×CPU」需求时：
 * - **常驻（跳过空闲卸载）**：实际 Main 已加载且为 CPU（口径 A）
 * - **预热**：当前非 OpenCL/GPU 占用时可 force-CPU 预载
 *
 * 释放常驻（主动卸载）：
 * - demand true→false：防抖后确认仍无 demand，且无在途端侧任务再卸
 * - 驻留开关 true→false：确认关闭后，无在途任务再卸（补齐「关开关释放」）
 */
class OnDeviceModelResidencyController(
    private val scope: CoroutineScope,
    private val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    private val resourcePressure: StateFlow<ResourcePressureState>,
    private val runPreloadSummaryForResidency: suspend () -> Unit,
    /** 释放常驻时卸载 SUMMARY（须在 IO）。 */
    private val unloadOnResidencyRelease: suspend (reason: String) -> Unit = {},
    /** 有端侧 SUMMARY 队列任务（排队/运行）时勿卸，避免误伤进行中的推理。 */
    private val hasActiveOnDeviceSummaryWork: () -> Boolean = { false },
    private val shouldDeferPreload: () -> Boolean = { false },
    private val isCpuResidencyEligible: () -> Boolean = {
        val (loaded, backend) = MainLlmStatusSnapshot.snapshot()
        ModelResidencyEligibility.isCpuResidencyEligible(loaded, backend)
    },
    private val shouldPreloadForceCpu: () -> Boolean = {
        val (loaded, backend) = MainLlmStatusSnapshot.snapshot()
        ModelResidencyEligibility.shouldPreloadForceCpu(loaded, backend)
    },
    private val mainBackendSnapshot: () -> Pair<Boolean, String> = {
        MainLlmStatusSnapshot.snapshot()
    },
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val preloadSummaryMinIntervalMs: Long = 30_000L,
    /** demand 闪断防抖；能力/后端连拨时常见 &lt;1s 抖动。 */
    private val demandDropDebounceMs: Long = 1_200L,
    /** 等在途任务结束后再卸的最长等待。 */
    private val releaseWaitBusyMaxMs: Long = 120_000L,
    private val releaseBusyPollMs: Long = 500L,
    modelResidencyEnabled: Flow<Boolean>? = null,
    cpuResidencyDemand: Flow<Boolean>? = null,
    private val preloadContext: CoroutineContext = Dispatchers.IO,
    /** collect 默认 Default，避免 Main 抢 JNI；单测注入 EmptyCoroutineContext 跟 TestScope。 */
    private val collectContext: CoroutineContext = Dispatchers.Default,
) {
    private val residencyFlow: Flow<Boolean> =
        modelResidencyEnabled ?: onDeviceLlmDataStore.modelResidencyEnabled

    private val demandFlow: Flow<Boolean> =
        cpuResidencyDemand ?: onDeviceLlmDataStore.cpuResidencyConfigDemand

    companion object {
        private const val TAG = "ModelResidency"
    }

    @Volatile
    private var lastResidencyEnabled: Boolean = false

    @Volatile
    private var lastAnyPressure: Boolean = true

    @Volatile
    private var lastCpuEligible: Boolean = false

    @Volatile
    private var lastWantRetain: Boolean = false

    @Volatile
    private var lastDemand: Boolean = false

    private var lastSummaryPreloadAtMs: Long = Long.MIN_VALUE

    private var pendingReleaseJob: Job? = null

    fun shouldSkipSummaryIdleUnload(): Boolean = isCpuResidencyEffective()

    fun isCpuResidencyEffective(): Boolean {
        if (!lastDemand) {
            lastCpuEligible = false
            return false
        }
        lastCpuEligible = isCpuResidencyEligible()
        return ModelResidencyEligibility.isCpuResidencyEffective(
            residencyEnabled = lastResidencyEnabled,
            anyPressure = lastAnyPressure,
            cpuEligible = lastCpuEligible,
        )
    }

    /**
     * 安排释放卸载。新的释放请求会取消未完成的旧任务。
     * - [reason]=demand_false：先防抖，期间 demand 恢复则取消
     * - [reason]=residency_disabled：开关已关，仍等在途任务结束后再卸
     */
    private fun scheduleResidencyReleaseUnload(reason: String) {
        pendingReleaseJob?.cancel()
        pendingReleaseJob = scope.launch(collectContext) {
            if (reason == "demand_false") {
                delay(demandDropDebounceMs)
                if (!isActive) return@launch
                if (lastDemand) {
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "cancel",
                            "reason" to reason,
                            "detail" to "demand_recovered",
                        ),
                    )
                    return@launch
                }
            } else if (reason == "residency_disabled") {
                // 短让步，避免与开关动画同帧抢 IO；仍检查开关是否又打开
                delay(100L)
                if (!isActive) return@launch
                if (lastResidencyEnabled) {
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "cancel",
                            "reason" to reason,
                            "detail" to "enabled_recovered",
                        ),
                    )
                    return@launch
                }
            }

            val waitStart = clockMillis()
            var emittedWaitBusy = false
            while (hasActiveOnDeviceSummaryWork()) {
                if (!isActive) return@launch
                if (reason == "demand_false" && lastDemand) {
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "cancel",
                            "reason" to reason,
                            "detail" to "demand_recovered_while_busy",
                        ),
                    )
                    return@launch
                }
                if (reason == "residency_disabled" && lastResidencyEnabled) {
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "cancel",
                            "reason" to reason,
                            "detail" to "enabled_recovered_while_busy",
                        ),
                    )
                    return@launch
                }
                if (clockMillis() - waitStart >= releaseWaitBusyMaxMs) {
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "abort",
                            "reason" to reason,
                            "detail" to "busy_timeout",
                        ),
                    )
                    return@launch
                }
                if (!emittedWaitBusy) {
                    emittedWaitBusy = true
                    V14717ResidencyDebugLog.emit(
                        "release_unload",
                        mapOf(
                            "action" to "wait_busy",
                            "reason" to reason,
                        ),
                    )
                }
                delay(releaseBusyPollMs)
            }

            // 最终条件再确认
            if (reason == "demand_false" && lastDemand) return@launch
            if (reason == "residency_disabled" && lastResidencyEnabled) return@launch

            val (loaded, backend) = mainBackendSnapshot()
            if (!loaded) {
                V14717ResidencyDebugLog.emit(
                    "release_unload",
                    mapOf(
                        "action" to "noop",
                        "reason" to reason,
                        "detail" to "already_unloaded",
                    ),
                )
                return@launch
            }

            V14717ResidencyDebugLog.emit(
                "release_unload",
                mapOf(
                    "action" to "unload",
                    "reason" to reason,
                    "actualBackend" to backend,
                ),
            )
            runCatching {
                withContext(preloadContext) { unloadOnResidencyRelease(reason) }
            }.onFailure { e ->
                Log.w(TAG, "unloadOnResidencyRelease failed reason=$reason", e)
            }
        }
    }

    fun start() {
        // 禁止跑在 Main：collect 内读快照 / 触发预载卸载，避免与 g_llm_mutex 死锁卡返回手势
        scope.launch(collectContext) {
            var lastWantPreload = false
            combine(
                residencyFlow,
                resourcePressure,
                demandFlow,
            ) { residency, pressure, demand ->
                Triple(residency, pressure, demand)
            }.collect { (residency, pressure, demand) ->
                val prevEnabled = lastResidencyEnabled
                val prevPressure = lastAnyPressure
                val prevEligible = lastCpuEligible
                val prevRetain = lastWantRetain
                val prevDemand = lastDemand
                lastResidencyEnabled = residency
                lastAnyPressure = pressure.anyPressure
                lastDemand = demand
                lastCpuEligible = if (demand) isCpuResidencyEligible() else false
                val wantRetain = demand && ModelResidencyEligibility.isCpuResidencyEffective(
                    residencyEnabled = residency,
                    anyPressure = pressure.anyPressure,
                    cpuEligible = lastCpuEligible,
                )
                lastWantRetain = wantRetain
                val canPreload = demand && shouldPreloadForceCpu()
                val wantPreload = residency && !pressure.anyPressure && canPreload
                val (loaded, backend) = mainBackendSnapshot()
                val inputsChanged =
                    prevRetain != wantRetain ||
                        prevEnabled != residency ||
                        prevPressure != pressure.anyPressure ||
                        prevEligible != lastCpuEligible ||
                        prevDemand != demand
                if (inputsChanged) {
                    V14717ResidencyDebugLog.emit(
                        "decide",
                        mapOf(
                            "enabled" to residency,
                            "demand" to demand,
                            "eligible" to lastCpuEligible,
                            "pressure" to pressure.anyPressure,
                            "effective" to wantRetain,
                            "canPreload" to canPreload,
                            "loaded" to loaded,
                            "actualBackend" to backend,
                            "action" to if (wantRetain) "skip_idle_unload" else "allow_idle_unload",
                        ),
                    )
                }
                if (prevRetain != wantRetain) {
                    com.xmankevin.lightspot.util.power.PowerThermalTelemetry.updateResidency(
                        if (wantRetain) "skip" else "unload",
                    )
                }

                // 关驻留开关 / demand 掉线：主动释放（防抖与避让在途任务见 scheduleResidencyReleaseUnload）
                when {
                    prevEnabled && !residency && loaded ->
                        scheduleResidencyReleaseUnload("residency_disabled")
                    prevDemand && !demand && loaded ->
                        scheduleResidencyReleaseUnload("demand_false")
                    (!prevDemand && demand) || (!prevEnabled && residency) -> {
                        // 条件恢复：取消尚未执行的释放，避免误卸
                        if (pendingReleaseJob?.isActive == true) {
                            pendingReleaseJob?.cancel()
                            pendingReleaseJob = null
                            V14717ResidencyDebugLog.emit(
                                "release_unload",
                                mapOf(
                                    "action" to "cancel",
                                    "reason" to "re_armed",
                                    "detail" to "demand_or_enabled_on",
                                ),
                            )
                        }
                    }
                }

                if (wantPreload && !lastWantPreload) {
                    delay(650L)
                    while (shouldDeferPreload()) {
                        delay(3_000L)
                    }
                    val now = clockMillis()
                    val sinceLastPreloadMs =
                        if (lastSummaryPreloadAtMs == Long.MIN_VALUE) Long.MAX_VALUE else now - lastSummaryPreloadAtMs
                    if (sinceLastPreloadMs < preloadSummaryMinIntervalMs) {
                        com.xmankevin.lightspot.util.power.PowerThermalTelemetry
                            .emitPreloadSkip("interval")
                        V14717ResidencyDebugLog.emit(
                            "preload",
                            mapOf(
                                "action" to "skip",
                                "reason" to "interval",
                                "sinceLastPreloadMs" to sinceLastPreloadMs,
                            ),
                        )
                        lastWantPreload = wantPreload
                        return@collect
                    }
                    V14717ResidencyDebugLog.emit(
                        "preload",
                        mapOf(
                            "action" to "invoke",
                            "reason" to "want_preload_edge",
                            "demand" to demand,
                            "loaded" to mainBackendSnapshot().first,
                            "actualBackend" to mainBackendSnapshot().second,
                        ),
                    )
                    runCatching {
                        withContext(preloadContext) { runPreloadSummaryForResidency() }
                    }
                        .onFailure { e -> Log.w(TAG, "preloadSummaryForResidency failed", e) }
                    lastSummaryPreloadAtMs = now
                    lastCpuEligible = if (lastDemand) isCpuResidencyEligible() else false
                    lastWantRetain = lastDemand && ModelResidencyEligibility.isCpuResidencyEffective(
                        residencyEnabled = lastResidencyEnabled,
                        anyPressure = lastAnyPressure,
                        cpuEligible = lastCpuEligible,
                    )
                }
                lastWantPreload = wantPreload
            }
        }
    }
}
