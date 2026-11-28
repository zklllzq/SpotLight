package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14909MigrationTest {
    private val ctx = object : MigrationStepContext {
        override val originVersion = 14908
        override val targetVersion = 14909
        override val fromVersion = 14908
        override val runId = "run-v14909"
        override fun hasWriterLease(runId: String) = true
    }

    @Test
    fun inspectSkipsWhenNothingToMove() = runBlocking<Unit> {
        val step = LightSpotV14909Migration.steps(needsSplit = { false }, split = { 0 }).single()
        val inspection = step.inspect(ctx)
        assertFalse(inspection.requiresWork)
    }

    @Test
    fun executeRunsSplitOnce() = runBlocking {
        var runs = 0
        val step = LightSpotV14909Migration.steps(needsSplit = { true }, split = { runs += 1; 1 }).single()
        assertTrue(step.inspect(ctx).requiresWork)
        step.execute(ctx, null) {}
        assertEquals(1, runs)
        assertEquals("triage_follow_split_v14909", step.id)
    }
}
