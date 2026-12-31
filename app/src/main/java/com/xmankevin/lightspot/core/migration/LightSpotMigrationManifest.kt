package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.BuildConfig

object LightSpotMigrationManifest {
    const val TARGET_BASELINE = MigrationRegistry.BASELINE_VERSION_CODE

    fun declarations(): List<MigrationReleaseDeclaration> = listOf(
        MigrationReleaseDeclaration(
            versionCode = TARGET_BASELINE,
            changes = listOf(
                MigrationStepDescriptor("mnn_cache_v14807", TARGET_BASELINE, affectedStores = listOf("mnn_data")),
                MigrationStepDescriptor("translation_shards_v14807", TARGET_BASELINE, affectedStores = listOf("feed_side_cache")),
                MigrationStepDescriptor("article_blocks_v14807", TARGET_BASELINE, affectedStores = listOf("article_blocks")),
                MigrationStepDescriptor("event_cards_v14807", TARGET_BASELINE, affectedStores = listOf("article_blocks")),
                MigrationStepDescriptor("svg_images_v14807", TARGET_BASELINE, affectedStores = listOf("article_blocks")),
                MigrationStepDescriptor("dcs_sidecars_v14807", TARGET_BASELINE, affectedStores = listOf("dcs")),
                MigrationStepDescriptor("packed_index_v14807", TARGET_BASELINE, affectedStores = listOf("vector_packed")),
                MigrationStepDescriptor("not_interested_vectors_v14807", TARGET_BASELINE, affectedStores = listOf("not_interested_vectors")),
                MigrationStepDescriptor("podcast_settings_v14807", TARGET_BASELINE, affectedStores = listOf("podcast_settings")),
                MigrationStepDescriptor("inference_history_v14807", TARGET_BASELINE, affectedStores = listOf("inference_history")),
                MigrationStepDescriptor("ondevice_llm_store_v14807", TARGET_BASELINE, affectedStores = listOf("ondevice_llm")),
                MigrationStepDescriptor("favorite_tags_v14807", TARGET_BASELINE, affectedStores = listOf("favorite_tags")),
            ),
        ),
        MigrationReleaseDeclaration(
            versionCode = 14808,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14809,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14810,
            noStorageChanges = true,
        ),
    ) + (14811..14900).map { code ->
        MigrationReleaseDeclaration(
            versionCode = code,
            noStorageChanges = true,
        )
    } + listOf(
        MigrationReleaseDeclaration(
            versionCode = 14901,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14902,
            changes = listOf(
                MigrationStepDescriptor("inbox_list_mode_v14902", 14902, affectedStores = listOf("inbox_triage")),
                MigrationStepDescriptor("inbox_heap_snapshot_v14902", 14902, affectedStores = listOf("inbox_triage")),
                MigrationStepDescriptor("anomaly_read_v14902", 14902, affectedStores = listOf("anomaly_dismiss")),
                MigrationStepDescriptor("podcast_position_v14902", 14902, affectedStores = listOf("podcast_settings")),
            ),
        ),
        LightSpotV14903Migration.declaration(),
        LightSpotV14904Migration.declaration(),
        LightSpotV14905Migration.declaration(),
        LightSpotV14906Migration.declaration(),
        LightSpotV14907Migration.declaration(),
        MigrationReleaseDeclaration(
            versionCode = 14908,
            noStorageChanges = true,
        ),
        LightSpotV14909Migration.declaration(),
        LightSpotV14910Migration.declaration(),
        MigrationReleaseDeclaration(
            versionCode = 14911,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14912,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14913,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 14914,
            noStorageChanges = true,
        ),
    ) + (14915..15000).map { code ->
        MigrationReleaseDeclaration(
            versionCode = code,
            noStorageChanges = true,
        )
    } + listOf(
        MigrationReleaseDeclaration(
            versionCode = 15001,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 15002,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 15003,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 15004,
            noStorageChanges = true,
        ),
        MigrationReleaseDeclaration(
            versionCode = 15005,
            noStorageChanges = true,
        ),
    ) + (15006..15014).map { code ->
        MigrationReleaseDeclaration(
            versionCode = code,
            noStorageChanges = true,
        )
    } + listOf(
        LightSpotV15015Migration.declaration(),
        LightSpotV15016Migration.declaration(),
    ) + (15017..15104).map { code ->
        MigrationReleaseDeclaration(
            versionCode = code,
            noStorageChanges = true,
        )
    } + listOf(
        LightSpotV15105Migration.declaration(),
        LightSpotV15106Migration.declaration(),
        MigrationReleaseDeclaration(
            versionCode = 15107,
            noStorageChanges = true,
        ),
    )

    fun registry(): MigrationRegistry = MigrationRegistry.fromDeclarations(declarations())

    fun targetVersion(): Int = maxOf(BuildConfig.VERSION_CODE, TARGET_BASELINE)
}
