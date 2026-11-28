package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.data.source.ResolvedSubscription
import com.xmankevin.lightspot.data.source.renameSubscribedSourceOnCachedItems
import com.xmankevin.lightspot.data.source.resolveNewSubscription
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * RSS 设置页 ViewModel：Screen 只订本 VM，不直读 [AppContainer]。
 * Activity 级作用域（横屏切换子页不丢状态）。
 */
class RssSettingsViewModel(
    private val rssSourceDataStore: RssSourceDataStore,
    private val feedRepository: FeedRepository,
) : ViewModel() {

    val sources: StateFlow<List<FeedSource>> = rssSourceDataStore.sources
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun addSource(url: String, name: String, onDone: () -> Unit) {
        viewModelScope.launch {
            rssSourceDataStore.addSource(url, name)
            onDone()
        }
    }

    fun removeSource(originalIndex: Int, onDone: () -> Unit) {
        viewModelScope.launch {
            rssSourceDataStore.removeSource(originalIndex)
            feedRepository.reconcileUnsubscribedFeedCache()
            onDone()
        }
    }

    fun updateSource(originalIndex: Int, url: String, name: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val previous = rssSourceDataStore.getSources().getOrNull(originalIndex)
            rssSourceDataStore.updateSource(originalIndex, url, name)
            onDone()
            if (previous != null && (previous.name != name || previous.url != url)) {
                feedRepository.renameSubscribedSourceOnCachedItems(
                    previous = previous,
                    updated = FeedSource(url, name),
                )
            }
        }
    }

    suspend fun resolveNewSubscription(rawUrl: String): ResolvedSubscription? =
        feedRepository.resolveNewSubscription(rawUrl)

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RssSettingsViewModel(
                        rssSourceDataStore = AppContainer.rssSourceDataStore,
                        feedRepository = AppContainer.feedRepository,
                    ) as T
            }
    }
}
