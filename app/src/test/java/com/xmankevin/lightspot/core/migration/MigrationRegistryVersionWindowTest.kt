package com.xmankevin.lightspot.core.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * RED→GREEN：版本窗口选择。实现见 [MigrationRegistry]。
 *
 * mem：mem-076 本测试不触及玻璃；mem-042 禁止对照 HEAD 还原。
 */
class MigrationRegistryVersionWindowTest {

    @Test
    fun freshInstall_doesNotSelectStorageSteps() {
        val plan = sampleRegistry().plan(fromVersion = 0, targetVersion = 14807)
        assertEquals(MigrationWindowKind.FRESH_INSTALL, plan.windowKind)
        assertTrue(plan.mergedVersionCodes.isEmpty())
        assertTrue(plan.candidateStepIds.isEmpty())
        assertFalse(plan.candidateStepIds.any { it.startsWith("replay_") })
    }

    @Test
    fun adjacent_14806_to_14807_usesSingleLegacyBaseline() {
        val plan = sampleRegistry().plan(fromVersion = 14806, targetVersion = 14807)
        assertEquals(MigrationWindowKind.LEGACY_BASELINE_14807, plan.windowKind)
        assertEquals(listOf(14807), plan.mergedVersionCodes)
        assertEquals(listOf("podcast_settings_v14807", "inference_history_v14807"), plan.candidateStepIds)
        assertFalse(plan.candidateStepIds.contains("replay_14804"))
        assertFalse(plan.candidateStepIds.contains("replay_14805"))
        assertFalse(plan.candidateStepIds.contains("replay_14806"))
    }

    @Test
    fun oldInstall_14803_to_14807_doesNotReplayFakePreBaselineManifests() {
        val plan = sampleRegistry().plan(fromVersion = 14803, targetVersion = 14807)
        assertEquals(MigrationWindowKind.LEGACY_BASELINE_14807, plan.windowKind)
        assertEquals(listOf(14807), plan.mergedVersionCodes)
        assertEquals(1, plan.mergedVersionCodes.count { it == 14807 })
        assertFalse(plan.candidateStepIds.any { it.startsWith("replay_") })
    }

    @Test
    fun postBaseline_14807_to_14809_mergesIntermediateManifests() {
        val plan = sampleRegistry().plan(fromVersion = 14807, targetVersion = 14809)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14808, 14809), plan.mergedVersionCodes)
        assertEquals(listOf("podcast_bgm_v14809"), plan.candidateStepIds)
    }

    @Test
    fun sameVersion_retriesOnlyIncompleteSteps() {
        val plan = sampleRegistry().plan(
            fromVersion = 14807,
            targetVersion = 14807,
            completedStepIds = setOf("podcast_settings_v14807"),
        )
        assertEquals(MigrationWindowKind.SAME_VERSION_RECOVERY, plan.windowKind)
        assertEquals(listOf(14807), plan.mergedVersionCodes)
        assertEquals(listOf("inference_history_v14807"), plan.candidateStepIds)
    }

    @Test
    fun configImport_reinspectsCompletedSteps() {
        val plan = sampleRegistry().planForConfigImport(targetVersion = 14807)
        assertEquals(MigrationWindowKind.CONFIG_IMPORT_REINSPECT, plan.windowKind)
        assertEquals(14806, plan.fromVersion)
        assertEquals(listOf("podcast_settings_v14807", "inference_history_v14807"), plan.candidateStepIds)
        val afterUpgrade = sampleRegistry().plan(
            fromVersion = 14807,
            targetVersion = 14807,
            completedStepIds = setOf("podcast_settings_v14807", "inference_history_v14807"),
        )
        assertTrue(afterUpgrade.candidateStepIds.isEmpty())
        val importAgain = sampleRegistry().planForConfigImport(14807)
        assertEquals(2, importAgain.candidateStepIds.size)
    }

    @Test
    fun downgrade_isRejected() {
        try {
            sampleRegistry().plan(fromVersion = 14809, targetVersion = 14807)
            fail("降级应被拒绝")
        } catch (e: MigrationDowngradeException) {
            assertTrue(e.message.orEmpty().contains("14809"))
        }
    }

    @Test
    fun releaseMustDeclareChangesXorNoStorageChanges() {
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    MigrationReleaseDeclaration(
                        versionCode = 14807,
                        noStorageChanges = true,
                        changes = listOf(
                            MigrationStepDescriptor(
                                id = "illegal",
                                introducedIn = 14807,
                            ),
                        ),
                    ),
                ),
            )
            fail("不得同时声明有变化与无变化")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().contains("noStorageChanges"))
        }
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    MigrationReleaseDeclaration(
                        versionCode = 14807,
                        noStorageChanges = false,
                        changes = emptyList(),
                    ),
                ),
            )
            fail("有变化版本不得空 changes")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun duplicateStepIds_areRejected() {
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    MigrationReleaseDeclaration(
                        versionCode = 14807,
                        changes = listOf(
                            MigrationStepDescriptor(id = "dup", introducedIn = 14807),
                            MigrationStepDescriptor(id = "dup", introducedIn = 14807),
                        ),
                    ),
                ),
            )
            fail("重复 step id 应被拒绝")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().contains("dup"))
        }
    }

    @Test
    fun cyclicDependsOn_areRejected() {
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    MigrationReleaseDeclaration(
                        versionCode = 14807,
                        changes = listOf(
                            MigrationStepDescriptor(
                                id = "a",
                                introducedIn = 14807,
                                dependsOn = listOf("b"),
                            ),
                            MigrationStepDescriptor(
                                id = "b",
                                introducedIn = 14807,
                                dependsOn = listOf("a"),
                            ),
                        ),
                    ),
                ),
            )
            fail("循环依赖应被拒绝")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().contains("cycle") || e.message.orEmpty().contains("循环"))
        }
    }

    @Test
    fun preBaselineFakeManifests_areRejected() {
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    MigrationReleaseDeclaration(
                        versionCode = 14806,
                        noStorageChanges = true,
                    ),
                ),
            )
            fail("不得登记 14807 以前的逐版 manifest")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().contains("14807") || e.message.orEmpty().contains("14806"))
        }
    }

    @Test
    fun versionGapAfterBaseline_isRejected() {
        try {
            MigrationRegistry.fromDeclarations(
                listOf(
                    v14807(),
                    MigrationReleaseDeclaration(versionCode = 14809, noStorageChanges = true),
                ),
            )
            fail("14807 起必须连续")
        } catch (e: InvalidMigrationRegistryException) {
            assertTrue(e.message.orEmpty().contains("14808") || e.message.orEmpty().contains("连续"))
        }
    }

    private fun sampleRegistry(): MigrationRegistry = MigrationRegistry.fromDeclarations(
        listOf(v14807(), v14808NoChanges(), v14809()),
    )

    private fun v14807() = MigrationReleaseDeclaration(
        versionCode = 14807,
        changes = listOf(
            MigrationStepDescriptor(
                id = "podcast_settings_v14807",
                introducedIn = 14807,
                affectedStores = listOf("podcast_settings"),
            ),
            MigrationStepDescriptor(
                id = "inference_history_v14807",
                introducedIn = 14807,
                dependsOn = listOf("podcast_settings_v14807"),
                affectedStores = listOf("inference_history"),
            ),
        ),
    )

    private fun v14808NoChanges() = MigrationReleaseDeclaration(
        versionCode = 14808,
        noStorageChanges = true,
    )

    private fun v14809() = MigrationReleaseDeclaration(
        versionCode = 14809,
        changes = listOf(
            MigrationStepDescriptor(
                id = "podcast_bgm_v14809",
                introducedIn = 14809,
                affectedStores = listOf("podcast_settings"),
            ),
        ),
    )
}
