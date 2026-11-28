package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hdrDisplaySettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hdr_display_settings")

/**
 * HDR 显示总开关持久化（`hdr_display_enabled`，默认 `true`）。
 *
 * - `true`（默认）：HDR 图片/视频/按压光晕按 HDR 显示（设备 capable 前提下）
 * - `false`：一切 HDR 回落 SDR 渲染，降低功耗与发热
 *
 * 纳入个人配置导入导出（范式 A：`Boolean? = null` + `?.let` 写回，`CONFIG_VERSION` 保持 1）。
 */
class HdrDisplaySettingsDataStore(private val context: Context) {

    companion object {
        const val KEY_NAME = "hdr_display_enabled"
        private val HDR_DISPLAY_ENABLED_KEY = booleanPreferencesKey(KEY_NAME)
    }

    val hdrDisplayEnabled: Flow<Boolean> = context.hdrDisplaySettingsDataStore.data.map { prefs ->
        prefs[HDR_DISPLAY_ENABLED_KEY] ?: true
    }

    suspend fun setHdrDisplayEnabled(enabled: Boolean) {
        context.hdrDisplaySettingsDataStore.edit { prefs ->
            prefs[HDR_DISPLAY_ENABLED_KEY] = enabled
        }
    }
}
