package com.xmankevin.lightspot.data.prefs

/**
 * 端侧后端行 / 预向量化后端行是否展示。
 * 探测未完成或仅 CPU 机型（!OpenCL）整行隐藏，避免先闪 OpenCL。
 */
object OnDeviceBackendRowVisibility {
    fun shouldShowBackendRows(probeKnown: Boolean, openClSupported: Boolean): Boolean =
        probeKnown && openClSupported

    fun shouldPersistCpu(probeKnown: Boolean, openClSupported: Boolean): Boolean =
        probeKnown && !openClSupported
}
