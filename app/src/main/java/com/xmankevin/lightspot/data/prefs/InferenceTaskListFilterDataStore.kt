package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.inferenceTaskListFilterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "inference_task_list_filter",
)

data class InferenceTaskListFilterPrefs(
    val selectedDateLabels: Set<String> = emptySet(),
    val selectedCapabilityKeys: Set<String> = emptySet(),
    val selectedStatus: InferenceTaskListStatusFilter = InferenceTaskListStatusFilter.ALL,
)

class InferenceTaskListFilterDataStore(private val context: Context) {

    companion object {
        private val SELECTED_DATE_LABELS = stringSetPreferencesKey("selected_date_labels")
        private val SELECTED_CAPABILITY_KEYS = stringSetPreferencesKey("selected_capability_keys")
        private val SELECTED_STATUS = stringPreferencesKey("selected_status")

        internal fun parseStatusFilter(raw: String?): InferenceTaskListStatusFilter {
            if (raw.isNullOrBlank()) return InferenceTaskListStatusFilter.ALL
            return runCatching { InferenceTaskListStatusFilter.valueOf(raw) }
                .getOrDefault(InferenceTaskListStatusFilter.ALL)
        }
    }

    val filterPrefs: Flow<InferenceTaskListFilterPrefs> =
        context.inferenceTaskListFilterDataStore.data.map { prefs ->
            InferenceTaskListFilterPrefs(
                selectedDateLabels = prefs[SELECTED_DATE_LABELS] ?: emptySet(),
                selectedCapabilityKeys = prefs[SELECTED_CAPABILITY_KEYS] ?: emptySet(),
                selectedStatus = parseStatusFilter(prefs[SELECTED_STATUS]),
            )
        }

    suspend fun saveFilterPrefs(prefs: InferenceTaskListFilterPrefs) {
        context.inferenceTaskListFilterDataStore.edit { store ->
            store[SELECTED_DATE_LABELS] = prefs.selectedDateLabels
            store[SELECTED_CAPABILITY_KEYS] = prefs.selectedCapabilityKeys
            store[SELECTED_STATUS] = prefs.selectedStatus.name
        }
    }
}
