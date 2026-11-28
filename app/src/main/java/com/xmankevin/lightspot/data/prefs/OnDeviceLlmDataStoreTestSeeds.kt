package com.xmankevin.lightspot.data.prefs

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock

/**
 * 单测专用的 `on_device_llm` 存量注入 / 清空：模拟升级前的 legacy 键、运行态残留、驻留开关等，
 * 供各迁移单测经 [OnDeviceLlmDataStore.applyEngineOwnedMigrations] 验证收敛。生产代码不得调用。
 */

/** 单测：清空 on_device_llm DataStore。 */
internal suspend fun OnDeviceLlmDataStore.clearOnDeviceLlmPrefsForTest() {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { it.clear() }
        runtimeState.clearAllRuntime()
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：在设置库写入运行态键，供 14903 拆库逐键迁移。 */
internal suspend fun OnDeviceLlmDataStore.seedSettingsRuntimeLeftoverForTest(includeEncoderCache: Boolean = true) {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs[intPreferencesKey("summary_deploy_progress")] = 42
            prefs[stringPreferencesKey("last_backend_summary")] = "mnn_cpu"
            if (includeEncoderCache) {
                prefs[stringPreferencesKey("encoder_tuning_cache")] = "SUMMARY_mnn_cpu_main:10"
            }
        }
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：写入 legacy read_later_organize 三键（迁移前状态）。 */
internal suspend fun OnDeviceLlmDataStore.seedLegacyReadLaterOrganizePrefsForTest(
    modelChoice: String? = null,
    forcedLevel: Int? = null,
    variant: String? = null,
) {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs.remove(OnDeviceLlmDataStore.LEGACY_READ_LATER_ORGANIZE_MIGRATED)
            modelChoice?.let { prefs[OnDeviceLlmDataStore.LEGACY_CAPABILITY_READ_LATER_ORGANIZE] = it }
            forcedLevel?.let { prefs[OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_READ_LATER_ORGANIZE] = it }
            variant?.let { prefs[OnDeviceLlmDataStore.LEGACY_VARIANT_READ_LATER_ORGANIZE] = it }
        }
    }
}

/** 单测：不经 ensureMigrated 写入驻留开关（模拟升级前存量）。 */
internal suspend fun OnDeviceLlmDataStore.seedModelResidencyEnabledForTest(enabled: Boolean) {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs.remove(OnDeviceLlmMigrationFlags.V14717_CPU_RESIDENCY_MIGRATED)
            prefs[OnDeviceLlmDataStore.MODEL_RESIDENCY_ENABLED] = enabled
        }
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：写入待清的 NPU garbage/tuning 键。 */
internal suspend fun OnDeviceLlmDataStore.seedNpuLegacyKeysForTest() {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs.remove(OnDeviceLlmMigrationFlags.V14717_CPU_RESIDENCY_MIGRATED)
            prefs[OnDeviceLlmDataStore.NPU_GARBAGE_COUNT_PERSISTENT] = 3
            prefs[OnDeviceLlmDataStore.NPU_GARBAGE_LAST_TIMESTAMP] = "1"
            prefs[OnDeviceLlmDataStore.NPU_GARBAGE_MNN_VERSION] = "x"
            prefs[OnDeviceLlmDataStore.DEBUG_NPU_TUNING_ENABLED] = true
            prefs[OnDeviceLlmDataStore.NPU_FIRST_LOAD_TUNING_ALLOWED] = true
        }
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：写入旧版设置页 NPU 探测落下的槽位键（1.4.9.07 迁移前状态）。 */
internal suspend fun OnDeviceLlmDataStore.seedLegacyNpuProbeKeysForTest(slot: ModelSlot) {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs[booleanPreferencesKey("${slot.prefix}_npu_supported")] = false
            prefs[stringPreferencesKey("${slot.prefix}_npu_probe_fingerprint")] = "fp"
            prefs[stringPreferencesKey("${slot.prefix}_npu_unsupported_reason")] = "含线性注意力"
        }
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：写入 1.4.9.07 前设置库 / 运行态库会重新写下的旧 NPU 调优开关与垃圾计数。 */
internal suspend fun OnDeviceLlmDataStore.seedPost14717NpuKeysForTest() {
    OnDeviceLlmDataStore.migrationMutex.withLock {
        context.onDeviceLlmDataStore.edit { prefs ->
            prefs[OnDeviceLlmDataStore.DEBUG_NPU_TUNING_ENABLED] = true
            prefs[OnDeviceLlmDataStore.NPU_FIRST_LOAD_TUNING_ALLOWED] = false
        }
        context.onDeviceLlmRuntimeDataStore.edit { prefs ->
            prefs[intPreferencesKey("npu_garbage_count_persistent")] = 2
            prefs[stringPreferencesKey("npu_garbage_last_timestamp")] = "1"
            prefs[stringPreferencesKey("npu_garbage_mnn_version")] = "v"
        }
        context.onDeviceLlmDataStore.data.first()
    }
}

/** 单测：是否仍残留 NPU garbage/tuning 键。 */
internal suspend fun OnDeviceLlmDataStore.hasNpuGarbageOrTuningKeysForTest(): Boolean {
    val prefs = context.onDeviceLlmDataStore.data.first()
    return prefs.contains(OnDeviceLlmDataStore.NPU_GARBAGE_COUNT_PERSISTENT) ||
        prefs.contains(OnDeviceLlmDataStore.NPU_GARBAGE_LAST_TIMESTAMP) ||
        prefs.contains(OnDeviceLlmDataStore.NPU_GARBAGE_MNN_VERSION) ||
        prefs.contains(OnDeviceLlmDataStore.DEBUG_NPU_TUNING_ENABLED) ||
        prefs.contains(OnDeviceLlmDataStore.NPU_FIRST_LOAD_TUNING_ALLOWED)
}
