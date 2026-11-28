package com.xmankevin.lightspot.ui.business.panel

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestion
import com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestionPolicy
import com.xmankevin.lightspot.ui.unified.UnifiedDeferredTagFlow
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal const val HomeHeapRenameSuggestCliPrefix = "home.heap.rename.suggest."
internal const val PanelHeapRenameSuggestCliPrefix = "panel.heap.rename.suggest."

/** 分组标签上的更名。选词函数在弹窗首帧之后才调用。 */
data class HeapRenameRequest(
    val heapId: String,
    val currentTitle: String,
    /** 每次点「更名」加一。取消后同一层弹窗不会自己再打开，靠这个把弹窗重新挂上。 */
    val nonce: Int,
    val loadSuggestions: () -> List<HeapRenameSuggestion>,
)

/**
 * 更换分组名称。分组标签和议题目录的更名都预填当前组名。
 * 选词在首帧之后放到 [suggestionDispatcher] 上算。
 * 加载标签和结果标签按序号在统一标签流里拉伸、换行，并替换圆点和文字。
 * 点标签只替换输入，保存仍走原来的更换分组。
 * 弹窗走统一弹窗，盖在议题目录面板上时由面板里的统一弹窗宿主抬到面板之上。
 */
@Composable
fun HeapRenameDialog(
    initialName: String,
    fieldCliId: String,
    loadSuggestions: (() -> List<HeapRenameSuggestion>)?,
    suggestionCliPrefix: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
    suggestionDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var suggestions by remember(loadSuggestions) { mutableStateOf<List<HeapRenameSuggestion>?>(null) }
    LaunchedEffect(loadSuggestions) {
        val load = loadSuggestions ?: return@LaunchedEffect
        suggestions = null
        withFrameNanos { }
        val loaded = withContext(suggestionDispatcher) { load() }
        if (isActive) suggestions = loaded
    }
    UnifiedDialog(
        onDismissRequest = onDismiss,
        title = "更换分组名称",
        confirmText = "保存",
        onConfirm = {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty()) onSave(trimmed)
        },
    ) {
        Column(Modifier.fillMaxWidth()) {
            UnifiedFormField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "分组名称",
                leadingIcon = Icons.Default.Edit,
                elevated = false,
                cliId = fieldCliId,
            )
            if (loadSuggestions != null) {
                UnifiedSectionLabel(
                    text = "推荐名称",
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    isFirstSection = false,
                )
                UnifiedDeferredTagFlow(
                    items = suggestions,
                    loadingCount = HeapRenameSuggestionPolicy.Limit,
                    modifier = Modifier.fillMaxWidth(),
                ) { suggestion, tagModifier ->
                    val trimmed = name.trim()
                    UnifiedTag(
                        text = suggestion.text,
                        modifier = tagModifier,
                        size = UnifiedTagSize.Large,
                        selected = suggestion.text == trimmed,
                        leadingIcon = if (suggestion.existingGroup) Icons.Outlined.Folder else null,
                        onClick = { name = suggestion.text },
                        cliId = suggestionCliPrefix + suggestion.text,
                    )
                }
            }
        }
    }
}
