package com.xmankevin.lightspot.ui.screens

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.CloudInferenceDebugMode
import com.xmankevin.lightspot.data.prefs.DebugArticleImageFailureStore
import com.xmankevin.lightspot.data.prefs.DebugRefreshPreview
import com.xmankevin.lightspot.data.prefs.DebugRefreshPreviewStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastCloudStrategyStore
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 调试页状态。只编进调试包，正式包没有这个类。 */
internal class DebugSettingsViewModel private constructor(
    private val store: DebugRefreshPreviewStore,
    private val llmEngine: LlmEngineOperations,
    private val podcastStrategy: PodcastCloudStrategyStore,
    private val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    private val appContext: Context,
) : ViewModel() {

    val debugPullPreview: StateFlow<DebugRefreshPreview> =
        store.pullPreview.stateIn(viewModelScope, SharingStarted.Eagerly, DebugRefreshPreview.OFF)

    val debugAutoPreview: StateFlow<DebugRefreshPreview> =
        store.autoPreview.stateIn(viewModelScope, SharingStarted.Eagerly, DebugRefreshPreview.OFF)

    val debugResumeRehearsal: StateFlow<Boolean> =
        store.resumeRehearsal.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDebugPullPreview(mode: DebugRefreshPreview) {
        viewModelScope.launch { store.setPullPreview(mode) }
    }

    fun setDebugAutoPreview(mode: DebugRefreshPreview) {
        viewModelScope.launch { store.setAutoPreview(mode) }
    }

    fun setDebugResumeRehearsal(enabled: Boolean) {
        viewModelScope.launch { store.setResumeRehearsal(enabled) }
    }

    val articleImageForceFailure: StateFlow<Boolean> = DebugArticleImageFailureStore.state(appContext)

    fun setArticleImageForceFailure(enabled: Boolean) {
        DebugArticleImageFailureStore.set(appContext, enabled)
    }

    val cloudInferenceDebugMode: StateFlow<CloudInferenceDebugMode> =
        podcastStrategy.mode.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            CloudInferenceDebugMode.DEEPSEEK_PLUS_DOUBAO,
        )

    val podcastCloudDisplayName: StateFlow<String> =
        onDeviceLlmDataStore.cloudModelForCapability(AiCapability.PODCAST)
            .map { override -> CloudModelResolver.displayNameForCapability(AiCapability.PODCAST, override) }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                CloudModelResolver.displayNameForCapability(AiCapability.PODCAST),
            )

    fun setCloudInferenceDebugMode(mode: CloudInferenceDebugMode) {
        viewModelScope.launch { podcastStrategy.setMode(mode) }
    }

    suspend fun debugOpenClSerialChunkWarmup(): String = llmEngine.debugOpenClSerialChunkWarmup()

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DebugSettingsViewModel(
                        store = DebugRefreshPreviewStore(AppContainer.appContext),
                        llmEngine = LlmEngineOperations(AppContainer.llmTaskRouter),
                        podcastStrategy = PodcastCloudStrategyStore(AppContainer.appContext),
                        onDeviceLlmDataStore = AppContainer.onDeviceLlmDataStore,
                        appContext = AppContainer.appContext,
                    ) as T
            }
    }
}
