package com.xmankevin.lightspot.ui.panel

import com.xmankevin.lightspot.data.model.FeedItem

data class HomeHeapIndexEntry(
    val heapId: String,
    val title: String,
    val count: Int,
    val isAnomaly: Boolean = false,
    val isFollowed: Boolean = false,
    val isUncategorized: Boolean = false,
)

/** 全局面板类型：None 不展示；TagSelection 展示选择主题或标签；InfoSelection 展示选择资讯。 */
sealed class GlobalPanelType {
    data object None : GlobalPanelType()
    data object HiddenTags : GlobalPanelType()
    data class TagSelection(
        val tagToTopic: Map<String, String>,
        val customTopics: Set<String>,
        val tagMentionCounts: Map<String, Int>,
        val hiddenTags: Set<String>,
        /** 非空：AI 分类未完成/关闭，没有主题归属，只列这些标签。 */
        val plainTags: List<String>? = null,
        val singleSelect: Boolean = false,
        val onConfirm: (String) -> Unit,
        val onCancel: () -> Unit,
    ) : GlobalPanelType()
    data class InfoSelection(
        val singleSelect: Boolean = false,
        val onConfirm: (List<FeedItem>) -> Unit,
        val onCancel: () -> Unit,
    ) : GlobalPanelType()
    data class AiInsightScope(
        val articleLinks: List<String>,
        val onOpenArticle: (FeedItem) -> Unit,
        val onCancel: () -> Unit,
    ) : GlobalPanelType()
    data class HeapIndex(
        val items: List<HomeHeapIndexEntry>,
        val onPick: (String) -> Unit,
        val onUnfollow: (String) -> Unit = {},
        val onCancel: () -> Unit,
        val mergeSourceHeapId: String? = null,
        val mergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule> = emptyList(),
        val ignoredSurgeTopics: List<String> = emptyList(),
        val onMergeHere: (String) -> Unit = {},
        val onCancelMerge: (String) -> Unit = {},
        val onCancelIgnore: (String) -> Unit = {},
        val moveSourceHeapId: String? = null,
        val onMoveHere: (String) -> Unit = {},
        /** 更换分组时在标题栏更名：把当前这篇挪进这个新组。返回 false 时弹窗留着。 */
        val onRenameToNewGroup: ((String) -> Boolean)? = null,
        /** 弹窗首帧之后才调用。同步目录时原样保留，不在列表滚动里算。 */
        val loadRenameSuggestions: (() -> List<com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestion>)? = null,
    ) : GlobalPanelType()
}
