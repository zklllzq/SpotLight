package com.xmankevin.lightspot.data.llm.residency
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice

/**
 * 驻留预热/常驻的**配置侧需求**判定（与实际 backend 口径 A 正交）。
 *
 * 至少有一个「开着」的能力同时满足：
 * - [ModelChoice.ALWAYS_ON_DEVICE]
 * - 强制 CPU，或 AUTO 且设备无 OpenCL（将落 CPU）
 *
 * [AiCapability.PODCAST] 除外：端云协同场景端侧仅为 TTS，不适用 Main CPU 驻留。
 * [ModelChoice.DISABLED] 不算「开着」。
 */
object ResidencyCpuDemandPolicy {

    const val NO_DEMAND_HINT = "当前无 AI 功能需要使用 CPU 运行"

    fun isConfiguredCpuPath(
        forcedLevel: Int,
        openClSupported: Boolean,
    ): Boolean {
        return when (ForcedBackendTier.coerce(forcedLevel)) {
            ForcedBackendTier.CPU -> true
            ForcedBackendTier.AUTO -> !openClSupported
            else -> false
        }
    }

    fun capabilityCountsTowardDemand(capability: AiCapability): Boolean =
        capability != AiCapability.PODCAST

    fun hasCpuOnDeviceDemand(
        choiceByCapability: Map<AiCapability, String>,
        forcedLevelByCapability: Map<AiCapability, Int>,
        openClSupported: Boolean,
    ): Boolean {
        for (cap in AiCapability.entries) {
            if (!capabilityCountsTowardDemand(cap)) continue
            val choice = choiceByCapability[cap] ?: continue
            if (choice == ModelChoice.DISABLED) continue
            if (choice != ModelChoice.ALWAYS_ON_DEVICE) continue
            val fl = forcedLevelByCapability[cap] ?: ForcedBackendTier.AUTO
            if (isConfiguredCpuPath(fl, openClSupported)) return true
        }
        return false
    }
}
