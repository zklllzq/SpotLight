package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUsageDurationCoordinatorTest {

    @Test
    fun idleQueueAndPausedPodcast_doNotCount() {
        val coordinator = AppUsageDurationCoordinator()
        val t0 = 1_000_000L
        coordinator.onSignals(
            AppUsageDurationSignals(
                foreground = false,
                podcastAudible = false,
                inferenceRunning = false,
                preVecRunning = false,
            ),
            nowMs = t0,
        )
        coordinator.onSignals(
            AppUsageDurationSignals(
                foreground = false,
                podcastAudible = false,
                inferenceRunning = false,
                preVecRunning = false,
            ),
            nowMs = t0 + 5_000L,
        )
        assertEquals(0L, coordinator.displayedMs())
        assertFalse(
            shouldCountUsage(
                foreground = false,
                podcastAudible = false,
                inferenceRunning = false,
                preVecRunning = false,
            ),
        )
    }

    @Test
    fun overlappingForegroundAndPodcast_countOnce() {
        val coordinator = AppUsageDurationCoordinator()
        val t0 = 2_000_000L
        coordinator.onSignals(
            AppUsageDurationSignals(
                foreground = true,
                podcastAudible = true,
                inferenceRunning = true,
                preVecRunning = true,
            ),
            nowMs = t0,
        )
        coordinator.onSignals(
            AppUsageDurationSignals(
                foreground = true,
                podcastAudible = true,
                inferenceRunning = true,
                preVecRunning = true,
            ),
            nowMs = t0 + 4_000L,
        )
        assertEquals(4_000L, coordinator.displayedMs())
    }

    @Test
    fun leaveCounting_persistsImmediately() {
        val persisted = mutableListOf<Long>()
        val coordinator = AppUsageDurationCoordinator(onPersist = { persisted += it })
        val t0 = 3_000_000L
        coordinator.onSignals(foregroundOnly(), nowMs = t0)
        coordinator.onSignals(foregroundOnly(), nowMs = t0 + 2_000L)
        coordinator.onSignals(idle(), nowMs = t0 + 3_000L)
        assertEquals(listOf(3_000L), persisted)
        assertEquals(3_000L, coordinator.savedMs())
    }

    @Test
    fun persistEveryMinuteWhileCounting() {
        val persisted = mutableListOf<Long>()
        val coordinator = AppUsageDurationCoordinator(onPersist = { persisted += it })
        val t0 = 4_000_000L
        coordinator.onSignals(foregroundOnly(), nowMs = t0)
        coordinator.onSignals(foregroundOnly(), nowMs = t0 + 60_000L)
        assertTrue(persisted.isNotEmpty())
        assertEquals(60_000L, persisted.last())
    }

    @Test
    fun killKeepsOnlyLastSaved() {
        val coordinator = AppUsageDurationCoordinator(savedMs = 10_000L)
        val t0 = 5_000_000L
        coordinator.onSignals(foregroundOnly(), nowMs = t0)
        coordinator.onSignals(foregroundOnly(), nowMs = t0 + 5_000L)
        val restored = AppUsageDurationCoordinator(savedMs = coordinator.savedMs())
        assertEquals(10_000L, restored.displayedMs())
    }

    private fun foregroundOnly() = AppUsageDurationSignals(
        foreground = true,
        podcastAudible = false,
        inferenceRunning = false,
        preVecRunning = false,
    )

    private fun idle() = AppUsageDurationSignals(
        foreground = false,
        podcastAudible = false,
        inferenceRunning = false,
        preVecRunning = false,
    )
}
