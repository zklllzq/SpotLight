package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.staticCompositionLocalOf

fun interface UiPerformanceGate {
    fun setProtected(protected: Boolean)
}

/** Activity 提供；弹窗进出保护窗不得直读容器定位器。 */
val LocalUiPerformanceGate = staticCompositionLocalOf<UiPerformanceGate> {
    error("LocalUiPerformanceGate 必须由 Activity 提供")
}

/** Activity 提供设备 HDR capable；unified 不得直读 hdrCapabilitiesRepository。 */
val LocalHdrCapabilities = staticCompositionLocalOf<Boolean> {
    error("LocalHdrCapabilities 必须由 Activity 提供")
}
