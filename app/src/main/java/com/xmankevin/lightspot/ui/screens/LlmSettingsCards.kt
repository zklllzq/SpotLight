package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.ui.business.UnifiedDeleteCapsuleButton
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton

/** 端侧模型槽位卡片：主模型 / Embedding 共用，支持校验、导入、删除、可选 OpenCL 预编译。 */
@Composable
fun ModelSlotCard(
    slot: ModelSlot,
    isDeployed: Boolean,
    modelName: String?,
    progress: Int,
    stageMessage: String?,
    isValidating: Boolean,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    onValidate: () -> Unit,
    onImport: () -> Unit,
    onRequestDelete: () -> Unit,
    showOpenClWarmup: Boolean = false,
    openClWarmupBusy: Boolean = false,
    onOpenClWarmup: (() -> Unit)? = null,
) {
    UnifiedCard(onClick = {}, groupPosition = groupPosition) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DisplayText(
                    slot.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DisplayText(
                    if (isDeployed) {
                        modelName ?: "已部署"
                    } else {
                        "未部署 · 请导入 MNN 架构的模型 Zip 压缩包"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 与「AI 分流分组调试」卡一致：按钮同行 FlowRow，窄屏自动换行
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isDeployed) {
                    UnifiedCapsuleButton(
                        onClick = onValidate,
                        icon = Icons.Default.Check,
                        text = "校验",
                        loading = isValidating,
                        loadingText = "校验中⋯",
                        cliId = "settings.llm.validate_slot.${slot.name}",
                    )
                    if (showOpenClWarmup && onOpenClWarmup != null) {
                        UnifiedCapsuleButton(
                            onClick = onOpenClWarmup,
                            icon = Icons.Default.Memory,
                            text = "OpenCL 预编译",
                            loading = openClWarmupBusy,
                            loadingText = "预编译中⋯",
                            cliId = "settings.llm.opencl_warmup",
                        )
                    }
                    UnifiedDeleteCapsuleButton(
                        onClick = onRequestDelete,
                        cliId = "settings.llm.delete_slot.${slot.name}",
                    )
                } else {
                    UnifiedCapsuleButton(
                        onClick = onImport,
                        icon = Icons.Default.FileUpload,
                        text = "导入模型 Zip 压缩包",
                        cliId = "settings.llm.import_slot",
                    )
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                stageMessage?.let { msg ->
                    DisplayText(
                        msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
