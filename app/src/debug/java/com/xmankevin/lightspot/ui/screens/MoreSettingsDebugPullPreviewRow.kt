package com.xmankevin.lightspot.ui.screens

import androidx.compose.runtime.Composable
import com.xmankevin.lightspot.data.prefs.DebugRefreshPreview
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow

internal fun debugRefreshPreviewLabel(mode: DebugRefreshPreview): String = when (mode) {
    DebugRefreshPreview.OFF -> "关闭"
    DebugRefreshPreview.REFRESH_SUCCESS -> "刷新成功"
    DebugRefreshPreview.REFRESH_FAILURE -> "刷新失败"
    DebugRefreshPreview.WAIT_THEN_SUCCESS -> "前序等待后成功"
    DebugRefreshPreview.TRIAGE_SUCCESS -> "分流成功"
    DebugRefreshPreview.TRIAGE_FAILURE -> "分流失败"
}

/** 资讯刷新调试里的预览档。关闭走真实刷新，其余只演胶囊。 */
@Composable
internal fun MoreSettingsDebugRefreshPreviewRow(
    label: String,
    description: String,
    mode: DebugRefreshPreview,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSelect: (DebugRefreshPreview) -> Unit,
    groupPosition: UnifiedCardGroupPosition,
    cliId: String,
) {
    UnifiedMenuSettingRow(
        label = label,
        selectedText = debugRefreshPreviewLabel(mode),
        description = description,
        onCardClick = { onMenuExpandedChange(true) },
        groupPosition = groupPosition,
        cliId = cliId,
    ) {
        UnifiedMenu(
            expanded = menuExpanded,
            onDismissRequest = { onMenuExpandedChange(false) },
        ) {
            DebugRefreshPreview.entries.forEach { option ->
                UnifiedMenuItem(
                    text = { DisplayText(debugRefreshPreviewLabel(option)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onSelect(option)
                    },
                    selected = mode == option,
                    cliId = cliId + ".option." + option.name,
                )
            }
        }
    }
}
