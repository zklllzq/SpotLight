package com.xmankevin.lightspot.data.llm.residency
/**
 * 模型驻留是否对 **CPU** 生效的纯判定（D10 单一语义源 · 口径 A）。
 *
 * 跟 **实际已加载的 Main backend**，不跟多文摘要强制档：
 * - 已加载且为 CPU → 可跳过空闲卸载（常驻）
 * - 已加载且为 OpenCL/GPU → 不常驻、禁预载
 * - 未加载 → 不「跳过卸载」；但允许 force-CPU 预热
 */
object ModelResidencyEligibility {

    fun isCpuBackendLabel(backend: String): Boolean {
        val b = backend.lowercase()
        if (b.isBlank()) return false
        if (b.contains("opencl")) return false
        return b.contains("cpu")
    }

    fun isOpenClOrGpuBackendLabel(backend: String): Boolean {
        val b = backend.lowercase()
        if (b.isBlank()) return false
        return b.contains("opencl") ||
            (b.contains("gpu") && !b.contains("cpu"))
    }

    /**
     * 常驻（跳过空闲卸载）eligible：必须已加载且实际为 CPU。
     */
    fun isCpuResidencyEligible(
        loaded: Boolean,
        backend: String,
    ): Boolean = loaded && isCpuBackendLabel(backend)

    /**
     * 预载门控：当前不是 OpenCL/GPU 占用时，才允许 force-CPU 预热。
     * 未加载或已是 CPU → 允许；OpenCL 已加载 → 禁止。
     */
    fun shouldPreloadForceCpu(
        loaded: Boolean,
        backend: String,
    ): Boolean = !(loaded && isOpenClOrGpuBackendLabel(backend))

    /** 开关开 + 无压力 + CPU eligible → 与 [OnDeviceModelResidencyController.shouldSkipSummaryIdleUnload] 同源。 */
    fun isCpuResidencyEffective(
        residencyEnabled: Boolean,
        anyPressure: Boolean,
        cpuEligible: Boolean,
    ): Boolean = residencyEnabled && !anyPressure && cpuEligible
}
