package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV15015MigrationTest {

    @Test
    fun overlay15014to15015_plansOnlyDisplayCopyRewrite() {
        val decl = LightSpotV15015Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(listOf(LightSpotV15015Migration.DCS_SIDECARS_STEP_ID), decl.changes.map { it.id })
        assertEquals(listOf("dcs"), decl.changes.single().affectedStores)

        val plan = LightSpotMigrationManifest.registry().plan(15014, 15015)
        assertEquals(listOf(15015), plan.mergedVersionCodes)
        assertEquals(listOf(LightSpotV15015Migration.DCS_SIDECARS_STEP_ID), plan.candidateStepIds)
    }

    @Test
    fun factory_wiresTheSameDirtyProbeRewriteStep() {
        val factory = SourceGuard.read("core/migration/LightSpotMigrationFactory.kt")
        assertTrue(factory.hasCode("stepId = LightSpotV15015Migration.DCS_SIDECARS_STEP_ID"))
        assertTrue(factory.hasCode("watermarkKey = LightSpotV15015Migration.DCS_WATERMARK_KEY"))
        assertTrue(factory.hasCode("override val id = stepId"))
    }
}
