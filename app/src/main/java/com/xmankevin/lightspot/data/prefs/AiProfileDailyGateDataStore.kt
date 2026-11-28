package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.aiProfileDailyGatePrefs: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "ai_profile_daily_gate",
)

class AiProfileDailyGateDataStore(private val context: Context) {
    private val keyLastDay = intPreferencesKey("last_daily_profile_before_triage_day")

    private fun todayDayKey(): Int {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        return fmt.format(Date()).toInt()
    }

    suspend fun shouldRunDailyProfileBeforeTriageToday(): Boolean {
        val today = todayDayKey()
        val last = context.aiProfileDailyGatePrefs.data.map { it[keyLastDay] ?: 0 }.first()
        return last != today
    }

    suspend fun markDailyProfileBeforeTriageDone() {
        val today = todayDayKey()
        context.aiProfileDailyGatePrefs.edit { prefs ->
            prefs[keyLastDay] = today
        }
    }
}
