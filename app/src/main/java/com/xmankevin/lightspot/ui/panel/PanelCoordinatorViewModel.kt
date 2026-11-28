package com.xmankevin.lightspot.ui.panel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Activity-scoped panel data; PanelContent composables consume [PanelCoordinatorUiState] only.
 * 数据订阅由 VM 自己在 init 内完成（[PanelCoordinatorDependencies]），壳层不再用 Composable 副作用喂数据。
 */
class PanelCoordinatorViewModel(
    deps: PanelCoordinatorDependencies? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PanelCoordinatorUiState())
    val uiState: StateFlow<PanelCoordinatorUiState> = _uiState.asStateFlow()

    init {
        if (deps != null) {
            viewModelScope.launch { deps.feedItems.collect { setFeedItems(it) } }
            viewModelScope.launch { deps.notInterestedLinks.collect { setNotInterestedLinks(it) } }
            viewModelScope.launch { deps.readLinks.collect { setReadLinks(it) } }
            viewModelScope.launch { deps.articleInsights.collect { setArticleInsights(it) } }
            viewModelScope.launch { deps.hiddenTags.collect { setHiddenTags(it) } }
        }
    }

    fun setFeedItems(rawItems: List<FeedItem>) {
        _uiState.update { state ->
            state.copy(
                rawFeedItems = rawItems,
                selectableFeedItems = PanelFeedItemsFilter.filterSelectableFeedItems(
                    rawItems = rawItems,
                    notInterestedLinks = state.notInterestedLinks,
                ),
            )
        }
    }

    fun setNotInterestedLinks(links: Set<String>) {
        _uiState.update { state ->
            state.copy(
                notInterestedLinks = links,
                selectableFeedItems = PanelFeedItemsFilter.filterSelectableFeedItems(
                    rawItems = state.rawFeedItems,
                    notInterestedLinks = links,
                ),
            )
        }
    }

    fun setArticleInsights(insights: Map<String, ArticleInsight>) {
        _uiState.update { it.copy(articleInsights = insights) }
    }

    fun setHiddenTags(tags: Set<String>?) {
        _uiState.update { it.copy(hiddenTags = tags) }
    }

    fun setReadLinks(links: Set<String>) {
        _uiState.update { it.copy(readLinks = links) }
    }

    fun insightScopeItems(articleLinks: List<String>): List<FeedItem> =
        PanelFeedItemsFilter.resolveInsightScopeItems(_uiState.value.rawFeedItems, articleLinks)

    fun unhideTag(
        tag: String,
        onHiddenTagsUpdated: suspend (Set<String>) -> Unit,
    ) {
        viewModelScope.launch {
            val current = _uiState.value.hiddenTags ?: return@launch
            val next = current - tag
            onHiddenTagsUpdated(next)
            setHiddenTags(next)
        }
    }

    private val _currentPanel = MutableStateFlow<GlobalPanelType>(GlobalPanelType.None)
    val currentPanel: StateFlow<GlobalPanelType> = _currentPanel.asStateFlow()

    private val _panelDisplayFraction = MutableStateFlow(0f)
    val panelDisplayFraction: StateFlow<Float> = _panelDisplayFraction.asStateFlow()

    fun updatePanelDisplayFraction(fraction: Float) {
        _panelDisplayFraction.value = fraction.coerceIn(0f, 1f)
    }

    fun showTagSelection(
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
        tagMentionCounts: Map<String, Int>,
        hiddenTags: Set<String> = emptySet(),
        plainTags: List<String>? = null,
        singleSelect: Boolean = false,
        onConfirm: (String) -> Unit,
        onCancel: () -> Unit,
    ) {
        _currentPanel.value = GlobalPanelType.TagSelection(
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            tagMentionCounts = tagMentionCounts,
            hiddenTags = hiddenTags,
            plainTags = plainTags,
            singleSelect = singleSelect,
            onConfirm = onConfirm,
            onCancel = onCancel,
        )
    }

    fun showInfoSelection(
        singleSelect: Boolean = false,
        onConfirm: (List<FeedItem>) -> Unit,
        onCancel: () -> Unit,
    ) {
        _currentPanel.value = GlobalPanelType.InfoSelection(
            singleSelect = singleSelect,
            onConfirm = onConfirm,
            onCancel = onCancel,
        )
    }

    fun showAiInsightScope(
        articleLinks: List<String>,
        onOpenArticle: (FeedItem) -> Unit,
        onCancel: () -> Unit,
    ) {
        _currentPanel.value = GlobalPanelType.AiInsightScope(
            articleLinks = articleLinks,
            onOpenArticle = onOpenArticle,
            onCancel = onCancel,
        )
    }

    fun showHiddenTags() {
        _currentPanel.value = GlobalPanelType.HiddenTags
    }

    fun showHeapIndex(
        items: List<HomeHeapIndexEntry>,
        onPick: (String) -> Unit,
        onCancel: () -> Unit,
        onUnfollow: (String) -> Unit = {},
        mergeSourceHeapId: String? = null,
        mergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule> = emptyList(),
        ignoredSurgeTopics: List<String> = emptyList(),
        onMergeHere: (String) -> Unit = {},
        onCancelMerge: (String) -> Unit = {},
        onCancelIgnore: (String) -> Unit = {},
        moveSourceHeapId: String? = null,
        onMoveHere: (String) -> Unit = {},
        onRenameToNewGroup: ((String) -> Boolean)? = null,
        loadRenameSuggestions: (() -> List<com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestion>)? = null,
    ) {
        _currentPanel.value = GlobalPanelType.HeapIndex(
            items = items,
            onPick = onPick,
            onUnfollow = onUnfollow,
            onCancel = onCancel,
            mergeSourceHeapId = mergeSourceHeapId,
            mergeRules = mergeRules,
            ignoredSurgeTopics = ignoredSurgeTopics,
            onMergeHere = onMergeHere,
            onCancelMerge = onCancelMerge,
            onCancelIgnore = onCancelIgnore,
            moveSourceHeapId = moveSourceHeapId,
            onMoveHere = onMoveHere,
            onRenameToNewGroup = onRenameToNewGroup,
            loadRenameSuggestions = loadRenameSuggestions,
        )
    }

    fun syncHeapIndexIfOpen(
        items: List<HomeHeapIndexEntry>,
        mergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>,
        ignoredSurgeTopics: List<String>,
    ) {
        val current = _currentPanel.value as? GlobalPanelType.HeapIndex ?: return
        val idOrderSame = current.items.map { it.heapId } == items.map { it.heapId }
        val freshById = if (idOrderSame) items.associateBy { it.heapId } else emptyMap()
        val nextItems = if (idOrderSame) {
            current.items.map { old -> freshById[old.heapId] ?: old }
        } else {
            items
        }
        if (nextItems == current.items &&
            current.mergeRules == mergeRules &&
            current.ignoredSurgeTopics == ignoredSurgeTopics
        ) {
            return
        }
        _currentPanel.value = current.copy(
            items = nextItems,
            mergeRules = mergeRules,
            ignoredSurgeTopics = ignoredSurgeTopics,
        )
    }

    fun dismiss() {
        _panelDisplayFraction.value = 0f
        _currentPanel.value = GlobalPanelType.None
    }

    private var hostRequestDismiss: (() -> Unit)? = null

    /** 面板宿主登记「带收起动画的关闭」；未登记时 [requestDismiss] 直接 [dismiss]。 */
    fun bindHostRequestDismiss(handler: (() -> Unit)?) {
        hostRequestDismiss = handler
    }

    fun requestDismiss() {
        hostRequestDismiss?.invoke() ?: dismiss()
    }
}

data class PanelCoordinatorUiState(
    val rawFeedItems: List<FeedItem> = emptyList(),
    val notInterestedLinks: Set<String> = emptySet(),
    val readLinks: Set<String> = emptySet(),
    val articleInsights: Map<String, ArticleInsight> = emptyMap(),
    val hiddenTags: Set<String>? = null,
    val selectableFeedItems: List<FeedItem> = emptyList(),
)
