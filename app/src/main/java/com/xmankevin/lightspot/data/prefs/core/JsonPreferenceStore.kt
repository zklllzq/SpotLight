package com.xmankevin.lightspot.data.prefs.core

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * kotlinx.serialization + DataStore 单键 JSON 偏好的统一读写。各 *DataStore 继承或持有本类，禁止再散落独立 `Json {}`。
 *
 * 同一 DataStore 文件里多个 JSON 键按键各持有一个实例；要从同一份快照一次读多个键时用 [decodeFrom]。
 * 需要跨键原子写入的数据应放 [com.xmankevin.lightspot.data.prefs.sql.ListSqlStore]（同一事务），不再在 Preferences 里拼多键 edit。
 * 可空 store（`T` 为 `X?`）写 null 时落字面量 `null`，读到 `null` 回落 [default]，与旧 Gson 落盘一致。
 *
 * @param onDecodeError 解码失败（JSON 损坏 / 类型不符）回调，参数为原始 json 与异常；默认 null 静默回退 [default]。
 */
open class JsonPreferenceStore<T>(
    private val dataStore: DataStore<Preferences>,
    keyName: String,
    protected val serializer: KSerializer<T & Any>,
    private val default: T,
    private val json: Json = sharedJson,
    private val onDecodeError: ((String?, Throwable) -> Unit)? = null,
) {
    private val key = stringPreferencesKey(keyName)

    val flow: Flow<T> = dataStore.data.map { prefs -> decodeFrom(prefs) }

    suspend fun read(): T = withContext(Dispatchers.IO) {
        decodeFrom(dataStore.data.first())
    }

    suspend fun write(value: T) {
        dataStore.edit { prefs -> encodeInto(prefs, value) }
    }

    suspend fun update(transform: (T) -> T): T {
        var next = default
        dataStore.edit { prefs ->
            next = transform(decodeFrom(prefs))
            encodeInto(prefs, next)
        }
        return next
    }

    suspend fun clear() {
        dataStore.edit { prefs -> removeFrom(prefs) }
    }

    /** 从一份 data 快照里读本键（同一文件多键一次读齐时用）。 */
    fun decodeFrom(prefs: Preferences): T = decode(prefs[key])

    private fun encodeInto(prefs: MutablePreferences, value: T) {
        prefs[key] = encode(value, serializer, json)
    }

    private fun removeFrom(prefs: MutablePreferences) {
        prefs.remove(key)
    }

    fun decode(raw: String?): T = decode(raw, serializer, default, json, onDecodeError)

    companion object {
        val sharedJson: Json = LightSpotJsonEngine.shared

        inline fun <reified T> serializerOf(): KSerializer<T> = serializer()

        fun <T> encode(value: T, serializer: KSerializer<T & Any>, json: Json = sharedJson): String =
            if (value == null) NULL_LITERAL else json.encodeToString(serializer, value)

        fun <T> decode(
            raw: String?,
            serializer: KSerializer<T & Any>,
            default: T,
            json: Json = sharedJson,
            onDecodeError: ((String?, Throwable) -> Unit)? = null,
        ): T {
            if (raw.isNullOrBlank() || raw == NULL_LITERAL) return default
            return try {
                json.decodeFromString(serializer, raw)
            } catch (e: Exception) {
                onDecodeError?.invoke(raw, e)
                default
            }
        }

        private const val NULL_LITERAL = "null"
    }
}

/** 可纳入个人配置导入/导出的 store 描述：[storeId] 即导出 JSON 顶层键。 */
interface ExportableStore {
    val storeId: String
}

/**
 * 注册表：由 [ExportableStore] 列表推导已知顶层键；导入按 schemaVersion 分派；未知 store id 计数跳过。
 *
 * @param ignoredLegacyKeys 旧包已废弃字段：视为已知（不计未知）但无 handler，导入时直接 skipValue。
 */
class ExportableStoreRegistry<S : ExportableStore>(
    stores: List<S>,
    val ignoredLegacyKeys: Set<String> = emptySet(),
) {
    private val byId: Map<String, S>

    init {
        val duplicates = stores.groupBy { it.storeId }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "ExportableStore id 重复: $duplicates" }
        byId = stores.associateBy { it.storeId }
        val overlap = byId.keys intersect ignoredLegacyKeys
        require(overlap.isEmpty()) { "ignoredLegacyKeys 与 handler 键重叠: $overlap" }
    }

    val knownTopLevelKeys: Set<String> = byId.keys + ignoredLegacyKeys

    fun handlerFor(key: String): S? = byId[key]

    fun isKnownTopLevelKey(key: String): Boolean = key in knownTopLevelKeys

    companion object {
        /** 按导出 schema 分派；高于当前 [com.xmankevin.lightspot.data.prefs.CONFIG_VERSION] 拒绝。 */
        fun dispatchSchemaVersion(schemaVersion: Int, current: Int): SchemaDispatch {
            return when {
                schemaVersion in 0..current -> SchemaDispatch.Current
                else -> SchemaDispatch.Unsupported
            }
        }
    }
}

enum class SchemaDispatch {
    Current,
    Unsupported,
}

data class ConfigImportResult(
    val success: Boolean,
    val skippedUnknownStores: Int = 0,
) {
    companion object {
        val Failed = ConfigImportResult(success = false)
        fun ok(skipped: Int = 0) = ConfigImportResult(success = true, skippedUnknownStores = skipped)
    }

    fun finishMessage(): String = if (skippedUnknownStores > 0) {
        "已导入配置并覆盖，跳过 $skippedUnknownStores 项未知配置"
    } else {
        "已导入配置并覆盖"
    }
}
