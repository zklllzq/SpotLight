package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14906MigrationTest {

    @Test
    fun overlay14905to14906_declaresListSqlAndPackedInt8WithoutBlockingWork() = runBlocking<Unit> {
        val decl = LightSpotV14906Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(
            listOf(LightSpotV14906Migration.LIST_STORE_SQL_STEP_ID, LightSpotV14906Migration.PACKED_INT8_STEP_ID),
            decl.changes.map { it.id },
        )
        assertTrue(decl.changes.first().affectedStores.containsAll(listOf("favorites", "read_later", "inference_history")))
        val steps = LightSpotV14906Migration.steps()
        assertEquals(decl.changes.map { it.id }, steps.map { it.id })
        val ctx = overlayCtx()
        steps.forEach { step ->
            val inspection = step.inspect(ctx)
            assertFalse(inspection.requiresWork)
            assertEquals(0, inspection.estimatedUnits)
            assertTrue(runBlocking { step.execute(ctx, null) {} }.done)
        }
        assertTrue(steps.first().inspect(ctx).reason.contains("同一事务"))
        assertTrue(steps.last().inspect(ctx).reason.contains("重建"))
    }

    private fun overlayCtx() = object : MigrationStepContext {
        override val originVersion = 14905
        override val targetVersion = 14906
        override val fromVersion = 14905
        override val runId = "run-v14906-overlay"
        override fun hasWriterLease(runId: String) = true
    }
}
