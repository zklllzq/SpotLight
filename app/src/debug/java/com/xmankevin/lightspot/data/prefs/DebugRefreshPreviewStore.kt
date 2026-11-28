package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 调试包资讯刷新演练。关闭走真实刷新；其余只演胶囊，不更新资讯、不跑分流。 */
internal enum class DebugRefreshPreview {
    OFF,
    REFRESH_SUCCESS,
    REFRESH_FAILURE,
    WAIT_THEN_SUCCESS,
    TRIAGE_SUCCESS,
    TRIAGE_FAILURE,
}

internal fun debugResumePlaysAutoRehearsal(
    resumeEnabled: Boolean,
    auto: DebugRefreshPreview,
): Boolean = resumeEnabled && auto != DebugRefreshPreview.OFF

internal fun debugRefreshPreviewFromStored(stored: String?): DebugRefreshPreview =
    DebugRefreshPreview.entries.firstOrNull { it.name == stored } ?: DebugRefreshPreview.OFF

/** 旧的单一「下拉刷新预览」档，读到新键之前用来填下拉这一项。 */
internal fun legacyPullPreview(stored: String?): DebugRefreshPreview = when (stored) {
    "MANUAL", "MANUAL_AND_AUTO" -> DebugRefreshPreview.REFRESH_SUCCESS
    "TRIAGE_SUCCESS" -> DebugRefreshPreview.TRIAGE_SUCCESS
    "TRIAGE_WAIT_SUCCESS" -> DebugRefreshPreview.WAIT_THEN_SUCCESS
    "TRIAGE_FAILURE" -> DebugRefreshPreview.TRIAGE_FAILURE
    "REFRESH_FAILURE" -> DebugRefreshPreview.REFRESH_FAILURE
    else -> DebugRefreshPreview.OFF
}

internal fun legacyAutoPreview(stored: String?): DebugRefreshPreview = when (stored) {
    "RESUME_AUTO_TRIAGE" -> DebugRefreshPreview.TRIAGE_SUCCESS
    "MANUAL_AND_AUTO" -> DebugRefreshPreview.REFRESH_SUCCESS
    else -> DebugRefreshPreview.OFF
}

/**
 * 刷新演练只存在于调试包。键写在和横屏开关同一个偏好文件里，正式包源码不读这些键。
 */
internal class DebugRefreshPreviewStore(context: Context) {
    private val data = context.debugAdaptivePreferences

    private val legacyPullRefreshModeKey = stringPreferencesKey("debug_pull_refresh_mode")
    private val pullPreviewKey = stringPreferencesKey("debug_pull_preview")
    private val autoPreviewKey = stringPreferencesKey("debug_auto_preview")
    private val resumeRehearsalKey = booleanPreferencesKey("debug_resume_rehearsal")

    val pullPreview: Flow<DebugRefreshPreview> = data.data.map { prefs ->
        prefs[pullPreviewKey]?.let(::debugRefreshPreviewFromStored)
            ?: legacyPullPreview(prefs[legacyPullRefreshModeKey])
    }

    val autoPreview: Flow<DebugRefreshPreview> = data.data.map { prefs ->
        prefs[autoPreviewKey]?.let(::debugRefreshPreviewFromStored)
            ?: legacyAutoPreview(prefs[legacyPullRefreshModeKey])
    }

    val resumeRehearsal: Flow<Boolean> = data.data.map { prefs ->
        prefs[resumeRehearsalKey]
            ?: (prefs[legacyPullRefreshModeKey] == "RESUME_AUTO_TRIAGE")
    }

    suspend fun setPullPreview(mode: DebugRefreshPreview) {
        data.edit { prefs -> prefs[pullPreviewKey] = mode.name }
    }

    suspend fun setAutoPreview(mode: DebugRefreshPreview) {
        data.edit { prefs -> prefs[autoPreviewKey] = mode.name }
    }

    suspend fun setResumeRehearsal(enabled: Boolean) {
        data.edit { prefs -> prefs[resumeRehearsalKey] = enabled }
    }
}
