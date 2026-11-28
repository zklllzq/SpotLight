package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

private val Context.deepSeekDataStore: DataStore<Preferences> by preferencesDataStore(name = "deepseek")

class DeepSeekDataStore(private val context: Context) {

    companion object {
        private val API_KEY = stringPreferencesKey("api_key")
        private val API_KEY_HISTORY = stringSetPreferencesKey("api_key_history")
        private val BALANCE_CACHE = stringPreferencesKey("balance_cache")

        /** 只使用用户保存的 Key，不回退内置值。 */
        fun effectiveApiKey(stored: String): String = stored.trim()
    }

    val apiKey = context.deepSeekDataStore.data.map { it[API_KEY] ?: "" }
    val apiKeyHistory = context.deepSeekDataStore.data.map { it[API_KEY_HISTORY] ?: emptySet() }
    val balanceCache = context.deepSeekDataStore.data.map { it[BALANCE_CACHE] ?: "" }

    suspend fun getApiKey(): String = context.deepSeekDataStore.data.map { it[API_KEY] ?: "" }.first()
    /** 统一口径：只认用户已保存的 Key，空白即未配置。 */
    suspend fun getEffectiveApiKey(): String = effectiveApiKey(getApiKey())
    suspend fun getApiKeyHistory(): Set<String> = context.deepSeekDataStore.data.map { it[API_KEY_HISTORY] ?: emptySet() }.first()

    suspend fun setApiKey(key: String) {
        val trimmed = key.trim()
        context.deepSeekDataStore.edit { prefs ->
            val current = (prefs[API_KEY] ?: "").trim()
            prefs[API_KEY] = trimmed
            if (trimmed != current) {
                val history = (prefs[API_KEY_HISTORY] ?: emptySet()) + trimmed
                prefs[API_KEY_HISTORY] = history.toList().takeLast(5).toSet()
            }
        }
    }

    /** 从历史 Key 列表中移除指定 key（不改变当前使用的 apiKey） */
    suspend fun removeFromApiKeyHistory(key: String) {
        context.deepSeekDataStore.edit { prefs ->
            val history = (prefs[API_KEY_HISTORY] ?: emptySet()) - key
            prefs[API_KEY_HISTORY] = history
        }
    }

    suspend fun clearApiKey() {
        context.deepSeekDataStore.edit { it.remove(API_KEY) }
    }

    suspend fun setBalanceCache(value: String) {
        context.deepSeekDataStore.edit { prefs ->
            prefs[BALANCE_CACHE] = value
        }
    }

    /** 配置导入：覆盖 API Key 历史列表（保留最近 5 条）。 */
    suspend fun replaceApiKeyHistory(history: Collection<String>) {
        context.deepSeekDataStore.edit { prefs ->
            prefs[API_KEY_HISTORY] = history.map { it.trim() }.filter { it.isNotBlank() }.takeLast(5).toSet()
        }
    }
}
