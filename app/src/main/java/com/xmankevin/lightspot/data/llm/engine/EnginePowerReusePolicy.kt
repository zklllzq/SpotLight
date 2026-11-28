package com.xmankevin.lightspot.data.llm.engine
/**
 * MNN 3.6 运行时：已加载引擎在仅 power 标签变化时的复用策略（避免无谓 reload）。
 *
 * `high` / `normal` 均属用户可见 decode 档，复用已 warm 的 session；`low`（收件箱批量）须 reload。
 */
object EnginePowerReusePolicy {

    private val userFacingDecodeModes = setOf("high", "normal")

    fun isEquivalentForLoadedReuse(loadedPowerMode: String, requestedPowerMode: String): Boolean {
        if (loadedPowerMode == requestedPowerMode) return true
        return loadedPowerMode in userFacingDecodeModes && requestedPowerMode in userFacingDecodeModes
    }
}
