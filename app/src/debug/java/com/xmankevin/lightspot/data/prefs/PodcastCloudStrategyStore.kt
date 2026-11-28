package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal enum class CloudInferenceDebugMode(val value: String) {
    DEEPSEEK_PLUS_DOUBAO("deepseek_plus_doubao"),
    DOUBAO_ONLY("doubao_only");

    companion object {
        fun fromValue(value: String?): CloudInferenceDebugMode =
            entries.firstOrNull { it.value == value } ?: DEEPSEEK_PLUS_DOUBAO
    }
}

/**
 * 播客生成策略只存在于调试包。键沿用播客设置文件里的旧键，升级后调试包读得到原来的选择。
 */
internal class PodcastCloudStrategyStore(context: Context) {
    private val data = context.podcastSettingsDataStore
    private val modeKey = stringPreferencesKey("cloud_inference_debug_mode")

    val mode: Flow<CloudInferenceDebugMode> = data.data.map {
        CloudInferenceDebugMode.fromValue(it[modeKey])
    }

    suspend fun setMode(mode: CloudInferenceDebugMode) {
        data.edit { it[modeKey] = mode.value }
    }
}
