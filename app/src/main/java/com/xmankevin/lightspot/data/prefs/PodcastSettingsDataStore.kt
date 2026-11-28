package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val Context.podcastSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "podcast_settings")

class PodcastSettingsDataStore(private val context: Context) {

    companion object {
        private val DEFAULT_STYLE = stringPreferencesKey("default_style")
        private val SCRIPT_LENGTH_TIER = stringPreferencesKey("script_length_tier")
        private val ARTICLE_SCRIPT_LENGTH_TIER = stringPreferencesKey("article_script_length_tier")
        private val DAILY_SCRIPT_LENGTH_TIER = stringPreferencesKey("daily_script_length_tier")
        private val TOPIC_SCRIPT_LENGTH_TIER = stringPreferencesKey("topic_script_length_tier")
        private val VOICE_ID = stringPreferencesKey("voice_id")
        /** 双人播客主持人音色（Supertonic speaker id，如 "M1"） */
        private val DUAL_HOST_VOICE_ID = stringPreferencesKey("dual_host_voice_id")
        /** 双人播客嘉宾音色（Supertonic speaker id，如 "F1"） */
        private val DUAL_GUEST_VOICE_ID = stringPreferencesKey("dual_guest_voice_id")
        private val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        private val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        private val PROGRESS_MEMORY_ENABLED = booleanPreferencesKey("progress_memory_enabled")
        private val AUTO_CONTINUE_PLAYBACK = booleanPreferencesKey("auto_continue_playback")
        /** 手动切歌 / 自动续播切曲时的 crossfade 总时长（毫秒）；与 Apple Music 一致为 1–12 整秒。 */
        private val TRACK_CROSSFADE_DURATION_MS = intPreferencesKey("track_crossfade_duration_ms")
        const val MIN_TRACK_CROSSFADE_DURATION_SECONDS = 1
        const val MAX_TRACK_CROSSFADE_DURATION_SECONDS = 12
        const val DEFAULT_TRACK_CROSSFADE_DURATION_SECONDS = 3
        const val MIN_TRACK_CROSSFADE_DURATION_MS = MIN_TRACK_CROSSFADE_DURATION_SECONDS * 1000
        const val MAX_TRACK_CROSSFADE_DURATION_MS = MAX_TRACK_CROSSFADE_DURATION_SECONDS * 1000
        const val DEFAULT_TRACK_CROSSFADE_DURATION_MS = DEFAULT_TRACK_CROSSFADE_DURATION_SECONDS * 1000

        private val BGM_VOLUME_PERCENT = intPreferencesKey("bgm_volume_percent")
        const val MIN_BGM_VOLUME_PERCENT = 0
        const val MAX_BGM_VOLUME_PERCENT = 30
        const val DEFAULT_BGM_VOLUME_PERCENT = 15

        fun clampBgmVolumePercent(raw: Int?): Int =
            (raw ?: DEFAULT_BGM_VOLUME_PERCENT).coerceIn(MIN_BGM_VOLUME_PERCENT, MAX_BGM_VOLUME_PERCENT)

        /** 将任意毫秒值归一为 [MIN_TRACK_CROSSFADE_DURATION_SECONDS]–[MAX_TRACK_CROSSFADE_DURATION_SECONDS] 整秒。 */
        fun normalizeTrackCrossfadeDurationMs(ms: Int): Int {
            val seconds = ((ms.coerceIn(MIN_TRACK_CROSSFADE_DURATION_MS, MAX_TRACK_CROSSFADE_DURATION_MS) + 500) / 1000)
                .coerceIn(MIN_TRACK_CROSSFADE_DURATION_SECONDS, MAX_TRACK_CROSSFADE_DURATION_SECONDS)
            return seconds * 1000
        }

        fun trackCrossfadeDurationLabel(seconds: Int): String {
            val normalized = seconds.coerceIn(MIN_TRACK_CROSSFADE_DURATION_SECONDS, MAX_TRACK_CROSSFADE_DURATION_SECONDS)
            return if (normalized == DEFAULT_TRACK_CROSSFADE_DURATION_SECONDS) {
                "标准（${normalized} 秒）"
            } else {
                "${normalized} 秒"
            }
        }

        fun trackCrossfadeDurationSecondsFromMs(ms: Int): Int =
            (ms / 1000).coerceIn(MIN_TRACK_CROSSFADE_DURATION_SECONDS, MAX_TRACK_CROSSFADE_DURATION_SECONDS)

        /** 读盘：迁移完成后仅存整秒毫秒，只做范围钳制。 */
        internal fun readTrackCrossfadeDurationMs(storedMs: Int?): Int =
            (storedMs ?: DEFAULT_TRACK_CROSSFADE_DURATION_MS)
                .coerceIn(MIN_TRACK_CROSSFADE_DURATION_MS, MAX_TRACK_CROSSFADE_DURATION_MS)

        private val TRACK_CROSSFADE_WHOLE_SECONDS_MIGRATION_V1_DONE =
            booleanPreferencesKey("track_crossfade_whole_seconds_migration_v1_done")
        private val TTS_ENGINE = stringPreferencesKey("tts_engine")

        /** 历史存盘值，导入/迁移时归一为 [TTS_ENGINE_SYSTEM] */
        const val TTS_ENGINE_AUTO = "auto"
        /** 端侧播客语音合成唯一路径：Android 系统 TTS（与系统「文字转语音」设置一致） */
        const val TTS_ENGINE_SYSTEM = "system"

        private val HARDWARE_AAC_ENCODING = booleanPreferencesKey("hardware_aac_encoding")
    }

    val defaultStyle: Flow<String> = context.podcastSettingsDataStore.data.map { it[DEFAULT_STYLE] ?: "single_narration" }
    val progressMemoryEnabled: Flow<Boolean> = context.podcastSettingsDataStore.data.map { it[PROGRESS_MEMORY_ENABLED] ?: true }
    /** 当前播客播放完毕后是否自动续播下一首；默认开，关闭后播完即停。 */
    val autoContinuePlayback: Flow<Boolean> = context.podcastSettingsDataStore.data.map { it[AUTO_CONTINUE_PLAYBACK] ?: true }
    val trackCrossfadeDurationMs: Flow<Int> = context.podcastSettingsDataStore.data.map {
        readTrackCrossfadeDurationMs(it[TRACK_CROSSFADE_DURATION_MS])
    }
    val bgmVolumePercent: Flow<Int> = context.podcastSettingsDataStore.data.map {
        clampBgmVolumePercent(it[BGM_VOLUME_PERCENT])
    }
    val scriptLengthTier: Flow<String> = context.podcastSettingsDataStore.data.map { it[SCRIPT_LENGTH_TIER] ?: "standard" }
    val articleScriptLengthTier: Flow<String> = context.podcastSettingsDataStore.data.map { it[ARTICLE_SCRIPT_LENGTH_TIER] ?: it[SCRIPT_LENGTH_TIER] ?: "standard" }
    val dailyScriptLengthTier: Flow<String> = context.podcastSettingsDataStore.data.map { it[DAILY_SCRIPT_LENGTH_TIER] ?: it[SCRIPT_LENGTH_TIER] ?: "standard" }
    val topicScriptLengthTier: Flow<String> = context.podcastSettingsDataStore.data.map { it[TOPIC_SCRIPT_LENGTH_TIER] ?: it[SCRIPT_LENGTH_TIER] ?: "standard" }
    val selectedVoiceId: Flow<String> = context.podcastSettingsDataStore.data.map { it[VOICE_ID] ?: "M1" }
    /** 双人播客主持人音色 id（一男一女中的男声，默认 "M1"） */
    val dualHostVoiceId: Flow<String> = context.podcastSettingsDataStore.data.map { it[DUAL_HOST_VOICE_ID] ?: "M1" }
    /** 双人播客嘉宾音色 id（一男一女中的女声，默认 "F1"） */
    val dualGuestVoiceId: Flow<String> = context.podcastSettingsDataStore.data.map { it[DUAL_GUEST_VOICE_ID] ?: "F1" }
    val playbackSpeed: Flow<Float> = context.podcastSettingsDataStore.data.map { it[PLAYBACK_SPEED] ?: 1.0f }
    val audioFormat: Flow<String> = context.podcastSettingsDataStore.data.map { it[AUDIO_FORMAT] ?: "m4a" }
    /**
     * 端侧播客管线中的语音合成固定为 Android 系统 TTS（与系统 TTS 引擎/语言包一致）。
     * 云端双人/单人火山播客不受此项影响。
     */
    val ttsEngine: Flow<String> = context.podcastSettingsDataStore.data.map { TTS_ENGINE_SYSTEM }

    /** 系统 TTS 播客 M4A：优先高通硬件 AAC（双声道）；默认开启。 */
    val hardwareAacEncodingEnabled: Flow<Boolean> =
        context.podcastSettingsDataStore.data.map { it[HARDWARE_AAC_ENCODING] ?: false }

    suspend fun setDefaultStyle(v: String) {
        context.podcastSettingsDataStore.edit { it[DEFAULT_STYLE] = v }
    }

    suspend fun setScriptLengthTier(v: String) {
        context.podcastSettingsDataStore.edit { it[SCRIPT_LENGTH_TIER] = v }
    }

    suspend fun setArticleScriptLengthTier(v: String) {
        context.podcastSettingsDataStore.edit { it[ARTICLE_SCRIPT_LENGTH_TIER] = v }
    }

    suspend fun setDailyScriptLengthTier(v: String) {
        context.podcastSettingsDataStore.edit { it[DAILY_SCRIPT_LENGTH_TIER] = v }
    }

    suspend fun setTopicScriptLengthTier(v: String) {
        context.podcastSettingsDataStore.edit { it[TOPIC_SCRIPT_LENGTH_TIER] = v }
    }

    suspend fun setSelectedVoiceId(v: String) {
        context.podcastSettingsDataStore.edit { it[VOICE_ID] = v }
    }

    suspend fun setDualHostVoiceId(v: String) {
        context.podcastSettingsDataStore.edit { it[DUAL_HOST_VOICE_ID] = v }
    }

    suspend fun setDualGuestVoiceId(v: String) {
        context.podcastSettingsDataStore.edit { it[DUAL_GUEST_VOICE_ID] = v }
    }

    suspend fun setPlaybackSpeed(v: Float) {
        context.podcastSettingsDataStore.edit { it[PLAYBACK_SPEED] = v }
    }

    suspend fun setAudioFormat(v: String) {
        context.podcastSettingsDataStore.edit { it[AUDIO_FORMAT] = v }
    }

    suspend fun setProgressMemoryEnabled(enabled: Boolean) {
        context.podcastSettingsDataStore.edit { it[PROGRESS_MEMORY_ENABLED] = enabled }
    }

    suspend fun setAutoContinuePlayback(enabled: Boolean) {
        context.podcastSettingsDataStore.edit { it[AUTO_CONTINUE_PLAYBACK] = enabled }
    }

    suspend fun setTrackCrossfadeDurationMs(ms: Int) {
        context.podcastSettingsDataStore.edit {
            it[TRACK_CROSSFADE_DURATION_MS] = normalizeTrackCrossfadeDurationMs(ms)
        }
    }

    suspend fun setTrackCrossfadeDurationSeconds(seconds: Int) {
        setTrackCrossfadeDurationMs(seconds * 1000)
    }

    suspend fun setBgmVolumePercent(percent: Int) {
        context.podcastSettingsDataStore.edit {
            it[BGM_VOLUME_PERCENT] = clampBgmVolumePercent(percent)
        }
    }

    suspend fun needsV14807SettingsMigration(): Boolean {
        val prefs = context.podcastSettingsDataStore.data.first()
        val tts = prefs[TTS_ENGINE]
        return prefs[TRACK_CROSSFADE_WHOLE_SECONDS_MIGRATION_V1_DONE] != true ||
            (tts != null && tts != TTS_ENGINE_SYSTEM)
    }

    /** 升级后一次性将历史毫秒值写回为 1–12 整秒（幂等）。 */
    suspend fun migrateTrackCrossfadeDurationToWholeSecondsIfNeeded() {
        context.podcastSettingsDataStore.edit { prefs ->
            if (prefs[TRACK_CROSSFADE_WHOLE_SECONDS_MIGRATION_V1_DONE] == true) return@edit
            val raw = prefs[TRACK_CROSSFADE_DURATION_MS] ?: DEFAULT_TRACK_CROSSFADE_DURATION_MS
            prefs[TRACK_CROSSFADE_DURATION_MS] = normalizeTrackCrossfadeDurationMs(raw)
            prefs[TRACK_CROSSFADE_WHOLE_SECONDS_MIGRATION_V1_DONE] = true
        }
    }

    suspend fun setTtsEngine(@Suppress("UNUSED_PARAMETER") engine: String) {
        context.podcastSettingsDataStore.edit { it[TTS_ENGINE] = TTS_ENGINE_SYSTEM }
    }

    /** 升级后一次性将存盘 `tts_engine` 规范为系统 TTS（幂等）。 */
    suspend fun normalizePodcastTtsToSystemOnly() {
        context.podcastSettingsDataStore.edit { it[TTS_ENGINE] = TTS_ENGINE_SYSTEM }
    }

    suspend fun setHardwareAacEncodingEnabled(enabled: Boolean) {
        context.podcastSettingsDataStore.edit { it[HARDWARE_AAC_ENCODING] = enabled }
    }
}
