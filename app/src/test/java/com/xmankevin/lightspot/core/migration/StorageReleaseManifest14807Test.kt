package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageReleaseManifest14807Test {

    @Test
    fun independentFixtureIndex_coversEveryCatalogId() {
        val index = locateFixture("catalog-index.json")
        for (id in StorageReleaseCatalog.ids()) {
            assertTrue("夹具清单缺少 catalog id $id", index.contains("\"$id\""))
        }
        assertFalse(
            "禁止用 manifest 自己证明 catalog",
            LightSpotMigrationManifest.declarations().any { decl ->
                decl.changes.map { it.id }.toSet() == StorageReleaseCatalog.ids()
            },
        )
        assertTrue(index.contains("room-only"))
        assertTrue(index.contains("dcs-all-valid-noop"))
        assertTrue(index.contains("partial-backup-no-state"))
        assertTrue(StorageReleaseCatalog.entries.any { it.kind == StorageKind.SQLITE })
        assertTrue(StorageReleaseCatalog.entries.any { it.kind == StorageKind.DCS })
        assertTrue(StorageReleaseCatalog.entries.any { it.kind == StorageKind.WORKER })
        assertEquals(22, StorageReleaseCatalog.entries.size)
    }

    @Test
    fun pre14807_onlyUsesSingleLegacyBaseline() {
        val plan = LightSpotMigrationManifest.registry().plan(14803, 14807)
        assertEquals(MigrationWindowKind.LEGACY_BASELINE_14807, plan.windowKind)
        assertEquals(1, plan.mergedVersionCodes.count { it == 14807 })
        assertFalse(plan.candidateStepIds.any { it.startsWith("replay_") })
    }

    @Test
    fun adjacent_14807_to_14808_declaresNoStorageChanges() {
        val decls = LightSpotMigrationManifest.declarations()
        assertTrue(decls.any { it.versionCode == 14808 && it.noStorageChanges && it.changes.isEmpty() })
        val plan = LightSpotMigrationManifest.registry().plan(14807, 14808)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14808), plan.mergedVersionCodes)
        assertTrue(plan.candidateStepIds.isEmpty())
    }

    @Test
    fun adjacent_14901_to_14902_declaresHeapStorage() {
        val decls = LightSpotMigrationManifest.declarations()
        val release = decls.single { it.versionCode == 14902 }
        assertFalse(release.noStorageChanges)
        assertEquals(
            setOf(
                "inbox_list_mode_v14902",
                "inbox_heap_snapshot_v14902",
                "anomaly_read_v14902",
                "podcast_position_v14902",
            ),
            release.changes.map { it.id }.toSet(),
        )
        val plan = LightSpotMigrationManifest.registry().plan(14901, 14902)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14902), plan.mergedVersionCodes)
        assertEquals(
            listOf(
                "anomaly_read_v14902",
                "inbox_heap_snapshot_v14902",
                "inbox_list_mode_v14902",
                "podcast_position_v14902",
            ),
            plan.candidateStepIds.sorted(),
        )
    }

    @Test
    fun adjacent_14902_to_14903_declaresOverhaulStorage() {
        val decls = LightSpotMigrationManifest.declarations()
        val release = decls.single { it.versionCode == 14903 }
        assertFalse(release.noStorageChanges)
        assertEquals(
            setOf(
                "podcast_position_v14903",
                "ondevice_llm_runtime_split_v14903",
                "article_insight_shard_v14903",
                "inference_history_shard_v14903",
            ),
            release.changes.map { it.id }.toSet(),
        )
        assertFalse(
            "config_import_schema_v14903 是导入运行时分派，不是存量迁移，已删且不得复用",
            release.changes.any { it.id == "config_import_schema_v14903" },
        )
        val plan = LightSpotMigrationManifest.registry().plan(14902, 14903)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14903), plan.mergedVersionCodes)
        assertEquals(
            listOf(
                "article_insight_shard_v14903",
                "inference_history_shard_v14903",
                "ondevice_llm_runtime_split_v14903",
                "podcast_position_v14903",
            ),
            plan.candidateStepIds.sorted(),
        )
    }

    @Test
    fun adjacent_14808_to_14809_declaresNoStorageChanges() {
        val decls = LightSpotMigrationManifest.declarations()
        assertTrue(decls.any { it.versionCode == 14809 && it.noStorageChanges && it.changes.isEmpty() })
        val plan = LightSpotMigrationManifest.registry().plan(14808, 14809)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14809), plan.mergedVersionCodes)
        assertTrue(plan.candidateStepIds.isEmpty())
    }

    @Test
    fun adjacent_14903_to_14904_declaresDateFilterStorage() {
        val decls = LightSpotMigrationManifest.declarations()
        val release = decls.single { it.versionCode == 14904 }
        assertFalse(release.noStorageChanges)
        assertEquals(
            listOf("home_feed_date_filter_v14904"),
            release.changes.map { it.id },
        )
        assertEquals(listOf("selected_source_filter"), release.changes.single().affectedStores)
        val plan = LightSpotMigrationManifest.registry().plan(14903, 14904)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14904), plan.mergedVersionCodes)
        assertEquals(listOf("home_feed_date_filter_v14904"), plan.candidateStepIds)
    }

    @Test
    fun adjacent_14904_to_14905_declaresMergeIgnoreStorage() {
        val decls = LightSpotMigrationManifest.declarations()
        val release = decls.single { it.versionCode == 14905 }
        assertFalse(release.noStorageChanges)
        assertEquals(
            listOf("inbox_triage_merge_ignore_v14905"),
            release.changes.map { it.id },
        )
        assertEquals(listOf("inbox_triage"), release.changes.single().affectedStores)
        val plan = LightSpotMigrationManifest.registry().plan(14904, 14905)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14905), plan.mergedVersionCodes)
        assertEquals(listOf("inbox_triage_merge_ignore_v14905"), plan.candidateStepIds)
    }

    @Test
    fun adjacent_14905_to_14906_declaresListSqlAndPackedInt8() {
        val decls = LightSpotMigrationManifest.declarations()
        val release = decls.single { it.versionCode == 14906 }
        assertFalse(release.noStorageChanges)
        assertEquals(
            listOf("list_store_sql_v14906", "vector_packed_int8_v14906"),
            release.changes.map { it.id },
        )
        assertEquals(listOf("vector_packed"), release.changes.last().affectedStores)
        val plan = LightSpotMigrationManifest.registry().plan(14905, 14906)
        assertEquals(MigrationWindowKind.MANIFEST_CHAIN, plan.windowKind)
        assertEquals(listOf(14906), plan.mergedVersionCodes)
        assertEquals(listOf("list_store_sql_v14906", "vector_packed_int8_v14906"), plan.candidateStepIds)
    }

    private fun locateFixture(name: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/test/resources/legacy-fixtures/$name"),
            SourceGuard.repoFile("app/src/test/resources/legacy-fixtures/$name"),
        )
        return candidates.first { it.isFile }.readCode()
    }
}

