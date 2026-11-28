package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLegacyForcedLevelV14305Test {
    @Test
    fun maps_l1_l2_l3_to_tier1_npu() {
        assertEquals(1, mapLegacyForcedLevelToTierV14305(1))
        assertEquals(1, mapLegacyForcedLevelToTierV14305(2))
        assertEquals(1, mapLegacyForcedLevelToTierV14305(3))
    }

    @Test
    fun maps_l4_l5_to_gpu_cpu() {
        assertEquals(2, mapLegacyForcedLevelToTierV14305(4))
        assertEquals(3, mapLegacyForcedLevelToTierV14305(5))
    }

    @Test
    fun auto_stays_0() {
        assertEquals(0, mapLegacyForcedLevelToTierV14305(0))
    }

    @Test
    fun unknown_falls_to_auto() {
        assertEquals(0, mapLegacyForcedLevelToTierV14305(99))
    }
}
