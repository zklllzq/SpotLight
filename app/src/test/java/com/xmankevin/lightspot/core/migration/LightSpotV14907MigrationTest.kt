package com.xmankevin.lightspot.core.migration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSpotV14907MigrationTest {

    private val ctx = object : MigrationStepContext {
        override val originVersion = 14906
        override val targetVersion = 14907
        override val fromVersion = 14906
        override val runId = "run-v14907"
        override fun hasWriterLease(runId: String) = true
    }

    private fun steps(
        needsRecompute: () -> Boolean = { false },
        recompute: suspend () -> Int = { 0 },
        hasLegacyNpuHistoryLabels: () -> Boolean = { false },
        rewriteLegacyNpuHistoryLabels: suspend () -> Int = { 0 },
        hasLegacyNpuKeys: () -> Boolean = { false },
        removeLegacyNpuKeys: suspend () -> Int = { 0 },
        heapMembersNeedReorder: () -> Boolean = { false },
        reorderHeapMembers: suspend () -> Int = { 0 },
        mergeRulesNeedTitles: () -> Boolean = { false },
        fillMergeRuleTitles: suspend () -> Int = { 0 },
    ) = LightSpotV14907Migration.steps(
        needsRecompute = needsRecompute,
        recompute = recompute,
        hasLegacyNpuHistoryLabels = hasLegacyNpuHistoryLabels,
        rewriteLegacyNpuHistoryLabels = rewriteLegacyNpuHistoryLabels,
        hasLegacyNpuKeys = hasLegacyNpuKeys,
        removeLegacyNpuKeys = removeLegacyNpuKeys,
        heapMembersNeedReorder = heapMembersNeedReorder,
        reorderHeapMembers = reorderHeapMembers,
        mergeRulesNeedTitles = mergeRulesNeedTitles,
        fillMergeRuleTitles = fillMergeRuleTitles,
    )

    @Test
    fun upgradeAndConfigImport_recomputeOnlyWhenStoredDepthIsStale() = runBlocking<Unit> {
        var needs = true
        var runs = 0
        val step = steps(
            needsRecompute = { needs },
            recompute = {
                runs += 1
                needs = false
                2
            },
        ).single { it.id == LightSpotV14907Migration.READING_DEPTH_500_STEP_ID }
        val before = step.inspect(ctx)
        assertTrue(before.requiresWork)
        assertEquals(1, before.estimatedUnits)
        val result = runBlocking { step.execute(ctx, null) {} }
        assertTrue(result.done)
        assertEquals(2, result.completedUnits)
        assertEquals(1, runs)
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun historyNpuLabels_rewriteOnlyWhenLegacyLabelsRemain() = runBlocking<Unit> {
        var stale = true
        var runs = 0
        val step = steps(
            hasLegacyNpuHistoryLabels = { stale },
            rewriteLegacyNpuHistoryLabels = {
                runs += 1
                stale = false
                3
            },
        ).single { it.id == LightSpotV14907Migration.HISTORY_NPU_LABEL_STEP_ID }
        assertTrue(step.inspect(ctx).requiresWork)
        val result = runBlocking { step.execute(ctx, null) {} }
        assertTrue(result.done)
        assertEquals(3, result.completedUnits)
        assertEquals(1, runs)
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun legacyNpuKeys_removeOnlyWhenLegacyKeysRemain() = runBlocking<Unit> {
        var present = true
        var runs = 0
        val step = steps(
            hasLegacyNpuKeys = { present },
            removeLegacyNpuKeys = {
                runs += 1
                present = false
                6
            },
        ).single { it.id == LightSpotV14907Migration.ONDEVICE_LEGACY_NPU_KEYS_STEP_ID }
        assertTrue(step.inspect(ctx).requiresWork)
        val result = runBlocking { step.execute(ctx, null) {} }
        assertTrue(result.done)
        assertEquals(6, result.completedUnits)
        assertEquals(1, runs)
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun inboxHeapMemberOrder_reorderOnlyWhenPersistedOrderIsStale() = runBlocking<Unit> {
        var stale = true
        var runs = 0
        val step = steps(
            heapMembersNeedReorder = { stale },
            reorderHeapMembers = {
                runs += 1
                stale = false
                4
            },
        ).single { it.id == LightSpotV14907Migration.INBOX_HEAP_MEMBER_ORDER_STEP_ID }
        assertTrue(step.inspect(ctx).requiresWork)
        val result = runBlocking { step.execute(ctx, null) {} }
        assertTrue(result.done)
        assertEquals(4, result.completedUnits)
        assertEquals(1, runs)
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun mergeRuleTitles_fillOnlyWhenLegacyRulesCanBeTitled() = runBlocking<Unit> {
        var missing = true
        var runs = 0
        val step = steps(
            mergeRulesNeedTitles = { missing },
            fillMergeRuleTitles = {
                runs += 1
                missing = false
                2
            },
        ).single { it.id == LightSpotV14907Migration.INBOX_MERGE_RULE_TITLES_STEP_ID }
        assertTrue(step.inspect(ctx).requiresWork)
        val result = runBlocking { step.execute(ctx, null) {} }
        assertTrue(result.done)
        assertEquals(2, result.completedUnits)
        assertEquals(1, runs)
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun cleanInstall_noStepRequiresWork() = runBlocking<Unit> {
        steps().forEach { assertFalse(it.id, it.inspect(ctx).requiresWork) }
    }

    @Test
    fun declaration_registersAllStepsUnder14907() = runBlocking<Unit> {
        val ids = LightSpotV14907Migration.declaration().changes.map { it.id to it.introducedIn }
        assertEquals(
            listOf(
                LightSpotV14907Migration.READING_DEPTH_500_STEP_ID to 14907,
                LightSpotV14907Migration.HISTORY_NPU_LABEL_STEP_ID to 14907,
                LightSpotV14907Migration.ONDEVICE_LEGACY_NPU_KEYS_STEP_ID to 14907,
                LightSpotV14907Migration.INBOX_HEAP_MEMBER_ORDER_STEP_ID to 14907,
                LightSpotV14907Migration.INBOX_MERGE_RULE_TITLES_STEP_ID to 14907,
            ),
            ids,
        )
        assertEquals(ids.map { it.first }, steps().map { it.id })
        LightSpotV14907Migration.declaration().changes.takeLast(2).forEach {
            assertEquals(listOf("inbox_triage", "cold_start_first_screen"), it.affectedStores)
        }
    }

    @Test
    fun sameVersionOverwriteInstall_plansNewInboxSteps() = runBlocking<Unit> {
        val newSteps = setOf(
            LightSpotV14907Migration.INBOX_HEAP_MEMBER_ORDER_STEP_ID,
            LightSpotV14907Migration.INBOX_MERGE_RULE_TITLES_STEP_ID,
        )
        val registry = LightSpotMigrationManifest.registry()
        val plan = registry.plan(14907, 14907, registry.stepIds() - newSteps)
        assertEquals(MigrationWindowKind.SAME_VERSION_RECOVERY, plan.windowKind)
        assertEquals(newSteps, plan.candidateStepIds.toSet())
        assertTrue(registry.planForConfigImport(14907).candidateStepIds.containsAll(newSteps))
    }
}
