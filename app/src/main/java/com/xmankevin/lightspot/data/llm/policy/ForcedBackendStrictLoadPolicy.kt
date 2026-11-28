package com.xmankevin.lightspot.data.llm.policy
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier

/**
 * 用户显式选择强制档位（非自动，含 Hexagon）时，禁止走 [loadModelAutoFallback] 或多任务间误复用其它 backend。
 * 旧存储值 1 经 [ForcedBackendTier.coerce] 归 CPU，仍按强制 CPU 加载。
 */
object ForcedBackendStrictLoadPolicy {
    /** 非 AUTO：必须走 forced 专用 load 分支，不得因 forceCpuForRetry 等参数绕过。 */
    fun mustUseForcedTierLoad(forcedLevel: Int): Boolean =
        ForcedBackendTier.coerce(forcedLevel) != ForcedBackendTier.AUTO

    /** 解析失败等 CPU 兜底重试：仅 AUTO 或用户已强制 CPU 时允许。 */
    fun allowsCpuParseRetry(forcedLevel: Int): Boolean {
        val f = ForcedBackendTier.coerce(forcedLevel)
        return f == ForcedBackendTier.AUTO || f == ForcedBackendTier.CPU
    }

    /** load 成功后 backend 必须与用户强制档一致。 */
    fun loadedBackendSatisfiesForced(forcedLevel: Int, loadedBackend: String?): Boolean {
        if (!mustUseForcedTierLoad(forcedLevel)) return true
        if (loadedBackend.isNullOrBlank()) return false
        return ForcedBackendTier.loadedBackendMatchesTier(forcedLevel, loadedBackend)
    }

    /** 驻留 Main↔Lite 仅 reset 不 unload：强制档下必须完整 reload 以保证 backend 正确。 */
    fun allowsResidencySkipKotlinUnload(forcedLevel: Int): Boolean =
        !mustUseForcedTierLoad(forcedLevel)
}
