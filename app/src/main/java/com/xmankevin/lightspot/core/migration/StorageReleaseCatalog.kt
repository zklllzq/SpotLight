package com.xmankevin.lightspot.core.migration

/**
 * 14807 完整 storage catalog。完整性由独立夹具清单反查，禁止用本列表自证。
 */
enum class StorageKind {
    SQLITE,
    DATASTORE,
    JSON_SHARD,
    MODEL_DIR,
    DCS,
    WORKER,
}

data class StorageCatalogEntry(
    val id: String,
    val kind: StorageKind,
    val relativePath: String,
    val probe: String,
)

object StorageReleaseCatalog {
    val entries: List<StorageCatalogEntry> = listOf(
        StorageCatalogEntry("lightspot.db", StorageKind.SQLITE, "databases/lightspot.db", "file_exists"),
        StorageCatalogEntry("vector_store.db", StorageKind.SQLITE, "files/vector_store.db", "file_exists"),
        StorageCatalogEntry("not_interested_vectors", StorageKind.SQLITE, "files/not_interested_vectors/vector_store.db", "file_exists"),
        StorageCatalogEntry("app_version", StorageKind.DATASTORE, "shared_prefs/app_version.xml", "prefs_key:last_version_code"),
        StorageCatalogEntry("upgrade_migration", StorageKind.DATASTORE, "shared_prefs/upgrade_migration.xml", "prefs_key:last_version_code"),
        StorageCatalogEntry("migration_state", StorageKind.DATASTORE, "shared_prefs/migration_state.xml", "prefs_key:origin_version"),
        StorageCatalogEntry("migration_ledger", StorageKind.JSON_SHARD, "files/migration_ledger", "slot_a"),
        StorageCatalogEntry("lightspot_migration", StorageKind.DATASTORE, "shared_prefs/lightspot_migration.xml", "prefs_key:mnn_cache_migrated"),
        StorageCatalogEntry("podcast_settings", StorageKind.DATASTORE, "datastore/podcast_settings.preferences_pb", "datastore"),
        StorageCatalogEntry("ondevice_llm", StorageKind.DATASTORE, "datastore/on_device_llm.preferences_pb", "datastore"),
        StorageCatalogEntry("inference_history", StorageKind.DATASTORE, "datastore/inference_task_history.preferences_pb", "datastore"),
        StorageCatalogEntry("feed_cache", StorageKind.DATASTORE, "datastore/feed_cache.preferences_pb", "datastore"),
        StorageCatalogEntry("translation_shards", StorageKind.JSON_SHARD, "files/translations", "shard_or_blob"),
        StorageCatalogEntry("article_blocks", StorageKind.JSON_SHARD, "files/article_blocks", "json_map"),
        StorageCatalogEntry("feed_dcs_sidecars", StorageKind.DCS, "files/feed_display_copy", "sidecar_fingerprint"),
        StorageCatalogEntry("article_dcs_sidecars", StorageKind.DCS, "files/article_display_copy", "sidecar_fingerprint"),
        StorageCatalogEntry("mnn_data", StorageKind.MODEL_DIR, "files/mnn_data", "dir_exists"),
        StorageCatalogEntry("mnn_cache_legacy", StorageKind.MODEL_DIR, "cache/mmap", "legacy_cache"),
        StorageCatalogEntry("article_block_worker", StorageKind.WORKER, "shared_prefs/lightspot_migration.xml", "article_block_migration_done"),
        StorageCatalogEntry("event_card_worker", StorageKind.WORKER, "shared_prefs/lightspot_migration.xml", "event_card_native_migration_v1_done"),
        StorageCatalogEntry("svg_worker", StorageKind.WORKER, "shared_prefs/lightspot_migration.xml", "svg_image_block_migration_v1_done"),
        StorageCatalogEntry("packed_index", StorageKind.SQLITE, "files/vector_store.db", "vec_packed"),
    )

    fun ids(): Set<String> = entries.map { it.id }.toSet()
}

data class DcsDirtyProbeResult(
    val formatterDirty: Boolean,
    val schemaDirty: Boolean,
    val fingerprintDirty: Boolean,
) {
    val requiresWork: Boolean get() = formatterDirty || schemaDirty || fingerprintDirty
}

object DcsDirtyProbe {
    fun probe(
        currentFormatterVersion: Int,
        storedFormatterVersion: Int?,
        currentSchemaVersion: Int,
        storedSchemaVersion: Int?,
        expectedFingerprint: String?,
        storedFingerprint: String?,
        absentCountsAsDirty: Boolean = true,
    ): DcsDirtyProbeResult {
        val storedAbsent = storedFormatterVersion == null &&
            storedSchemaVersion == null &&
            storedFingerprint == null
        if (!absentCountsAsDirty && storedAbsent) {
            return DcsDirtyProbeResult(
                formatterDirty = false,
                schemaDirty = false,
                fingerprintDirty = false,
            )
        }
        return DcsDirtyProbeResult(
            formatterDirty = storedFormatterVersion != currentFormatterVersion,
            schemaDirty = storedSchemaVersion != currentSchemaVersion,
            fingerprintDirty = expectedFingerprint != null && storedFingerprint != null &&
                expectedFingerprint != storedFingerprint,
        )
    }
}

data class PackedIndexProbe(
    val formatOk: Boolean,
    val dimensionOk: Boolean,
    val rowCountOk: Boolean,
    val snapshotOk: Boolean,
) {
    val requiresRebuild: Boolean get() = !(formatOk && dimensionOk && rowCountOk && snapshotOk)
}

object PackedIndexValidity {
    fun probe(
        packedFormat: String?,
        expectedFormat: String,
        storedDim: Int,
        expectedDim: Int,
        storedRows: Int,
        expectedRows: Int,
        snapshotHash: String?,
        expectedSnapshotHash: String?,
    ): PackedIndexProbe {
        return PackedIndexProbe(
            formatOk = packedFormat == expectedFormat,
            dimensionOk = storedDim == expectedDim && expectedDim > 0,
            rowCountOk = storedRows == expectedRows,
            snapshotOk = snapshotHash != null && snapshotHash == expectedSnapshotHash,
        )
    }
}

enum class CleanupKillPoint {
    AFTER_RENAME,
    AFTER_DB_CLEAN,
    AFTER_REVALIDATE,
    BEFORE_TERMINAL_COMMIT,
    AFTER_TERMINAL_COMMIT,
}

class MigrationCleanupCursor {
    var phase: CleanupPhase? = null
        private set
    var lastItem: String? = null
        private set
    val completedDestructiveActions = mutableSetOf<String>()
    var quarantineGcPending: Boolean = false
        private set

    fun prepare() {
        phase = CleanupPhase.CLEANUP_PREPARED
    }

    fun itemDone(id: String) {
        completedDestructiveActions += id
        lastItem = id
        phase = CleanupPhase.ITEM_DONE
    }

    fun validated() {
        phase = CleanupPhase.VALIDATED
    }

    fun terminalCommitted() {
        phase = CleanupPhase.TERMINAL_COMMITTED
        quarantineGcPending = true
    }

    fun replayWouldRepeat(id: String): Boolean = id in completedDestructiveActions

    fun gcFailedAfterCommit() {
        check(phase == CleanupPhase.TERMINAL_COMMITTED)
        quarantineGcPending = true
    }
}
