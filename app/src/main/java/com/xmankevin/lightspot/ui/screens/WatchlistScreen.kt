package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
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
fun WatchlistScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    viewModel: WatchlistViewModel = viewModel(factory = WatchlistViewModel.Factory()),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val list = entries.values.sortedByDescending { it.lastHitAt }
    val analysis by viewModel.analysisLines.collectAsStateWithLifecycle()
    val resolvedListState = listState

    SettingsSubpageLazyScaffold(
        title = "关注对象",
        onBack = onBack,
        listState = resolvedListState,
        modifier = Modifier.testTag("watchlist_screen"),
        listModifier = Modifier.testTag("watchlist_list"),
        backToTopCliId = "list.top.watchlist",
        backToTopItemSizeLedgerKey = analysis.isNotEmpty() to list.isEmpty(),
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
                        text = "暂无关注对象，可在主题页将对象加入关注对象列表。",
                        icon = Icons.Default.Security,
                    )
                }
            }
        } else {
            if (analysis.isNotEmpty()) {
                item(key = "watchlist_analysis") {
                    UnifiedInsightCard(
                        title = "关注对象动态",
                        body = analysis.joinToString("\n"),
                    )
                }
            }
            items(list, key = { it.id }) { entry ->
                UnifiedInsightCard(
                    title = entry.name,
                    body = "类型：${entry.type}  阈值：${entry.alertThreshold}",
                )
            }
        }
    }
}
