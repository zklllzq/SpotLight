package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nativeArticleDataStore: DataStore<Preferences> by preferencesDataStore(name = "native_article_prefs")

/**
 * 原生资讯正文可观测与开关：埋点计数器（内存）与远程开关（DataStore）。
 * 不暴露设置页入口，开关仅用于开发/远程调试。
 */
class NativeArticleDataStore(private val context: Context) {

    companion object {
        private val NATIVE_ARTICLE_ENABLED = booleanPreferencesKey("native_article_enabled")
        private val MIGRATION_WORKER_ENABLED = booleanPreferencesKey("migration_worker_enabled")
    }

    suspend fun isNativeArticleEnabled(): Boolean =
        context.nativeArticleDataStore.data.map { it[NATIVE_ARTICLE_ENABLED] ?: true }.first()

    suspend fun setNativeArticleEnabled(enabled: Boolean) {
        context.nativeArticleDataStore.edit { it[NATIVE_ARTICLE_ENABLED] = enabled }
    }

    suspend fun isMigrationWorkerEnabled(): Boolean =
        context.nativeArticleDataStore.data.map { it[MIGRATION_WORKER_ENABLED] ?: true }.first()

    suspend fun setMigrationWorkerEnabled(enabled: Boolean) {
        context.nativeArticleDataStore.edit { it[MIGRATION_WORKER_ENABLED] = enabled }
    }
}
