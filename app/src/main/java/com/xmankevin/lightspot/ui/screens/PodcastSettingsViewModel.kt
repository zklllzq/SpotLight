package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PodcastPersonalizationState(
    val articleScriptLengthTier: String = "standard",
    val dailyScriptLengthTier: String = "standard",
    val topicScriptLengthTier: String = "standard",
    val playbackSpeed: Float = 1.0f,
    val progressMemoryEnabled: Boolean = true,
    val autoContinuePlayback: Boolean = true,
    val trackCrossfadeDurationMs: Int = PodcastSettingsDataStore.DEFAULT_TRACK_CROSSFADE_DURATION_MS,
    val bgmVolumePercent: Int = PodcastSettingsDataStore.DEFAULT_BGM_VOLUME_PERCENT,
    val articleScriptMenuExpanded: Boolean = false,
    val dailyScriptMenuExpanded: Boolean = false,
    val topicScriptMenuExpanded: Boolean = false,
    val speedMenuExpanded: Boolean = false,
    val podcastDualHostVoice: String = "female",
    val podcastDualGuestVoice: String = "male",
    val podcastDualVoicePairMenuExpanded: Boolean = false,
    val hardwareAacEncodingEnabled: Boolean = false,
    val podcastDeepSeekCloudDisplayName: String =
        CloudModelResolver.displayNameForCapability(AiCapability.PODCAST),
)

data class PodcastSettingsViewModelDependencies(
    val settings: PodcastSettingsDataStore,
    val onDeviceLlm: OnDeviceLlmDataStore,
)

class PodcastSettingsViewModel(
    private val deps: PodcastSettingsViewModelDependencies,
) : ViewModel() {
    private val dataStore = deps.settings
    private val onDeviceLlmDataStore = deps.onDeviceLlm

    private val _state = MutableStateFlow(PodcastPersonalizationState())
    val state: StateFlow<PodcastPersonalizationState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            dataStore.articleScriptLengthTier.collect { v -> _state.update { it.copy(articleScriptLengthTier = v) } }
        }
        viewModelScope.launch {
            dataStore.dailyScriptLengthTier.collect { v -> _state.update { it.copy(dailyScriptLengthTier = v) } }
        }
        viewModelScope.launch {
            dataStore.topicScriptLengthTier.collect { v -> _state.update { it.copy(topicScriptLengthTier = v) } }
        }
        viewModelScope.launch {
            dataStore.playbackSpeed.collect { v -> _state.update { it.copy(playbackSpeed = v) } }
        }
        viewModelScope.launch {
            dataStore.progressMemoryEnabled.collect { v -> _state.update { it.copy(progressMemoryEnabled = v) } }
        }
        viewModelScope.launch {
            dataStore.autoContinuePlayback.collect { v -> _state.update { it.copy(autoContinuePlayback = v) } }
        }
        viewModelScope.launch {
            dataStore.trackCrossfadeDurationMs.collect { v -> _state.update { it.copy(trackCrossfadeDurationMs = v) } }
        }
        viewModelScope.launch {
            dataStore.bgmVolumePercent.collect { v -> _state.update { it.copy(bgmVolumePercent = v) } }
        }
        viewModelScope.launch {
            onDeviceLlmDataStore.podcastDualHostVoice.collect { v -> _state.update { it.copy(podcastDualHostVoice = v) } }
        }
        viewModelScope.launch {
            onDeviceLlmDataStore.podcastDualGuestVoice.collect { v -> _state.update { it.copy(podcastDualGuestVoice = v) } }
        }
        viewModelScope.launch { normalizeDualVoicePairIfNeeded() }
        viewModelScope.launch {
            dataStore.hardwareAacEncodingEnabled.collect { v -> _state.update { it.copy(hardwareAacEncodingEnabled = v) } }
        }
        viewModelScope.launch {
            onDeviceLlmDataStore.cloudModelForCapability(AiCapability.PODCAST).collect { override ->
                _state.update {
                    it.copy(
                        podcastDeepSeekCloudDisplayName = CloudModelResolver.displayNameForCapability(
                            AiCapability.PODCAST,
                            override,
                        ),
                    )
                }
            }
        }
    }

    fun setArticleScriptLengthTier(v: String) {
        viewModelScope.launch { dataStore.setArticleScriptLengthTier(v) }
    }

    fun setDailyScriptLengthTier(v: String) {
        viewModelScope.launch { dataStore.setDailyScriptLengthTier(v) }
    }

    fun setTopicScriptLengthTier(v: String) {
        viewModelScope.launch { dataStore.setTopicScriptLengthTier(v) }
    }

    fun setPlaybackSpeed(v: Float) {
        viewModelScope.launch { dataStore.setPlaybackSpeed(v) }
    }

    fun setProgressMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStore.setProgressMemoryEnabled(enabled) }
    }

    fun setAutoContinuePlayback(enabled: Boolean) {
        viewModelScope.launch { dataStore.setAutoContinuePlayback(enabled) }
    }

    fun setTrackCrossfadeDurationSeconds(seconds: Int) {
        viewModelScope.launch { dataStore.setTrackCrossfadeDurationSeconds(seconds) }
    }

    fun setBgmVolumePercent(percent: Int) {
        viewModelScope.launch { dataStore.setBgmVolumePercent(percent) }
    }

    /** 双人播报固定一男一女：设主持人则嘉宾自动取相反性别。 */
    fun setPodcastDualVoicePair(hostVoice: String) {
        val guestVoice = if (hostVoice == "female") "male" else "female"
        viewModelScope.launch {
            onDeviceLlmDataStore.setPodcastDualHostVoice(hostVoice)
            onDeviceLlmDataStore.setPodcastDualGuestVoice(guestVoice)
        }
    }

    private suspend fun normalizeDualVoicePairIfNeeded() {
        val host = onDeviceLlmDataStore.podcastDualHostVoice.first()
        val guest = onDeviceLlmDataStore.podcastDualGuestVoice.first()
        if (host == guest) {
            setPodcastDualVoicePair(host)
        }
    }

    fun setHardwareAacEncodingEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStore.setHardwareAacEncodingEnabled(enabled) }
    }

    fun toggleArticleScriptMenu() {
        _state.update { it.copy(articleScriptMenuExpanded = !it.articleScriptMenuExpanded) }
    }

    fun toggleDailyScriptMenu() {
        _state.update { it.copy(dailyScriptMenuExpanded = !it.dailyScriptMenuExpanded) }
    }

    fun toggleTopicScriptMenu() {
        _state.update { it.copy(topicScriptMenuExpanded = !it.topicScriptMenuExpanded) }
    }

    fun toggleSpeedMenu() {
        _state.update { it.copy(speedMenuExpanded = !it.speedMenuExpanded) }
    }

    fun togglePodcastDualVoicePairMenu() {
        _state.update { it.copy(podcastDualVoicePairMenuExpanded = !it.podcastDualVoicePairMenuExpanded) }
    }

    fun dismissMenu() {
        _state.update {
            it.copy(
                articleScriptMenuExpanded = false,
                dailyScriptMenuExpanded = false,
                topicScriptMenuExpanded = false,
                speedMenuExpanded = false,
                podcastDualVoicePairMenuExpanded = false,
            )
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    PodcastSettingsViewModel(
                        PodcastSettingsViewModelDependencies(
                            settings = AppContainer.podcastSettingsDataStore,
                            onDeviceLlm = AppContainer.onDeviceLlmDataStore,
                        ),
                    ) as T
            }
    }
}
