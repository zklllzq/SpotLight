package com.xmankevin.lightspot.core.ui

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 进程级资源压力视图：热节流、低内存与 UI 保护窗合成 [ResourcePressureState]，端侧驻留 / 后台预热据此让路。 */
class ResourcePressureCoordinator(private val uiPerformance: UiPerformanceCoordinator) {

    private val _state = MutableStateFlow(ResourcePressureState())
    val state: StateFlow<ResourcePressureState> = _state.asStateFlow()

    fun setUiPerformanceProtected(protected: Boolean): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ResourcePressureCoordinator.setUiPerformanceProtected") {
        uiPerformance.setProtected(protected)
        _state.update { it.copy(uiPerformanceProtected = uiPerformance.isProtected) }
    }

    fun setThermalThrottled(throttled: Boolean) {
        _state.update { it.copy(thermalThrottled = throttled, uiPerformanceProtected = uiPerformance.isProtected) }
    }

    fun setLowMemoryPressure(active: Boolean) {
        _state.update { it.copy(lowMemory = active, uiPerformanceProtected = uiPerformance.isProtected) }
    }
}
