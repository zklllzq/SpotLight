package com.xmankevin.lightspot.ui.unified.hdr

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** D19：无邻居、无运动时邻域必须是同一 `null` 引用，不得构造新对象。 */
class GlowNeighborhoodAllocationTest {

    @Test
    fun idlePressAllocatesNoNeighborhoodObject() {
        val a = glowNeighborhoodOrNull(
            motionDirX = 0f,
            motionDirY = 0f,
            motionStrength = 0f,
        )
        val b = glowNeighborhoodOrNull(
            motionDirX = 0f,
            motionDirY = 0f,
            motionStrength = 0f,
        )
        assertNull(a)
        assertNull(b)
        assertSame(a, b)
    }
}
