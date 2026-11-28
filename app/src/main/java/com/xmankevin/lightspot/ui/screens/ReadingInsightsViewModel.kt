package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.llm.orchestration.InsightCapabilityCoordinator
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReadingInsightsViewModelDependencies(
    val snapshots: ReadingInsightsDataStore,
    val topics: TopicClassificationDataStore,
    val favorites: FavoriteAutoSummaryDataStore,
    val insight: InsightCapabilityCoordinator,
)

/** 阅读洞察页 ViewModel：Screen 只订本 VM，依赖从 Factory 注入。 */
class ReadingInsightsViewModel(
    private val deps: ReadingInsightsViewModelDependencies,
) : ViewModel() {

    val snapshots: StateFlow<List<ReadingInsightSnapshot>> =
        deps.snapshots.snapshotsFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val topics = deps.topics.getCustomTopics().toList()
                .ifEmpty { deps.topics.getTagToTopic().values.distinct() }
            val highlights = deps.favorites.getAll().values
                .map { it.oneLineSummary }
                .filter { it.isNotBlank() }
                .take(8)
            runCatching {
                deps.insight.refreshReadingInsights(highlights, topics)
            }
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ReadingInsightsViewModel(
                        ReadingInsightsViewModelDependencies(
                            snapshots = AppContainer.readingInsightsDataStore,
                            topics = AppContainer.topicClassificationDataStore,
                            favorites = AppContainer.favoriteAutoSummaryDataStore,
                            insight = AppContainer.insightCapabilityCoordinator,
                        ),
                    ) as T
            }
    }
}
