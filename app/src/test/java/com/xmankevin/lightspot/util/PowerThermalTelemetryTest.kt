package com.xmankevin.lightspot.util

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
@RunWith(RobolectricTestRunner::class)
class PowerThermalTelemetryTest {

    @Before
    fun setUp() {
        PowerThermalTelemetry.init(ApplicationProvider.getApplicationContext())
        PowerThermalTelemetry.resetForTest()
        ShadowLog.reset()
    }

    private fun logs() = ShadowLog.getLogsForTag(PowerThermalTelemetry.TAG)
        .filter { it.type == Log.INFO }

    @Test
    fun updateResidency_emitsEventWithResidencyField() {
        PowerThermalTelemetry.updateResidency("skip")
        assertTrue(logs().any { it.msg.contains("evt=residency") && it.msg.contains("residency=skip") })
    }

    @Test
    fun updatePrevecMode_emitsEventWithPrevecModeField() {
        PowerThermalTelemetry.updatePrevecMode("RUNNING_CONCESSION")
        assertTrue(logs().any { it.msg.contains("evt=prevecMode") && it.msg.contains("prevecMode=RUNNING_CONCESSION") })
    }

    @Test
    fun updateSustainedBoost_emitsEventWithSustainedBoostField() {
        PowerThermalTelemetry.updateSustainedBoost(true)
        assertTrue(logs().any { it.msg.contains("evt=sustainedBoost") && it.msg.contains("sustainedBoost=true") })
    }

    @Test
    fun updateHdrGlowMounted_emitsEventWithHdrGlowField() {
        PowerThermalTelemetry.updateHdrGlowMounted(true)
        assertTrue(logs().any { it.msg.contains("evt=hdrGlowMounted") && it.msg.contains("hdrGlowMounted=true") })
    }

    @Test
    fun updateLiquidGlass_emitsEventWithLiquidGlassField() {
        PowerThermalTelemetry.updateLiquidGlass(true)
        assertTrue(logs().any { it.msg.contains("evt=liquidGlass") && it.msg.contains("liquidGlass=true") })
    }

    @Test
    fun emitPreloadSkip_emitsEventWithReason() {
        PowerThermalTelemetry.emitPreloadSkip("interval")
        assertTrue(logs().any { it.msg.contains("evt=preloadSkip") && it.msg.contains("reason=interval") })
    }

    @Test
    fun updateResidency_sameValue_doesNotEmitDuplicate() {
        PowerThermalTelemetry.updateResidency("skip")
        ShadowLog.reset()
        PowerThermalTelemetry.updateResidency("skip")
        assertTrue(logs().none { it.msg.contains("evt=residency") })
    }
}
