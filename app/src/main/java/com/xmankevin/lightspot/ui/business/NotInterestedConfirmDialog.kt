package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterConfirmButton
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterDismissButton
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.util.display.DisplayTextKind
/** 任意组合均可确认（含全空：走正文默认整理；v14810 优化5）。 */
internal fun notInterestedConfirmEnabled(selectedTypes: Set<NotInterestedReasonType>): Boolean = true

/**
 * 标记「不感兴趣」前的确认弹窗：多选方向 + 可选备注。
 * 输入框 / Large 标签只走统一组件默认，不在弹窗里改颜色或 chrome。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotInterestedConfirmDialog(
    articleTitle: String,
    onDismissRequest: () -> Unit,
    onConfirm: (Set<NotInterestedReasonType>, String) -> Unit,
) {
    var selectedTypes by remember { mutableStateOf(emptySet<NotInterestedReasonType>()) }
    var note by remember { mutableStateOf("") }
    val allTypes = remember {
        listOf(
            NotInterestedReasonType.TOPIC,
            NotInterestedReasonType.CONTENT,
            NotInterestedReasonType.SUBJECT,
            NotInterestedReasonType.FORMAT,
        )
    }

    UnifiedDialog(
        onDismissRequest = onDismissRequest,
        title = "标记为不感兴趣",
        properties = DialogProperties(dismissOnClickOutside = false),
        showDismissButton = false,
        confirmIcon = Icons.Default.Check,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = displayCopyForUi(articleTitle, DisplayTextKind.Title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "可选择不感兴趣的方向，或只填补充说明；都不选则按正文内容整理",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    allTypes.forEach { type ->
                        val selected = type in selectedTypes
                        UnifiedTag(
                            text = NotInterestedReasonType.displayLabel(type),
                            size = UnifiedTagSize.Large,
                            selected = selected,
                            cliId = "home.not_interested.reason.$type",
                            onClick = {
                                selectedTypes = if (selected) {
                                    selectedTypes - type
                                } else {
                                    selectedTypes + type
                                }
                            },
                        )
                    }
                }
                UnifiedFormField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = "补充说明不感兴趣的方向（可选）",
                    leadingIcon = Icons.AutoMirrored.Filled.Notes,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "home.not_interested.note",
                )
            }
        },
        dismissContent = {
            UnifiedDialogFooterDismissButton(
                onClick = onDismissRequest,
                text = "取消",
            )
        },
        confirmContent = {
            UnifiedDialogFooterConfirmButton(
                onClick = {
                    onConfirm(selectedTypes, note.trim())
                    onDismissRequest()
                },
                text = "确认",
                icon = Icons.Default.Check,
                enabled = notInterestedConfirmEnabled(selectedTypes),
            )
        },
    )
}
