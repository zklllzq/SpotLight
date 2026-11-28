package com.xmankevin.lightspot.ui.shell

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Activity 宿主（[com.xmankevin.lightspot.MainActivity]）的壳层状态：HDR 显示开关、全局面板里「恢复隐藏标签」。宿主只订本 VM，不直读 [AppContainer]。
 */
class ShellHostViewModel(
    private val topicClassificationDataStore: TopicClassificationDataStore,
    hdrDisplaySettingsDataStore: HdrDisplaySettingsDataStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    val hdrDisplayEnabled: StateFlow<Boolean> = hdrDisplaySettingsDataStore.hdrDisplayEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun unhideHiddenTag(tag: String) {
        viewModelScope.launch(ioDispatcher) {
            try {
                topicClassificationDataStore.removeHiddenTag(tag)
            } catch (e: Exception) {
                Log.e("TopicClassification", "恢复隐藏标签失败", e)
            }
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ShellHostViewModel(
                        topicClassificationDataStore = AppContainer.topicClassificationDataStore,
                        hdrDisplaySettingsDataStore = AppContainer.hdrDisplaySettingsDataStore,
                    ) as T
            }
    }
}
