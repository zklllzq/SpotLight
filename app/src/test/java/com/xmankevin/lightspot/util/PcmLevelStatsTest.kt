package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.audio.computePcmLevelStats
class PcmLevelStatsTest {

    @Test
    fun computePcmLevelStats_silence_lowRms() {
        val pcm = ByteArray(2000) // zeros
        val s = computePcmLevelStats(pcm)!!
        assertEquals(1000, s.frames)
        assertEquals(0, s.maxAbs)
        assertEquals(0.0, s.rms, 1e-9)
    }

    @Test
    fun computePcmLevelStats_fullScale_saneCrest() {
        fun le16(v: Int): ByteArray {
            val s = v.coerceIn(-32768, 32767).toShort()
            val u = s.toInt() and 0xFFFF
            return byteArrayOf((u and 0xFF).toByte(), ((u shr 8) and 0xFF).toByte())
        }
        val pcm = le16(30000) + le16(-30000)
        val s = computePcmLevelStats(pcm)!!
        assertEquals(2, s.frames)
        assertTrue(s.maxAbs >= 30000)
        assertTrue(s.rms > 0.5)
        assertTrue(s.crestApprox < 30.0)
    }
}
