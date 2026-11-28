package com.xmankevin.lightspot.ui.screens
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.business.UnifiedCompareCard
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.business.UnifiedTimelineCard

@Composable
fun ReadingInsightsScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    viewModel: ReadingInsightsViewModel = viewModel(factory = ReadingInsightsViewModel.Factory()),
) {
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val resolvedListState = listState

    SettingsSubpageLazyScaffold(
        title = "阅读洞察",
        onBack = onBack,
        listState = resolvedListState,
        modifier = Modifier.testTag("reading_insights_screen"),
        listModifier = Modifier.testTag("reading_insights_list"),
        backToTopCliId = "list.top.reading_insights",
        backToTopItemSizeLedgerKey = snapshots.isEmpty(),
    ) {
        if (snapshots.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight()
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedEmptyState(
                        text = "暂无认知快照，持续阅读后会自动生成。",
                        icon = Icons.ReadingInsights,
                    )
                }
            }
        } else {
            itemsIndexed(
                snapshots,
                key = { index, snapshot -> "snapshot_${snapshot.periodLabel}_$index" },
            ) { _, snapshot ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    UnifiedTimelineCard(
                        title = "${snapshot.periodLabel} 关注主题",
                        timeline = snapshot.focusTopics.ifEmpty { listOf("暂无") }
                    )
                    UnifiedCompareCard(
                        title = "兴趣漂移与盲点",
                        consensus = snapshot.suggestions,
                        disagreements = snapshot.driftTopics,
                        unknowns = snapshot.blindSpots
                    )
                }
            }
        }
    }
}
