package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.aiProfileSettingsDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "ai_profile_settings",
)

private val KEY_DEBOUNCE_TIER = stringPreferencesKey("debounce_tier")
private val KEY_DAILY_CAP_TIER = stringPreferencesKey("daily_cap_tier")
private val KEY_AUTO_INCREMENT_DAY = intPreferencesKey("auto_increment_day")
private val KEY_AUTO_INCREMENT_COUNT = intPreferencesKey("auto_increment_count")

class AiProfileSettingsDataStore(private val context: Context) {

    val settingsFlow: Flow<AiProfileSettingsSnapshot> =
        context.aiProfileSettingsDataStore.data.map { prefs -> prefs.toSnapshot() }

    suspend fun getSnapshot(): AiProfileSettingsSnapshot =
        context.aiProfileSettingsDataStore.data.map { it.toSnapshot() }.first()

    suspend fun setDebounceTier(tier: AiProfileDebounceTier) {
        context.aiProfileSettingsDataStore.edit { prefs ->
            prefs[KEY_DEBOUNCE_TIER] = tier.name
        }
    }

    suspend fun setDailyCapTier(tier: AiProfileDailyCapTier) {
        context.aiProfileSettingsDataStore.edit { prefs ->
            prefs[KEY_DAILY_CAP_TIER] = tier.name
        }
    }

    suspend fun recordAutoIncrementToday() {
        val today = todayDayKey()
        context.aiProfileSettingsDataStore.edit { prefs ->
            val lastDay = prefs[KEY_AUTO_INCREMENT_DAY] ?: 0
            val count = if (lastDay == today) (prefs[KEY_AUTO_INCREMENT_COUNT] ?: 0) + 1 else 1
            prefs[KEY_AUTO_INCREMENT_DAY] = today
            prefs[KEY_AUTO_INCREMENT_COUNT] = count
        }
    }

    /** 个人配置导入：覆盖 debounce/cap 档位，不重置当日 auto 计数。 */
    suspend fun applyImportedRefreshSettings(exported: ExportedAiProfileRefreshSettings) {
        runCatching { AiProfileDebounceTier.valueOf(exported.debounceTier) }.getOrNull()?.let { tier ->
            setDebounceTier(tier)
        }
        runCatching { AiProfileDailyCapTier.valueOf(exported.dailyCapTier) }.getOrNull()?.let { tier ->
            setDailyCapTier(tier)
        }
    }

    private fun Preferences.toSnapshot(): AiProfileSettingsSnapshot {
        val debounceName = this[KEY_DEBOUNCE_TIER]
        val capName = this[KEY_DAILY_CAP_TIER]
        val debounceTier = debounceName?.let { runCatching { AiProfileDebounceTier.valueOf(it) }.getOrNull() }
            ?: AiProfileDebounceTier.STANDARD
        val capTier = capName?.let { runCatching { AiProfileDailyCapTier.valueOf(it) }.getOrNull() }
            ?: AiProfileDailyCapTier.STANDARD
        val today = todayDayKey()
        val lastDay = this[KEY_AUTO_INCREMENT_DAY] ?: 0
        val count = if (lastDay == today) this[KEY_AUTO_INCREMENT_COUNT] ?: 0 else 0
        return AiProfileSettingsSnapshot(
            debounceTier = debounceTier,
            dailyCapTier = capTier,
            autoIncrementsToday = count,
        )
    }

    private fun todayDayKey(): Int {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        return fmt.format(Date()).toInt()
    }
}
