package com.xmankevin.lightspot.data.llm.translate
/**
 * 端侧翻译段间让出：始终 yield；过热时再短 delay。
 * 不改 [OnDeviceTaskQueue]、不暂停 SUMMARY、不中途 reload。
 *
 * 中途 [com.xmankevin.lightspot.native.MnnNative.setPowerMode] 只写 load 配置全局量，
 * 已加载 OpenCL 会话不会改功耗，故本策略不做降档。
 */
object TranslateChunkPacing {
    const val THERMAL_YIELD_DELAY_MS = 80L

    fun extraDelayMs(thermalThrottled: Boolean): Long =
        if (thermalThrottled) THERMAL_YIELD_DELAY_MS else 0L
}
