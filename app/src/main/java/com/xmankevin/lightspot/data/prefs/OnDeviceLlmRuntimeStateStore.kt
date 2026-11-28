package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val Context.onDeviceLlmRuntimeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "on_device_llm_runtime",
)

/**
 * 端侧运行态：部署进度、上次后端、encoder 缓存。
 * 与 [OnDeviceLlmDataStore] 设置库拆开；14903 逐键从 `on_device_llm` 迁入。
 */
class OnDeviceLlmRuntimeStateStore(private val context: Context) {

    companion object {
        const val DATASTORE_NAME = "on_device_llm_runtime"
        val ENCODER_TUNING_CACHE = stringPreferencesKey("encoder_tuning_cache")

        fun lastBackendForSlot(slot: ModelSlot) = stringPreferencesKey("last_backend_${slot.prefix}")
        fun slotDeployProgress(slot: ModelSlot) = intPreferencesKey("${slot.prefix}_deploy_progress")
        fun slotDeployError(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deploy_error")
        fun slotDeployStageMessage(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deploy_stage_message")
        fun slotMainLiteDeployProgress(slot: ModelSlot) = intPreferencesKey("${slot.prefix}_main_lite_deploy_progress")
        fun slotMainLiteDeployStageMessage(slot: ModelSlot) =
            stringPreferencesKey("${slot.prefix}_main_lite_deploy_stage_message")

        fun isRuntimeKeyName(name: String): Boolean {
            if (name == ENCODER_TUNING_CACHE.name) return true
            if (name.startsWith("last_backend_")) return true
            return name.endsWith("_deploy_progress") || name.endsWith("_deploy_error") ||
                name.endsWith("_deploy_stage_message")
        }

        /** 1.4.9.07 前写入的 NPU 垃圾计数键；功能已拆除，只剩迁移删除。 */
        private val LEGACY_NPU_GARBAGE_KEY_NAMES = setOf(
            "npu_garbage_count_persistent",
            "npu_garbage_last_timestamp",
            "npu_garbage_mnn_version",
        )
    }

    private val store get() = context.onDeviceLlmRuntimeDataStore

    fun deployProgress(slot: ModelSlot): Flow<Int> = store.data.map { it[slotDeployProgress(slot)] ?: 0 }
    fun deployError(slot: ModelSlot): Flow<String?> = store.data.map { it[slotDeployError(slot)] }
    fun deployStageMessage(slot: ModelSlot): Flow<String?> = store.data.map { it[slotDeployStageMessage(slot)] }
    fun deployProgressForMainLite(slot: ModelSlot): Flow<Int> =
        store.data.map { it[slotMainLiteDeployProgress(slot)] ?: 0 }
    fun deployStageMessageForMainLite(slot: ModelSlot): Flow<String?> =
        store.data.map { it[slotMainLiteDeployStageMessage(slot)] }

    suspend fun setDeployProgress(slot: ModelSlot, progress: Int) {
        store.edit { it[slotDeployProgress(slot)] = progress.coerceIn(0, 100) }
    }

    suspend fun setDeployError(slot: ModelSlot, error: String?) {
        store.edit {
            if (error == null) it.remove(slotDeployError(slot)) else it[slotDeployError(slot)] = error
        }
    }

    suspend fun setDeployStageMessage(slot: ModelSlot, message: String?) {
        store.edit {
            if (message == null) it.remove(slotDeployStageMessage(slot)) else it[slotDeployStageMessage(slot)] = message
        }
    }

    suspend fun setDeployProgressForMainLite(slot: ModelSlot, progress: Int) {
        if (slot == ModelSlot.EMBED) return
        store.edit { it[slotMainLiteDeployProgress(slot)] = progress.coerceIn(0, 100) }
    }

    suspend fun setDeployStageMessageForMainLite(slot: ModelSlot, message: String?) {
        if (slot == ModelSlot.EMBED) return
        store.edit {
            if (message == null) it.remove(slotMainLiteDeployStageMessage(slot))
            else it[slotMainLiteDeployStageMessage(slot)] = message
        }
    }

    suspend fun getEncoderTuningCache(slot: ModelSlot, backend: String, isMainLitePath: Boolean): Int? {
        val raw = store.data.first()[ENCODER_TUNING_CACHE] ?: return null
        val key = ResidencyRetryUnloadPolicy.encoderTuningCacheKey(slot, backend, isMainLitePath)
        return raw.split(',').mapNotNull { entry ->
            val parts = entry.split(':', limit = 2)
            if (parts.size == 2 && parts[0] == key) parts[1].toIntOrNull() else null
        }.firstOrNull()
    }

    suspend fun setEncoderTuningCache(slot: ModelSlot, backend: String, value: Int, isMainLitePath: Boolean) {
        store.edit { prefs ->
            val raw = prefs[ENCODER_TUNING_CACHE] ?: ""
            val key = ResidencyRetryUnloadPolicy.encoderTuningCacheKey(slot, backend, isMainLitePath)
            val rest = raw.split(',').filter { it.isNotBlank() && !it.startsWith("$key:") }
            prefs[ENCODER_TUNING_CACHE] = (rest + "$key:$value").joinToString(",")
        }
    }

    suspend fun getLastBackendForSlot(slot: ModelSlot): String? = store.data.first()[lastBackendForSlot(slot)]

    suspend fun setLastBackendForSlot(slot: ModelSlot, backend: String) {
        store.edit { it[lastBackendForSlot(slot)] = backend }
    }

    suspend fun clearSlotRuntime(slot: ModelSlot) {
        store.edit { p ->
            p.remove(slotDeployProgress(slot))
            p.remove(slotDeployError(slot))
            p.remove(slotDeployStageMessage(slot))
            p.remove(lastBackendForSlot(slot))
            if (slot != ModelSlot.EMBED) {
                p.remove(slotMainLiteDeployProgress(slot))
                p.remove(slotMainLiteDeployStageMessage(slot))
            }
        }
    }

    suspend fun clearAllRuntime() {
        store.edit { prefs ->
            prefs.asMap().keys.toList().forEach { prefs.remove(it) }
        }
    }

    suspend fun leftoverRuntimeKeysIn(prefs: Preferences): List<Preferences.Key<*>> =
        prefs.asMap().keys.filter { isRuntimeKeyName(it.name) }

    /** 逐键从设置库拷入运行态库，再由调用方从设置库删除。 */
    suspend fun importRuntimeKeysFrom(prefs: Preferences): Int {
        val leftovers = leftoverRuntimeKeysIn(prefs)
        if (leftovers.isEmpty()) return 0
        store.edit { dest ->
            for (key in leftovers) {
                val value = prefs[key] ?: continue
                @Suppress("UNCHECKED_CAST")
                dest[key as Preferences.Key<Any>] = value
            }
        }
        return leftovers.size
    }

    suspend fun hasAnyRuntimeValue(): Boolean = store.data.first().asMap().isNotEmpty()

    suspend fun hasLegacyNpuGarbageKeys(): Boolean =
        store.data.first().asMap().keys.any { it.name in LEGACY_NPU_GARBAGE_KEY_NAMES }

    /** @return 删除的键数。 */
    suspend fun removeLegacyNpuGarbageKeys(): Int {
        var removed = 0
        store.edit { p ->
            p.asMap().keys.filter { it.name in LEGACY_NPU_GARBAGE_KEY_NAMES }.forEach { key ->
                p.remove(key)
                removed++
            }
        }
        return removed
    }
}
