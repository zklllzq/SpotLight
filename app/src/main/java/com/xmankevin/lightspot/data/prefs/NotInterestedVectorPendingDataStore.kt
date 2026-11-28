package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notInterestedVectorPendingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "not_interested_vector_pending",
)

/**
 * 不感兴趣向量整理：在副本写入完成后置位，由后台低优先级任务消费；进程退出后仍保留，下次启动继续。
 */
class NotInterestedVectorPendingDataStore(private val context: Context) {

    companion object {
        private val PENDING_CONSOLIDATION = booleanPreferencesKey("pending_consolidation")
    }

    val pendingConsolidationFlow = context.notInterestedVectorPendingDataStore.data
        .map { prefs -> prefs[PENDING_CONSOLIDATION] == true }

    suspend fun getPendingConsolidation(): Boolean =
        context.notInterestedVectorPendingDataStore.data
            .map { it[PENDING_CONSOLIDATION] == true }
            .first()

    suspend fun setPendingConsolidation(pending: Boolean) {
        context.notInterestedVectorPendingDataStore.edit { prefs ->
            if (pending) prefs[PENDING_CONSOLIDATION] = true
            else prefs.remove(PENDING_CONSOLIDATION)
        }
    }
}
