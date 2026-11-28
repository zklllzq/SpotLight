package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 首页「选择标签」面板入口：先解析关注/提及/隐藏输入，再经 [PanelCoordinatorViewModel.showTagSelection] 打开。
 * 搜索框加标签与卡片挑标签共用同一条打开链，只有确认后的落点不同；空文案的判定留给调用方。
 */
internal class HomeTagPanelOpener(
    private val scope: CoroutineScope,
    private val panel: PanelCoordinatorViewModel,
) {
    /** [plainTags] 非空：AI 分类未完成/关闭，面板只列这些标签（无主题区）。 */
    fun openMultiSelect(
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
        plainTags: List<String>?,
        onCancel: () -> Unit,
        onConfirm: (combined: String) -> Unit,
    ) {
        scope.launch {
            val (mention, panelHiddenTags) = TopicTagSelectionRepository.resolveTagSelectionFollowInputsForOpen(scope)
            panel.showTagSelection(
                tagToTopic = tagToTopic,
                customTopics = customTopics,
                tagMentionCounts = mention,
                hiddenTags = panelHiddenTags,
                plainTags = plainTags,
                singleSelect = false,
                onConfirm = onConfirm,
                onCancel = onCancel,
            )
        }
    }
}
