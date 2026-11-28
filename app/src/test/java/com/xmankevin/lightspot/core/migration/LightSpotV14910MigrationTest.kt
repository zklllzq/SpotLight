package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14910MigrationTest {

    @Test
    fun overlay14909to14910_declaresListSqlWithoutBlockingWork() = runBlocking<Unit> {
        val decl = LightSpotV14910Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(listOf(LightSpotV14910Migration.LIST_STORE_SQL_STEP_ID), decl.changes.map { it.id })
        assertTrue(decl.changes.single().affectedStores.containsAll(listOf("fav_auto_summary", "podcast_playback_positions")))
        val step = LightSpotV14910Migration.steps().single()
        assertEquals(LightSpotV14910Migration.LIST_STORE_SQL_STEP_ID, step.id)
        val ctx = object : MigrationStepContext {
            override val originVersion = 14909
            override val targetVersion = 14910
            override val fromVersion = 14909
            override val runId = "run-v14910-overlay"
            override fun hasWriterLease(runId: String) = true
        }
        val inspection = step.inspect(ctx)
        assertFalse(inspection.requiresWork)
        assertTrue(inspection.reason.contains("同一事务"))
        assertTrue(step.execute(ctx, null) {}.done)

        val plan = LightSpotMigrationManifest.registry().plan(14909, 14910)
        assertEquals(listOf(14910), plan.mergedVersionCodes)
        assertEquals(listOf(LightSpotV14910Migration.LIST_STORE_SQL_STEP_ID), plan.candidateStepIds)
    }
}
