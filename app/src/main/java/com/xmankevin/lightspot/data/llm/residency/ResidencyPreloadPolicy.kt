package com.xmankevin.lightspot.data.llm.residency
/**
 * [LlmTaskRouter.preloadSummaryForResidency] 门控纯策略（可单测 · 口径 A）。
 */
object ResidencyPreloadPolicy {

    enum class Decision {
        /** 强制 CPU 加载 Main */
        PRELOAD_FORCE_CPU,
        /** 当前 Main 为 OpenCL/GPU：禁止预载 */
        SKIP_OPENCL_BLOCK,
    }

    fun decide(
        loaded: Boolean,
        backend: String,
    ): Decision {
        return if (ModelResidencyEligibility.shouldPreloadForceCpu(loaded, backend)) {
            Decision.PRELOAD_FORCE_CPU
        } else {
            Decision.SKIP_OPENCL_BLOCK
        }
    }
}
