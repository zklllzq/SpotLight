package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.BriefDraftEntry
import com.xmankevin.lightspot.data.prefs.BriefBuilderDataStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

data class BriefBuilderViewModelDependencies(
    val briefBuilder: BriefBuilderDataStore,
)

/** 研究简报页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。 */
class BriefBuilderViewModel(
    private val deps: BriefBuilderViewModelDependencies,
) : ViewModel() {

    val entries: StateFlow<Map<String, BriefDraftEntry>> =
        deps.briefBuilder.allEntriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    BriefBuilderViewModel(
                        BriefBuilderViewModelDependencies(
                            briefBuilder = AppContainer.briefBuilderDataStore,
                        ),
                    ) as T
            }
    }
}
