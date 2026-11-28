package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog

@Composable
fun QuestionBoxScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    viewModel: QuestionBoxViewModel = viewModel(factory = QuestionBoxViewModel.Factory()),
) {
    val context = LocalContext.current
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val list = entries.values.sortedByDescending { it.lastUpdatedAt }
    val resolvedListState = listState
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<QuestionBoxEntry?>(null) }

    fun deleteEntry(entry: QuestionBoxEntry) {
        pendingDelete = entry
    }

    fun refreshAll() {
        if (refreshing || list.isEmpty()) return
        viewModel.refreshAll(list) { outcome ->
            when (outcome) {
                QuestionBoxRefreshOutcome.Updated ->
                    showDisplayToast(context, "问题盒子已更新", Toast.LENGTH_SHORT)
                QuestionBoxRefreshOutcome.Failed ->
                    showDisplayToast(context, "回捞失败，请稍后重试", Toast.LENGTH_SHORT)
            }
        }
    }

    SettingsSubpageLazyScaffold(
        title = "问题盒子",
        onBack = onBack,
        listState = resolvedListState,
        modifier = Modifier.testTag("question_box_screen"),
        listModifier = Modifier.testTag("question_box_list"),
        backToTopCliId = "list.top.question_box",
        actions = {
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 4.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                UnifiedCircleButton(
                    onClick = { refreshAll() },
                    icon = Icons.Default.Refresh,
                    contentDescription = "刷新回捞",
                    cliId = "settings.question.refresh",
                    enabled = list.isNotEmpty(),
                    iconTint = if (list.isNotEmpty())
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        },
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
                        text = "暂无问题，可在文章页使用「加入问题盒子」。",
                        icon = Icons.QuestionBox,
                    )
                }
            }
        } else {
            items(list, key = { it.id }) { entry ->
                QuestionBoxItemCard(
                    entry = entry,
                    onDelete = { deleteEntry(entry) },
                )
            }
        }
    }
    pendingDelete?.let { entry ->
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { pendingDelete = null },
            text = "确定要删除这个问题吗？",
            onConfirm = {
                viewModel.delete(entry)
                pendingDelete = null
                showDisplayToast(context, "已删除：${entry.question.take(20)}", Toast.LENGTH_SHORT)
            },
        )
    }
}

@Composable
private fun QuestionBoxItemCard(
    entry: QuestionBoxEntry,
    onDelete: () -> Unit,
) {
    UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = entry.question,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val updateText = entry.latestUpdate.ifBlank { "等待回捞相关进展⋯" }
                DisplayText(
                    text = updateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            UnifiedCircleButton(
                onClick = onDelete,
                icon = Icons.Default.Delete,
                contentDescription = "删除",
                iconTint = Color(0xFFB00020),
                cliId = "settings.question.delete.${entry.id}",
            )
        }
    }
}
