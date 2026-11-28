package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheMode
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheSettingsDataStore
import com.xmankevin.lightspot.data.prefs.DebugAdaptiveSettingsDataStore
import com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore
import com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 更多设置页 ViewModel：Screen 只订本 VM，不直读 [AppContainer]。
 * Activity 级作用域（横屏切换子页不丢状态）。
 */
class MoreSettingsViewModel(
    private val articleAutoCacheSettingsDataStore: ArticleAutoCacheSettingsDataStore,
    private val hdrDisplaySettingsDataStore: HdrDisplaySettingsDataStore,
    private val debugAdaptiveSettingsDataStore: DebugAdaptiveSettingsDataStore,
    private val hdrCapabilitiesRepository: HdrCapabilitiesRepository,
    private val feedRepository: FeedRepository,
) : ViewModel() {

    val articleAutoCacheMode: StateFlow<ArticleAutoCacheMode> =
        articleAutoCacheSettingsDataStore.articleAutoCacheMode
            .stateIn(viewModelScope, SharingStarted.Eagerly, ArticleAutoCacheMode.OFF)

    val hdrDisplayEnabled: StateFlow<Boolean> = hdrDisplaySettingsDataStore.hdrDisplayEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val forceCandybarLandscapeUi: StateFlow<Boolean> =
        debugAdaptiveSettingsDataStore.forceCandybarLandscapeUi
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isHdrCapable: Boolean = hdrCapabilitiesRepository.isHdrCapable()

    fun setArticleAutoCacheMode(mode: ArticleAutoCacheMode, onDone: () -> Unit) {
        viewModelScope.launch {
            articleAutoCacheSettingsDataStore.setArticleAutoCacheMode(mode)
            onDone()
        }
    }

    suspend fun getCachedFeedItems() = feedRepository.getCachedOnly()

    fun setHdrDisplayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            hdrDisplaySettingsDataStore.setHdrDisplayEnabled(enabled)
        }
    }

    fun setForceCandybarLandscapeUi(enabled: Boolean) {
        viewModelScope.launch {
            debugAdaptiveSettingsDataStore.setForceCandybarLandscapeUi(enabled)
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MoreSettingsViewModel(
                        articleAutoCacheSettingsDataStore = AppContainer.articleAutoCacheSettingsDataStore,
                        hdrDisplaySettingsDataStore = AppContainer.hdrDisplaySettingsDataStore,
                        debugAdaptiveSettingsDataStore = AppContainer.debugAdaptiveSettingsDataStore,
                        hdrCapabilitiesRepository = AppContainer.hdrCapabilitiesRepository,
                        feedRepository = AppContainer.feedRepository,
                    ) as T
            }
    }
}
