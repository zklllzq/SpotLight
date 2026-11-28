package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.size
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.FilterDropdownColumnSpec
import com.xmankevin.lightspot.ui.unified.UnifiedFilterDropdownBar
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.util.display.DisplayTextKind

/** 推理任务列表顶栏三列筛选（日期 / 类型 / 状态）下拉行；选项文案与图标取 [InferenceStatusFilterItems]。 */
@Composable
internal fun InferenceTaskListFilterDropdownBar(
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
    selectedStatus: InferenceTaskListStatusFilter,
    dateLabels: List<String>,
    capabilityOptions: List<AiCapability>,
    onDateToggle: (String?) -> Unit,
    onCapabilityToggle: (AiCapability?) -> Unit,
    onStatusSelected: (InferenceTaskListStatusFilter) -> Unit,
) {
    val dateButtonText = when (selectedDateLabels.size) {
        0 -> "全部日期"
        1 -> selectedDateLabels.single()
        else -> "${selectedDateLabels.size} 个日期"
    }
    val capabilityButtonText = when (selectedCapabilities.size) {
        0 -> "全部类型"
        1 -> selectedCapabilities.single().displayName
        else -> "${selectedCapabilities.size} 个类型"
    }
    val statusButtonText = InferenceStatusFilterItems
        .firstOrNull { it.first == selectedStatus }
        ?.second
        ?.second
        ?: InferenceTaskListStatusFilter.ALL.label
    val statusButtonIcon = InferenceStatusFilterItems
        .firstOrNull { it.first == selectedStatus }
        ?.second
        ?.first
        ?: Icons.AutoMirrored.Filled.FormatListBulleted

    UnifiedFilterDropdownBar(
        columns = listOf(
            FilterDropdownColumnSpec(
                icon = Icons.Default.CalendarMonth,
                buttonText = dateButtonText,
                cliId = "settings.inference.filter.date",
            ) { dismiss ->
                UnifiedMenuItem(
                    text = { DisplayText("全部日期", kind = DisplayTextKind.Description) },
                    selected = selectedDateLabels.isEmpty(),
                    useMultiSelectIcon = false,
                    onClick = { onDateToggle(null); dismiss() },
                    cliId = "settings.inference.filter.date.option.all",
                )
                dateLabels.forEach { label ->
                    UnifiedMenuItem(
                        text = { DisplayText(label, kind = DisplayTextKind.Description) },
                        selected = selectedDateLabels.contains(label),
                        useMultiSelectIcon = true,
                        onClick = { onDateToggle(label) },
                        cliId = "settings.inference.filter.date.option.$label",
                    )
                }
            },
            FilterDropdownColumnSpec(
                icon = Icons.Default.Category,
                buttonText = capabilityButtonText,
                maxMenuHeightDp = 280,
                cliId = "settings.inference.filter.capability",
            ) { dismiss ->
                UnifiedMenuItem(
                    text = { DisplayText("全部类型", kind = DisplayTextKind.Description) },
                    selected = selectedCapabilities.isEmpty(),
                    useMultiSelectIcon = false,
                    onClick = { onCapabilityToggle(null); dismiss() },
                    cliId = "settings.inference.filter.capability.option.ALL",
                )
                capabilityOptions.forEach { capability ->
                    UnifiedMenuItem(
                        text = { DisplayText(capability.displayName, kind = DisplayTextKind.Description) },
                        selected = capability in selectedCapabilities,
                        useMultiSelectIcon = true,
                        onClick = { onCapabilityToggle(capability) },
                        cliId = "settings.inference.filter.capability.option.${capability.name}",
                    )
                }
            },
            FilterDropdownColumnSpec(
                icon = statusButtonIcon,
                buttonText = statusButtonText,
                buttonIcon = statusButtonIcon,
                maxMenuHeightDp = 280,
                cliId = "settings.inference.filter.status",
            ) { dismiss ->
                InferenceStatusFilterItems.forEach { (status, pair) ->
                    UnifiedMenuItem(
                        text = { DisplayText(pair.second, kind = DisplayTextKind.Description) },
                        leadingIcon = {
                            UnifiedIcon(
                                image = pair.first,
                                contentDescription = null,
                                size = UnifiedIconSize.Dp18,
                            )
                        },
                        selected = selectedStatus == status,
                        useMultiSelectIcon = false,
                        onClick = {
                            onStatusSelected(status)
                            dismiss()
                        },
                        cliId = "settings.inference.filter.status.option.${status.name}",
                    )
                }
            },
        ),
    )
}
