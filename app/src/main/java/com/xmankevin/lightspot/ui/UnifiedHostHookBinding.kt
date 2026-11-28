package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.ui.unified.UnifiedHostHookStore
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry

fun installUnifiedHostHookStore() {
    UnifiedHostHookStore.debugDiagnostics = BuildConfig.DEBUG
    UnifiedHostHookStore.tabTrace = HomeTabTrace::i
    UnifiedHostHookStore.hdrGlowMounted = PowerThermalTelemetry::updateHdrGlowMounted
}
