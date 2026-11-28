package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.WatchlistEntry
import com.xmankevin.lightspot.data.llm.orchestration.InsightCapabilityCoordinator
import com.xmankevin.lightspot.data.prefs.WatchlistDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WatchlistViewModelDependencies(
    val watchlist: WatchlistDataStore,
    val insight: InsightCapabilityCoordinator,
)

/** 关注对象页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。 */
class WatchlistViewModel(
    private val deps: WatchlistViewModelDependencies,
) : ViewModel() {

    val entries: StateFlow<Map<String, WatchlistEntry>> =
        deps.watchlist.allEntriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _analysisLines = MutableStateFlow<List<String>>(emptyList())
    val analysisLines: StateFlow<List<String>> = _analysisLines.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val names = deps.watchlist.getAll().values.map { it.name }
            _analysisLines.value = runCatching {
                deps.insight.analyzeWatchlist(names)
            }.getOrDefault(emptyList())
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WatchlistViewModel(
                        WatchlistViewModelDependencies(
                            watchlist = AppContainer.watchlistDataStore,
                            insight = AppContainer.insightCapabilityCoordinator,
                        ),
                    ) as T
            }
    }
}
