package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14905MigrationTest {

    @Test
    fun overlay14904to14905_declaresMergeIgnoreWithoutRewritingSnapshot() = runBlocking<Unit> {
        val decl = LightSpotV14905Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(LightSpotV14905Migration.MERGE_IGNORE_STEP_ID, decl.changes.single().id)
        assertEquals(listOf("inbox_triage"), decl.changes.single().affectedStores)
        val step = LightSpotV14905Migration.steps().single()
        val inspection = step.inspect(overlayCtx())
        assertFalse(inspection.requiresWork)
        assertEquals(0, inspection.estimatedUnits)
        assertTrue(inspection.reason.contains("空规则"))
        assertTrue(inspection.reason.contains("不改写"))
    }

    private fun overlayCtx() = object : MigrationStepContext {
        override val originVersion = 14904
        override val targetVersion = 14905
        override val fromVersion = 14904
        override val runId = "run-v14905-overlay"
        override fun hasWriterLease(runId: String) = true
    }
}
