package com.xmankevin.lightspot.data.usage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.xmankevin.lightspot.data.prefs.aiAppPreferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appUsageDurationDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "app_usage_duration",
)

private val KEY_DURATION_MS = longPreferencesKey("duration_ms")

class AppUsageDurationStore(private val context: Context) {

    val durationMsFlow: Flow<Long> =
        context.appUsageDurationDataStore.data.map { prefs -> prefs[KEY_DURATION_MS] ?: 0L }

    suspend fun getDurationMs(): Long = durationMsFlow.first()

    suspend fun setDurationMs(durationMs: Long) {
        context.appUsageDurationDataStore.edit { prefs ->
            prefs[KEY_DURATION_MS] = durationMs.coerceAtLeast(0L)
        }
    }
}
