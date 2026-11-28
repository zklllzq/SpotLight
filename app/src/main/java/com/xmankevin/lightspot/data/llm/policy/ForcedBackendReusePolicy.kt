package com.xmankevin.lightspot.data.llm.policy
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier

/**
 * 强制档位下已加载引擎是否可复用。
 * 非 AUTO 时必须 backend 与 forced 一致；仅比对 lastLoadedForcedLevel 会误复用 OpenCL 等旧 backend。
 */
object ForcedBackendReusePolicy {
    fun mayReuseLoadedEngine(
        forcedLevel: Int,
        loadedBackend: String?,
        lastLoadedForcedLevel: Int,
    ): Boolean {
        if (forcedLevel == ForcedBackendTier.AUTO) return true
        if (loadedBackend.isNullOrBlank()) return false
        return ForcedBackendTier.loadedBackendMatchesTier(forcedLevel, loadedBackend)
    }
}
