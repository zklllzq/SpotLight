package com.xmankevin.lightspot.ui.panel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.flow.Flow

/**
 * 面板所有者的数据源：只订流，不持 AppContainer。装配点 [fromAppContainer] 是 ui/panel 内唯一允许碰 AppContainer 的地方。
 */
class PanelCoordinatorDependencies(
    val feedItems: Flow<List<FeedItem>>,
    val notInterestedLinks: Flow<Set<String>>,
    val readLinks: Flow<Set<String>>,
    val articleInsights: Flow<Map<String, ArticleInsight>>,
    val hiddenTags: Flow<Set<String>?>,
) {
    companion object {
        fun fromAppContainer(): PanelCoordinatorDependencies = PanelCoordinatorDependencies(
            feedItems = AppContainer.feedRepository.cachedItemsFlow(),
            notInterestedLinks = AppContainer.notInterestedDataStore.notInterestedLinksFlow,
            readLinks = AppContainer.readLinksDataStore.readLinks,
            articleInsights = AppContainer.articleInsightDataStore.allEntriesFlow,
            hiddenTags = AppContainer.topicClassificationDataStore.hiddenTags,
        )

        fun factory(deps: () -> PanelCoordinatorDependencies = ::fromAppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
                    PanelCoordinatorViewModel(deps()) as T
            }
    }
}
