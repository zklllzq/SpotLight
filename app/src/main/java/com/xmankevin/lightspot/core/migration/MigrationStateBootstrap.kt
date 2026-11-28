package com.xmankevin.lightspot.core.migration

import android.content.Context
import java.io.File
import kotlin.math.max

data class MigrationBootstrapInputs(
    val appVersionLastCode: Int = 0,
    val upgradeMigrationLastCode: Int = 0,
    val hasMigrationState: Boolean = false,
    val existingOriginVersion: Int? = null,
    val catalogHasLegacyData: Boolean = false,
)

enum class MigrationBootstrapSource {
    FRESH_INSTALL,
    RESUME_OR_NORMAL_UPGRADE,
    LEGACY_BASELINE_14807,
}

data class MigrationBootstrapRecord(
    val originVersion: Int,
    val bootstrapSource: MigrationBootstrapSource,
    val targetVersion: Int,
)

sealed class MigrationBootstrapResult {
    data class Success(val record: MigrationBootstrapRecord) : MigrationBootstrapResult()
    data object PersistFailed : MigrationBootstrapResult()
}

fun interface StorageCatalogProbe {
    fun hasLegacyData(): Boolean
}

class AndroidStorageCatalogProbe(
    private val context: Context,
) : StorageCatalogProbe {
    override fun hasLegacyData(): Boolean {
        val db = context.getDatabasePath("lightspot.db")
        if (db.isFile && db.length() > 0L) return true
        val feedCache = File(context.filesDir, "datastore/feed_cache.preferences_pb")
        return feedCache.isFile && feedCache.length() > 0L
    }
}

/**
 * 在任何旧 `last_version_code` 写入之前读取两份旧版本、新状态和 catalog。
 * `persist` 只允许写新 `migration_state`；返回 false 则失败且不得写旧键。
 */
object MigrationStateBootstrap {
    const val PREFS_NAME = "migration_state"
    const val KEY_ORIGIN_VERSION = "origin_version"
    const val KEY_BOOTSTRAP_SOURCE = "bootstrap_source"
    const val KEY_TARGET_VERSION = "target_version"

    fun classify(
        inputs: MigrationBootstrapInputs,
        targetVersion: Int,
    ): MigrationBootstrapRecord {
        val keysEmpty = inputs.appVersionLastCode == 0 &&
            inputs.upgradeMigrationLastCode == 0 &&
            !inputs.hasMigrationState
        val source = when {
            keysEmpty && !inputs.catalogHasLegacyData -> MigrationBootstrapSource.FRESH_INSTALL
            inputs.hasMigrationState -> MigrationBootstrapSource.RESUME_OR_NORMAL_UPGRADE
            else -> MigrationBootstrapSource.LEGACY_BASELINE_14807
        }
        val originVersion = when (source) {
            MigrationBootstrapSource.FRESH_INSTALL -> 0
            MigrationBootstrapSource.RESUME_OR_NORMAL_UPGRADE ->
                inputs.existingOriginVersion
                    ?: max(inputs.appVersionLastCode, inputs.upgradeMigrationLastCode)
            MigrationBootstrapSource.LEGACY_BASELINE_14807 ->
                max(inputs.appVersionLastCode, inputs.upgradeMigrationLastCode)
        }
        return MigrationBootstrapRecord(
            originVersion = originVersion,
            bootstrapSource = source,
            targetVersion = targetVersion,
        )
    }

    fun run(
        inputs: MigrationBootstrapInputs,
        targetVersion: Int,
        persist: (MigrationBootstrapRecord) -> Boolean,
    ): MigrationBootstrapResult {
        val record = classify(inputs, targetVersion)
        return if (persist(record)) {
            MigrationBootstrapResult.Success(record)
        } else {
            MigrationBootstrapResult.PersistFailed
        }
    }

    fun readInputs(
        context: Context,
        catalog: StorageCatalogProbe,
    ): MigrationBootstrapInputs {
        val appVersionLastCode = context
            .getSharedPreferences("app_version", Context.MODE_PRIVATE)
            .getInt("last_version_code", 0)
        val upgradeMigrationLastCode = context
            .getSharedPreferences("upgrade_migration", Context.MODE_PRIVATE)
            .getInt("last_version_code", 0)
        val state = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasMigrationState = state.contains(KEY_ORIGIN_VERSION) ||
            state.contains(KEY_BOOTSTRAP_SOURCE)
        val existingOriginVersion = if (state.contains(KEY_ORIGIN_VERSION)) {
            state.getInt(KEY_ORIGIN_VERSION, 0)
        } else {
            null
        }
        return MigrationBootstrapInputs(
            appVersionLastCode = appVersionLastCode,
            upgradeMigrationLastCode = upgradeMigrationLastCode,
            hasMigrationState = hasMigrationState,
            existingOriginVersion = existingOriginVersion,
            catalogHasLegacyData = catalog.hasLegacyData(),
        )
    }

    fun persistRecord(context: Context, record: MigrationBootstrapRecord): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (bootstrapRecordAlreadyPersisted(prefs, record)) return true
        return prefs.edit()
            .putInt(KEY_ORIGIN_VERSION, record.originVersion)
            .putString(KEY_BOOTSTRAP_SOURCE, record.bootstrapSource.name)
            .putInt(KEY_TARGET_VERSION, record.targetVersion)
            .commit()
    }

    fun bootstrapRecordAlreadyPersisted(
        prefs: android.content.SharedPreferences,
        record: MigrationBootstrapRecord,
    ): Boolean {
        if (!prefs.contains(KEY_ORIGIN_VERSION) ||
            !prefs.contains(KEY_BOOTSTRAP_SOURCE) ||
            !prefs.contains(KEY_TARGET_VERSION)
        ) {
            return false
        }
        return prefs.getInt(KEY_ORIGIN_VERSION, Int.MIN_VALUE) == record.originVersion &&
            prefs.getString(KEY_BOOTSTRAP_SOURCE, null) == record.bootstrapSource.name &&
            prefs.getInt(KEY_TARGET_VERSION, Int.MIN_VALUE) == record.targetVersion
    }

    fun runFromContext(
        context: Context,
        targetVersion: Int,
        catalog: StorageCatalogProbe = AndroidStorageCatalogProbe(context),
    ): MigrationBootstrapResult {
        return run(
            inputs = readInputs(context, catalog),
            targetVersion = targetVersion,
            persist = { persistRecord(context, it) },
        )
    }
}
