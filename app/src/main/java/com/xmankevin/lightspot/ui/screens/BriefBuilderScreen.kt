package com.xmankevin.lightspot.ui.screens
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.business.UnifiedInsightCard

@Composable
fun BriefBuilderScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    viewModel: BriefBuilderViewModel = viewModel(factory = BriefBuilderViewModel.Factory()),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val list = entries.values.sortedByDescending { it.generatedAt }
    val resolvedListState = listState

    SettingsSubpageLazyScaffold(
        title = "研究简报",
        onBack = onBack,
        listState = resolvedListState,
        modifier = Modifier.testTag("brief_builder_screen"),
        listModifier = Modifier.testTag("brief_builder_list"),
        backToTopCliId = "list.top.brief_builder",
        backToTopItemSizeLedgerKey = list.isEmpty(),
    ) {
        if (list.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight()
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedEmptyState(
                        text = "暂无研究清单，可在主题页或问题盒子触发生成。",
                        icon = Icons.BriefBuilder,
                    )
                }
            }
        } else {
            items(list, key = { it.id }) { entry ->
                UnifiedInsightCard(
                    title = entry.title,
                    body = entry.keyFindings.joinToString("\n").ifBlank { "暂无关键发现" },
                )
            }
        }
    }
}
