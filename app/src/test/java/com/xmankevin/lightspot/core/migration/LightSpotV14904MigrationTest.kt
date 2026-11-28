package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14904MigrationTest {

    @Test
    fun overlay14903to14904_declaresDateFilterWithoutRewritingSources() = runBlocking<Unit> {
        val decl = LightSpotV14904Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(LightSpotV14904Migration.DATE_FILTER_STEP_ID, decl.changes.single().id)
        assertEquals(listOf("selected_source_filter"), decl.changes.single().affectedStores)
        val step = LightSpotV14904Migration.steps().single()
        val inspection = step.inspect(overlayCtx())
        assertFalse(inspection.requiresWork)
        assertEquals(0, inspection.estimatedUnits)
        assertTrue(inspection.reason.contains("空集"))
        assertTrue(inspection.reason.contains("不改写"))
    }

    private fun overlayCtx() = object : MigrationStepContext {
        override val originVersion = 14903
        override val targetVersion = 14904
        override val fromVersion = 14903
        override val runId = "run-v14904-overlay"
        override fun hasWriterLease(runId: String) = true
    }
}
