package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticleOpenObservabilityTest {

    @Test
    fun snapshotHitRate_computedFromOutcomes() {
        ArticleOpenObservability.resetForTest()

        ArticleOpenObservability.recordSnapshotOutcome(ArticleOpenObservability.SnapshotOutcome.HIT_BLOCKS)
        ArticleOpenObservability.recordSnapshotOutcome(ArticleOpenObservability.SnapshotOutcome.HIT_BLOCKS)
        ArticleOpenObservability.recordSnapshotOutcome(ArticleOpenObservability.SnapshotOutcome.MISS)

        assertEquals(66.66666666666666, ArticleOpenObservability.snapshotHitRatePercent()!!, 0.001)
    }

    @Test
    fun avgOpenDuration_tracksSamples() {
        ArticleOpenObservability.resetForTest()

        ArticleOpenObservability.recordOpenCompleted(totalMs = 100L, earlyIoMs = 40L)
        ArticleOpenObservability.recordOpenCompleted(totalMs = 200L, earlyIoMs = 60L)

        assertEquals(150.0, ArticleOpenObservability.avgOpenDurationMs()!!, 0.001)
        assertEquals(50.0, ArticleOpenObservability.avgEarlyIoDurationMs()!!, 0.001)
    }

    @Test
    fun snapshotHitRate_nullWhenNoSamples() {
        ArticleOpenObservability.resetForTest()
        assertNull(ArticleOpenObservability.snapshotHitRatePercent())
    }
}
