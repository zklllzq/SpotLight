package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.data.llm.questionbox.QuestionBoxRunner
import com.xmankevin.lightspot.data.prefs.QuestionBoxDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class QuestionBoxRefreshOutcome {
    data object Updated : QuestionBoxRefreshOutcome()
    data object Failed : QuestionBoxRefreshOutcome()
}

/** 问题盒子页 ViewModel：Screen 只订本 VM，不直读 [AppContainer]。 */
class QuestionBoxViewModel(
    private val questionBoxDataStore: QuestionBoxDataStore,
    private val questionBox: QuestionBoxRunner,
) : ViewModel() {

    val entries: StateFlow<Map<String, QuestionBoxEntry>> =
        questionBoxDataStore.allEntriesFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    fun delete(entry: QuestionBoxEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            questionBoxDataStore.remove(entry.id)
        }
    }

    fun refreshAll(list: List<QuestionBoxEntry>, onDone: (QuestionBoxRefreshOutcome) -> Unit) {
        if (_refreshing.value || list.isEmpty()) return
        _refreshing.value = true
        viewModelScope.launch {
            val questions = list.map { it.question }
            val updates = withContext(Dispatchers.IO) {
                questionBox.refreshQuestionBox(questions).getOrNull()
            }
            if (updates != null) {
                withContext(Dispatchers.IO) {
                    list.zip(updates).forEach { (entry, update) ->
                        questionBoxDataStore.upsert(
                            entry.copy(
                                latestUpdate = update,
                                lastUpdatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
                onDone(QuestionBoxRefreshOutcome.Updated)
            } else {
                onDone(QuestionBoxRefreshOutcome.Failed)
            }
            _refreshing.value = false
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    QuestionBoxViewModel(
                        questionBoxDataStore = AppContainer.questionBoxDataStore,
                        questionBox = AppContainer.aiRunners.questionBox,
                    ) as T
            }
    }
}
