package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUsageDurationPolicyTest {

    @Test
    fun countsWhenAnyAllowedState() {
        assertTrue(shouldCountUsage(foreground = true, podcastAudible = false, inferenceRunning = false, preVecRunning = false))
        assertTrue(shouldCountUsage(foreground = false, podcastAudible = true, inferenceRunning = false, preVecRunning = false))
        assertTrue(shouldCountUsage(foreground = false, podcastAudible = false, inferenceRunning = true, preVecRunning = false))
        assertTrue(shouldCountUsage(foreground = false, podcastAudible = false, inferenceRunning = false, preVecRunning = true))
    }

    @Test
    fun doesNotCountWhenIdle() {
        assertFalse(shouldCountUsage(foreground = false, podcastAudible = false, inferenceRunning = false, preVecRunning = false))
    }

    @Test
    fun overlappingStatesStillCountOnce() {
        assertTrue(shouldCountUsage(foreground = true, podcastAudible = true, inferenceRunning = true, preVecRunning = true))
    }
}
