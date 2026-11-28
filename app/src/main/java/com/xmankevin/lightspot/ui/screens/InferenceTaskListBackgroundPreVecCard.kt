package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.ui.business.InferenceTaskStatusAndBackendTags
import com.xmankevin.lightspot.ui.business.TaskStatusCompletedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusFailedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusNotStartedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusPausedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusRunningLabel
import com.xmankevin.lightspot.ui.business.TaskStatusUnavailableLabel
import com.xmankevin.lightspot.ui.business.inference.rememberBackgroundPreVecLane
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard

/** 推理任务列表里的「后台预向量化车道」卡片：车道实时状态订阅 + 状态标签 + 进度/耗时/模型行 + 失败重试钮。 */
@Composable
internal fun BackgroundPreVecLaneLazyItem(
    lane: BackgroundPreVecLane,
    taskSnapshot: BackgroundPreVectorizationTaskState? = null,
    onRetry: () -> Unit,
) {
    val liveTask = rememberBackgroundPreVecLane(lane)
    val task = liveTask.takeUnless {
        it.status == BackgroundPreVectorizationStatus.NotStarted ||
            it.status == BackgroundPreVectorizationStatus.Completed ||
            it.status == BackgroundPreVectorizationStatus.Unavailable
    } ?: taskSnapshot ?: return
    BackgroundPreVectorizationTaskCard(
        task = task,
        onRetry = if (task.status == BackgroundPreVectorizationStatus.Failed) onRetry else null,
        retryCliId = "settings.inference.retry_background.${lane.key}",
    )
}

@Composable
private fun BackgroundPreVectorizationStatusLabel(
    status: BackgroundPreVectorizationStatus,
    modifier: Modifier = Modifier,
) {
    when (status) {
        BackgroundPreVectorizationStatus.Running -> TaskStatusRunningLabel(modifier)
        BackgroundPreVectorizationStatus.Paused -> TaskStatusPausedLabel(modifier)
        BackgroundPreVectorizationStatus.Completed -> TaskStatusCompletedLabel(modifier)
        BackgroundPreVectorizationStatus.NotStarted -> TaskStatusNotStartedLabel(modifier)
        BackgroundPreVectorizationStatus.Unavailable -> TaskStatusUnavailableLabel(modifier)
        BackgroundPreVectorizationStatus.Failed -> TaskStatusFailedLabel(modifier)
    }
}

@Composable
private fun BackgroundPreVectorizationTaskCard(
    task: BackgroundPreVectorizationTaskState,
    onRetry: (() -> Unit)? = null,
    retryCliId: String? = null,
) {
    UnifiedCard(onClick = {}, animateContentSize = false) {
        BackgroundPreVectorizationTaskCardBody(task = task, onRetry = onRetry, retryCliId = retryCliId)
    }
}

@Composable
private fun BackgroundPreVectorizationTaskCardBody(
    task: BackgroundPreVectorizationTaskState,
    onRetry: (() -> Unit)?,
    retryCliId: String? = null,
) {
    Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
            DisplayText(
                text = task.taskName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            InferenceTaskStatusAndBackendTags(
                backendOrPipeline = InferenceBackendLabels.cardBackendLabel(
                    task.backend,
                    task.modelPipeline,
                ),
                customStatusContent = { BackgroundPreVectorizationStatusLabel(status = task.status) },
            )
            Spacer(modifier = Modifier.height(4.dp))
            val progressText = if (task.totalCount <= 0 &&
                (task.status == BackgroundPreVectorizationStatus.Running ||
                    task.status == BackgroundPreVectorizationStatus.Paused)
            ) {
                "计算中"
            } else {
                task.progressDisplay
            }
            DisplayText(
                text = "进度 $progressText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            val avgSecStr = if (task.executedCount > 0) "平均 ${"%.2f".format(task.avgMsPerItem / 1000.0)} 秒/条" else "平均 — 秒/条"
            val tokensLine = if (task.totalTokens != null && task.avgTokensPerSec != null) {
                " · ${task.totalTokens} tokens · ${"%.1f".format(task.avgTokensPerSec)} t/s"
            } else {
                ""
            }
            DisplayText(
                text = "$avgSecStr$tokensLine",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            val modelDesc = CloudPipelineLabel.resolveForTaskListDisplay(
                task.pipelineDescription,
                task.modelPipeline,
                task.backend,
                task.taskName,
            )
            if (modelDesc.isNotBlank()) {
                DisplayText(
                    text = "使用模型：$modelDesc",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (task.status == BackgroundPreVectorizationStatus.Failed && !task.failureReason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                DisplayText(
                    text = task.failureReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (task.status == BackgroundPreVectorizationStatus.Paused && !task.failureReason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                DisplayText(
                    text = task.failureReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (task.status == BackgroundPreVectorizationStatus.Running) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(4.dp),
                ) {
                    val fraction = if (task.totalCount > 0) {
                        task.executedCount.toFloat() / task.totalCount.toFloat()
                    } else {
                        null
                    }
                    InferenceCountAwareProgressBar(fraction = fraction)
                }
            }
            }
            if (onRetry != null) {
                Spacer(modifier = Modifier.width(8.dp))
                UnifiedCapsuleButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("background_prevec_retry_${task.taskName}"),
                    icon = Icons.Default.Refresh,
                    text = "重试",
                    cliId = retryCliId,
                )
            }
        }
}
