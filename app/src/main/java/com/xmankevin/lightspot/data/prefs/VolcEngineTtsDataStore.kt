package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.volcEngineTtsDataStore: DataStore<Preferences> by preferencesDataStore(name = "volc_engine_tts")

class VolcEngineTtsDataStore(private val context: Context) {

    companion object {
        private val API_KEY = stringPreferencesKey("api_key")
        private val APP_ID = stringPreferencesKey("app_id")
        private val ACCESS_KEY = stringPreferencesKey("access_key")
        private val INSTANCE_ID = stringPreferencesKey("instance_id")
        private val API_KEY_HISTORY = stringSetPreferencesKey("api_key_history")
        private val VOICE_ID = stringPreferencesKey("voice_id")
    }

    /**
     * 火山私人字段一整套。历史里一条就是这一套，不是每个字段各一条。
     * [keyOnly]：旧版历史只记了 API Key，恢复时其余三项沿用当前已存的值。
     */
    data class SavedAccount(
        val apiKey: String,
        val appId: String,
        val accessKey: String,
        val instanceId: String,
        val keyOnly: Boolean = false,
    ) {
        fun encode(): String = listOf(apiKey, appId, accessKey, instanceId).joinToString("\u001f")

        /** 四项都填了才算火山账号可用；运行方式判定与播客生成共用这一口径。 */
        val isComplete: Boolean
            get() = listOf(apiKey, appId, accessKey, instanceId).all { it.isNotBlank() }

        companion object {
            fun decode(raw: String): SavedAccount? {
                val parts = raw.split('\u001f')
                if (parts.size == 4) {
                    return SavedAccount(parts[0], parts[1], parts[2], parts[3])
                }
                val legacy = raw.trim()
                if (legacy.isNotEmpty()) return SavedAccount(legacy, "", "", "", keyOnly = true)
                return null
            }
        }
    }

    val apiKey: Flow<String> = context.volcEngineTtsDataStore.data.map { it[API_KEY] ?: "" }
    val appId: Flow<String> = context.volcEngineTtsDataStore.data.map { it[APP_ID] ?: "" }
    val accessKey: Flow<String> = context.volcEngineTtsDataStore.data.map { it[ACCESS_KEY] ?: "" }
    val instanceId: Flow<String> = context.volcEngineTtsDataStore.data.map { it[INSTANCE_ID] ?: "" }
    val apiKeyHistory: Flow<Set<String>> = context.volcEngineTtsDataStore.data.map { it[API_KEY_HISTORY] ?: emptySet() }
    val voiceId: Flow<String> = context.volcEngineTtsDataStore.data.map { it[VOICE_ID] ?: "" }

    suspend fun getApiKey(): String = context.volcEngineTtsDataStore.data.map { it[API_KEY] ?: "" }.first()
    suspend fun getApiKeyHistory(): Set<String> = context.volcEngineTtsDataStore.data.map { it[API_KEY_HISTORY] ?: emptySet() }.first()

    /** 配置导出：仅用户保存的 Key。 */
    suspend fun getApiKeyForConfigExport(): String? = getApiKey().trim().takeIf { it.isNotBlank() }

    suspend fun getAccount(): SavedAccount = SavedAccount(getApiKey().trim(), getAppId().trim(), getAccessKey().trim(), getInstanceId().trim())

    suspend fun getAppId(): String = context.volcEngineTtsDataStore.data.map { it[APP_ID] ?: "" }.first()
    suspend fun getAccessKey(): String = context.volcEngineTtsDataStore.data.map { it[ACCESS_KEY] ?: "" }.first()
    suspend fun getInstanceId(): String = context.volcEngineTtsDataStore.data.map { it[INSTANCE_ID] ?: "" }.first()

    /** 从历史恢复一整套；返回实际写入的值。 */
    suspend fun restoreAccount(account: SavedAccount): SavedAccount {
        val applied = if (account.keyOnly) {
            SavedAccount(account.apiKey, getAppId(), getAccessKey(), getInstanceId())
        } else {
            account
        }
        setAccount(applied)
        return applied
    }

    suspend fun setAccount(account: SavedAccount) {
        val next = SavedAccount(
            account.apiKey.trim(),
            account.appId.trim(),
            account.accessKey.trim(),
            account.instanceId.trim(),
        )
        context.volcEngineTtsDataStore.edit { prefs ->
            val current = SavedAccount(
                (prefs[API_KEY] ?: "").trim(),
                (prefs[APP_ID] ?: "").trim(),
                (prefs[ACCESS_KEY] ?: "").trim(),
                (prefs[INSTANCE_ID] ?: "").trim(),
            )
            prefs[API_KEY] = next.apiKey
            prefs[APP_ID] = next.appId
            prefs[ACCESS_KEY] = next.accessKey
            prefs[INSTANCE_ID] = next.instanceId
            if (next != current && next.encode().isNotBlank()) {
                val history = (prefs[API_KEY_HISTORY] ?: emptySet()) + next.encode()
                prefs[API_KEY_HISTORY] = history.toList().takeLast(5).toSet()
            }
        }
    }

    suspend fun removeFromApiKeyHistory(encoded: String) {
        context.volcEngineTtsDataStore.edit { prefs ->
            prefs[API_KEY_HISTORY] = (prefs[API_KEY_HISTORY] ?: emptySet()) - encoded
        }
    }

    suspend fun setVoiceId(v: String) {
        context.volcEngineTtsDataStore.edit { it[VOICE_ID] = v }
    }
}
