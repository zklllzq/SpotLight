package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.debugAdaptivePreferences: DataStore<Preferences> by preferencesDataStore(
    name = "debug_adaptive_settings",
)

/**
 * 直板机横屏分栏。正式包也读这一项。
 * 刷新演练的键只在调试源集里读写，不进这个类。
 */
class DebugAdaptiveSettingsDataStore(private val context: Context) {

    companion object {
        const val KEY_NAME = "force_candybar_landscape_ui"
        private val FORCE_CANDYBAR_LANDSCAPE_UI_KEY = booleanPreferencesKey(KEY_NAME)
    }

    val forceCandybarLandscapeUi: Flow<Boolean> = context.debugAdaptivePreferences.data.map { prefs ->
        prefs[FORCE_CANDYBAR_LANDSCAPE_UI_KEY] ?: false
    }

    suspend fun setForceCandybarLandscapeUi(enabled: Boolean) {
        context.debugAdaptivePreferences.edit { prefs ->
            prefs[FORCE_CANDYBAR_LANDSCAPE_UI_KEY] = enabled
        }
    }
}
