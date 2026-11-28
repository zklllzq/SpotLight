package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialFailurePolicy
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagRowSpacing
/**
 * 推理任务运行标签：端侧 GPU (OpenCL) / CPU / 端侧，DeepSeek 云端，端云协同。
 * 数据源：端侧上报的 pipeline 或 backend 字符串。
 *
 * CPU 用 [Icons.Outlined.DeveloperBoard]，泛称「端侧」用 Smartphone，NPU 用 Memory，GPU 用 Speed。
 */
internal fun resolveBackendTagVisual(backend: String): Pair<ImageVector, String> {
    val lower = backend.lowercase()
    val icon = when (InferenceBackendLabels.backendIconKind(backend)) {
        InferenceBackendLabels.BackendIconKind.CloudSync -> Icons.Outlined.CloudSync
        InferenceBackendLabels.BackendIconKind.Cloud -> Icons.Outlined.Cloud
        InferenceBackendLabels.BackendIconKind.Speed -> Icons.Outlined.Speed
        InferenceBackendLabels.BackendIconKind.DeveloperBoard -> Icons.Outlined.DeveloperBoard
        InferenceBackendLabels.BackendIconKind.Npu -> Icons.Outlined.Memory
        InferenceBackendLabels.BackendIconKind.Memory -> Icons.Outlined.Smartphone
    }
    val text = when {
        backend.contains("云端+端侧") || backend.contains("端侧+云端") -> "端云协同"
        lower.contains("deepseek") || backend.contains("云端") -> "云端"
        backend.contains("端侧") -> "端侧"
        backend == "GPU (OpenCL)" || backend == "OpenCL GPU" -> "GPU (OpenCL)"
        lower == "mnn_opencl" -> "GPU (OpenCL)"
        lower == "mnn_hexagon" || backend.contains("NPU（Hexagon）") -> "NPU（Hexagon）"
        lower == "cpu" || lower == "mnn_cpu" || backend.contains("CPU") -> "CPU"
        else -> backend
    }
    return icon to text
}

@Composable
fun BackendLabel(
    backend: String,
    modifier: Modifier = Modifier,
    displayOnly: Boolean = false,
) {
    val (icon, text) = resolveBackendTagVisual(backend)
    UnifiedTag(text = text, modifier = modifier, leadingIcon = icon, displayOnly = displayOnly)
}

/**
 * 多段运行标签：当 [backendOrPipeline] 含「 · 」时拆分为多段并分别展示；
 * 端云协同（`云端+端侧`）走单标签 [BackendLabel]「端云协同」+ CloudSync icon。
 */
@Composable
fun BackendLabels(
    backendOrPipeline: String,
    modifier: Modifier = Modifier,
    displayOnly: Boolean = false,
) {
    val segments = backendOrPipeline.split(" · ").map { it.trim() }.filter { it.isNotBlank() }
    if (segments.isEmpty()) {
        BackendLabel(backend = backendOrPipeline, modifier = modifier, displayOnly = displayOnly)
        return
    }
    if (segments.size == 1) {
        BackendLabel(backend = segments[0], modifier = modifier, displayOnly = displayOnly)
        return
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(UnifiedTagRowSpacing), verticalAlignment = Alignment.CenterVertically) {
        segments.forEach { BackendLabel(backend = it, displayOnly = displayOnly) }
    }
}

/** 推理执行情况详情：执行成功标签（纯展示）。 */
@Composable
fun TaskStatusExecutionSuccessLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "执行成功",
        modifier = modifier,
        leadingIcon = Icons.Default.Check,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        displayOnly = true,
    )
}

/** 推理执行情况详情：执行失败标签（纯展示）。 */
@Composable
fun TaskStatusExecutionFailedLabel(
    modifier: Modifier = Modifier,
    text: String = "执行失败",
) {
    UnifiedTag(
        text = text,
        modifier = modifier,
        leadingIcon = Icons.Outlined.Warning,
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        displayOnly = true,
    )
}

/** 推理执行情况详情：运行中标签（纯展示）。 */
@Composable
fun TaskStatusRunningLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "运行中",
        modifier = modifier,
        leadingIcon = Icons.Outlined.Autorenew,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        displayOnly = true,
    )
}

/** 推理任务列表：待重试（已中断）标签（纯展示）。 */
@Composable
fun TaskStatusPendingRetryLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "待重试",
        modifier = modifier,
        leadingIcon = Icons.Default.Refresh,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        displayOnly = true,
    )
}

/** 推理任务列表：已暂停标签（纯展示，如后台预向量化前台 yield）。 */
@Composable
fun TaskStatusPausedLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "已暂停",
        modifier = modifier,
        leadingIcon = Icons.Default.Pause,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        displayOnly = true,
    )
}

/** 推理任务列表：已完成标签（纯展示，区别于「执行成功」）。 */
@Composable
fun TaskStatusCompletedLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "已完成",
        modifier = modifier,
        leadingIcon = Icons.Default.Check,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        displayOnly = true,
    )
}

/** 推理任务列表：未开始标签（纯展示）。 */
@Composable
fun TaskStatusNotStartedLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "未开始",
        modifier = modifier,
        leadingIcon = Icons.Filled.HourglassTop,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        displayOnly = true,
    )
}

/** 推理任务列表：不可用标签（纯展示，如缺模型）。 */
@Composable
fun TaskStatusUnavailableLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "请先导入端侧 Embedding 模型",
        modifier = modifier,
        leadingIcon = Icons.Default.Error,
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        displayOnly = true,
    )
}

/** 推理任务列表卡片：排队中标签（纯展示）。 */
@Composable
fun TaskStatusQueuedLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "排队中",
        modifier = modifier,
        leadingIcon = Icons.Default.Schedule,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        displayOnly = true,
    )
}

/**
 * 推理任务状态 + 云侧/端侧/端云协同标签；[FlowRow] 窄屏自动换行，间距遵循 [UnifiedTagRowSpacing]。
 *
 * @param customStatusContent 非 null 时替代 [success]/[partialSuccess]/[queued] 推导的状态标签（如预向量化进度态）。
 */
@Composable
fun InferenceTaskStatusAndBackendTags(
    backendOrPipeline: String,
    modifier: Modifier = Modifier,
    success: Boolean? = true,
    partialSuccess: Boolean = false,
    queued: Boolean = false,
    displayOnly: Boolean = true,
    failureReason: String? = null,
    customStatusContent: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UnifiedTagRowSpacing),
        verticalArrangement = Arrangement.spacedBy(UnifiedTagRowSpacing),
    ) {
        when {
            customStatusContent != null -> customStatusContent()
            success == false &&
                CloudCredentialFailurePolicy.isCredentialFailureMessage(failureReason) ->
                TaskStatusExecutionFailedLabel(text = CloudCredentialFailurePolicy.STATUS_LABEL)
            success == false -> TaskStatusExecutionFailedLabel()
            success == null && queued -> TaskStatusQueuedLabel()
            success == null -> TaskStatusRunningLabel()
            partialSuccess -> TaskStatusPartialSuccessLabel(displayOnly = displayOnly)
            else -> TaskStatusExecutionSuccessLabel()
        }
        val segments = backendOrPipeline.split(" · ").map { it.trim() }.filter { it.isNotBlank() }
        when {
            segments.isEmpty() -> BackendLabel(backend = backendOrPipeline, displayOnly = displayOnly)
            segments.size == 1 -> BackendLabel(backend = segments[0], displayOnly = displayOnly)
            else -> segments.forEach { segment ->
                BackendLabel(backend = segment, displayOnly = displayOnly)
            }
        }
    }
}

/** @see InferenceTaskStatusAndBackendTags */
@Composable
fun InferenceTaskDetailStatusAndBackendTags(
    success: Boolean?,
    partialSuccess: Boolean,
    backendOrPipeline: String,
    modifier: Modifier = Modifier,
) {
    InferenceTaskStatusAndBackendTags(
        backendOrPipeline = backendOrPipeline,
        modifier = modifier,
        success = success,
        partialSuccess = partialSuccess,
        displayOnly = true,
    )
}

/**
 * 推理任务运行失败标签：与 BackendLabel 统一的胶囊样式，用于历史记录中 success=false 的项。
 */
@Composable
fun TaskStatusFailedLabel(modifier: Modifier = Modifier) {
    UnifiedTag(
        text = "运行失败",
        modifier = modifier,
        leadingIcon = Icons.Outlined.Warning,
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    )
}

/** 端侧分批分流等：任务成功落库但部分批硬失败。 */
@Composable
fun TaskStatusPartialSuccessLabel(
    modifier: Modifier = Modifier,
    displayOnly: Boolean = false,
) {
    UnifiedTag(
        text = "部分运行成功",
        modifier = modifier,
        leadingIcon = Icons.Default.Check,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        displayOnly = displayOnly,
    )
}
