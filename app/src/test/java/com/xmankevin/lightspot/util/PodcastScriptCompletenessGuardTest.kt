package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastScriptCompletenessGuardTest {

    @Test
    fun `hasProbableNaturalEnding detects Chinese period`() {
        assertTrue(PodcastScriptCompletenessGuard.hasProbableNaturalEnding("大家好谢谢收听。"))
        assertFalse(PodcastScriptCompletenessGuard.hasProbableNaturalEnding("大家好谢谢收听"))
    }

    @Test
    fun `softTrim returns original when under limit`() {
        assertEquals("短", PodcastScriptCompletenessGuard.softTrimToMaxChars("短", maxChars = 10))
    }
}
