package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.business.BottomToolbarLabeledAction
import com.xmankevin.lightspot.ui.unified.UnifiedBottomCapsuleBar
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionDisabledColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.parseTaskCountProgress
import com.xmankevin.lightspot.ui.business.InferenceTaskStatusAndBackendTags
import com.xmankevin.lightspot.ui.business.TaskStatusPendingRetryLabel
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.ui.business.AiUserProfileChangeDialog
import com.xmankevin.lightspot.ui.business.AiUserProfileChangeDisplayOrder
import com.xmankevin.lightspot.ui.business.computeAiUserProfileChangeDisplayOrder
import com.xmankevin.lightspot.ui.unified.UnifiedCheckbox
import com.xmankevin.lightspot.ui.business.inference.rememberForegroundQueueTask
import com.xmankevin.lightspot.ui.unified.InferenceTaskListPlacementDurationMs
import android.os.SystemClock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun InferenceTaskListEditModeActionBar(
    visible: Boolean,
    allSelected: Boolean,
    canDeleteSelection: Boolean,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteWithEmptySelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(300, easing = FastOutSlowInEasing),
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(300, easing = FastOutSlowInEasing),
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        UnifiedBottomCapsuleBar(
            slotCount = 2,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BottomToolbarLabeledAction(
                hitZoneKey = "inference_edit_select_all",
                label = if (allSelected) "取消全选" else "全选",
                icon = if (allSelected) Icons.Default.RemoveDone else Icons.Default.DoneAll,
                onClick = onToggleSelectAll,
                cliId = "settings.inference.edit.select_all",
            )
            BottomToolbarLabeledAction(
                hitZoneKey = "inference_edit_delete_selected",
                cliId = "settings.inference.edit.delete_selected",
                label = "删除所选",
                icon = Icons.Default.Delete,
                // 热区必须始终 enabled=true 并完成定位注册；未选中时在 onClick 内 toast，
                // 禁止用 enabled=false 导致不挂 onGloballyPositioned / 热区表空。
                onClick = {
                    if (canDeleteSelection) {
                        onDeleteSelected()
                    } else {
                        onDeleteWithEmptySelection()
                    }
                },
                enabled = true,
                destructive = canDeleteSelection,
                iconTint = unifiedDestructiveActionDisabledColor(),
                labelColor = unifiedDestructiveActionDisabledColor(),
            )
        }
    }
}

private val InferenceTaskCardUiFadeSpec =
    tween<Float>(durationMillis = InferenceTaskListPlacementDurationMs, easing = FastOutSlowInEasing)


@Composable
internal fun ForegroundRunningTaskLazyItem(
    taskId: String,
    taskSnapshot: InferenceTaskState? = null,
    onOpenDetail: () -> Unit,
    onCancel: (InferenceTaskState) -> Unit,
) {
    val task = rememberForegroundQueueTask(taskId) ?: taskSnapshot ?: return
    InferenceTaskCard(
        task = task,
        isCurrent = true,
        onCancel = { onCancel(task) },
        onClick = onOpenDetail,
    )
}

@Composable
internal fun ForegroundQueuedTaskLazyItem(
    taskId: String,
    taskSnapshot: InferenceTaskState? = null,
    onOpenDetail: () -> Unit,
) {
    val task = rememberForegroundQueueTask(taskId) ?: taskSnapshot ?: return
    InferenceTaskCard(
        task = task,
        isCurrent = false,
        onCancel = null,
        onClick = onOpenDetail,
    )
}


@Composable
internal fun InferenceCountAwareProgressBar(
    fraction: Float?,
    modifier: Modifier = Modifier,
) {
    if (fraction != null) {
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.primary,
        )
    } else {
        LinearProgressIndicator(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** 停止钮与卡片 [UnifiedCard] 共用按压延迟；须屏蔽紧随其后的卡片 onClick，避免取消后误开详情叠层。 */
private const val InferenceTaskCardCancelClickSuppressMs = 80L

@Composable
private fun InferenceTaskCard(
    task: InferenceTaskState,
    isCurrent: Boolean,
    onCancel: (() -> Unit)?,
    onClick: () -> Unit = {},
) {
    var suppressCardClickUntilMs by remember { mutableLongStateOf(0L) }
    val guardedCardClick: () -> Unit = {
        if (SystemClock.uptimeMillis() >= suppressCardClickUntilMs) {
            onClick()
        }
    }
    val showProgress = isCurrent &&
        task.status == InferenceTaskState.TaskStatus.Running &&
        !task.phase.startsWith(InferenceTaskState.PHASE_COOLDOWN_PREFIX)
    val showCancel = onCancel != null && isCurrent && task.status == InferenceTaskState.TaskStatus.Running
    UnifiedCard(
        onClick = guardedCardClick,
        animateContentSize = false,
        anchorKey = task.taskId,
        cliId = "settings.inference.open.${task.taskId}",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = task.taskType,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val backendOrPipeline = InferenceBackendLabels.cardBackendLabel(
                    task.backend,
                    task.modelPipeline,
                )
                val isQueued = !isCurrent && task.queuePosition > 0
                InferenceTaskStatusAndBackendTags(
                    modifier = Modifier.padding(top = 4.dp),
                    backendOrPipeline = backendOrPipeline,
                    success = null,
                    queued = isQueued,
                )
                (if (task.taskType == "AI 搜索" && !task.articleTitle.isNullOrBlank()) "搜索词：${task.articleTitle}"
                else task.articleTitle?.takeIf { it.isNotBlank() })?.let { raw ->
                    val subtitle = raw.replace("Main Lite", "Main")
                    DisplayText(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                DisplayText(
                    text = task.cardPhaseLine(isCurrent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val modelDesc = CloudPipelineLabel.resolveForTaskListDisplay(
                    task.pipelineDescription,
                    task.modelPipeline,
                    task.backend,
                    task.taskType,
                )
                if (modelDesc.isNotBlank()) {
                    DisplayText(
                        text = "使用模型：$modelDesc",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (isCurrent && task.status == InferenceTaskState.TaskStatus.Running) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .height(4.dp),
                    ) {
                        if (showProgress) {
                            val counted = parseTaskCountProgress(task.phase)
                            val fraction = counted?.let { (value, max) ->
                                value.toFloat() / max.toFloat()
                            }
                            InferenceCountAwareProgressBar(fraction = fraction)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = showCancel,
                enter = fadeIn(InferenceTaskCardUiFadeSpec),
                exit = fadeOut(InferenceTaskCardUiFadeSpec),
                label = "inference_task_card_cancel",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(8.dp))
                    UnifiedCapsuleButton(
                        onClick = {
                            suppressCardClickUntilMs =
                                SystemClock.uptimeMillis() + InferenceTaskCardCancelClickSuppressMs
                            onCancel?.invoke()
                        },
                        icon = Icons.Default.Stop,
                        text = "停止",
                        cliId = "settings.inference.cancel.${task.taskId}",
                    )
                }
            }
        }
    }
}

@Composable
internal fun InferenceTaskHistoryCard(
    inboxTriageCapabilityEnabled: Boolean,
    record: InferenceTaskRecord,
    displayTitle: String? = null,
    /** 仅对播客类型有效：播客数据删除后传 false，隐藏「前往」按钮；非播客类型传 true。 */
    podcastEntryExists: Boolean = true,
    onClick: () -> Unit,
    onNavigateGo: () -> Unit = onClick,
    isEditMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onRetryFailedTranslation: () -> Unit = {},
    onRerunInboxTriage: () -> Unit = {},
) {
    val isPodcastRecord = record.taskType in listOf("文章播客", "每日播客", "话题播客")
    val canNavigate = when {
        isPodcastRecord -> record.success != false && podcastEntryExists
        record.taskType == "AI 速览" -> !record.aiInsightArticleLinks.isNullOrEmpty()
        record.taskType == "AI 搜索" -> !record.searchResultLinks.isNullOrEmpty()
        else -> !record.articleLink.isNullOrBlank()
    }
    val canShowProfileChange =
        record.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE &&
            record.success != false &&
            AiUserProfileHistorySnapshot.hasVisibleDiff(record.aiProfileBefore, record.aiProfileAfter)
    var showProfileChangeDialog by remember(record.taskId) { mutableStateOf(false) }
    var profileChangeDisplayOrder by remember(record.taskId) {
        mutableStateOf(AiUserProfileChangeDisplayOrder())
    }
    LaunchedEffect(showProfileChangeDialog, record.aiProfileBefore, record.aiProfileAfter) {
        if (!showProfileChangeDialog) return@LaunchedEffect
        profileChangeDisplayOrder = withContext(Dispatchers.IO) {
            computeAiUserProfileChangeDisplayOrder(record.aiProfileBefore, record.aiProfileAfter)
        }
    }
    if (showProfileChangeDialog) {
        AiUserProfileChangeDialog(
            before = record.aiProfileBefore,
            after = record.aiProfileAfter,
            displayOrder = profileChangeDisplayOrder,
            onDismiss = { showProfileChangeDialog = false },
        )
    }
    val onCardClick = onClick
    val titleText = (displayTitle?.takeIf { it.isNotBlank() } ?: record.articleTitle?.takeIf { it.isNotBlank() } ?: "")
        .replace("Main Lite", "Main")
    val subtitleText = when {
        record.taskType == "AI 搜索" && !record.articleTitle.isNullOrBlank() -> "搜索词：${record.articleTitle}"
        else -> titleText
    }
    val cardOnClick = {
        if (isEditMode) onToggleSelect() else onCardClick()
    }
    val isAiInsightRecord = record.taskType == "AI 速览"
    val navigateButtonText = if (isAiInsightRecord) "查看结果" else "前往"
    val navigateButtonIcon = if (isAiInsightRecord) {
        Icons.Default.Visibility
    } else {
        Icons.AutoMirrored.Filled.KeyboardArrowRight
    }
    val canRetryFailedTranslation =
        record.taskType == "翻译" &&
            record.partialSuccess &&
            record.success != false &&
            !record.articleLink.isNullOrBlank()
    val canRerunInboxTriage =
        inboxTriageCapabilityEnabled &&
            record.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE
    UnifiedCard(
        onClick = cardOnClick,
        onLongClick = onLongClick,
        anchorKey = record.taskId,
        // 编辑进出：勾选框/按钮显隐与标签换行导致高度变化，须形变并由列表 snap placement 跟距
        animateContentSize = true,
        cliId = "settings.inference.open.${record.taskId}",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = isEditMode,
                enter = fadeIn(InferenceTaskCardUiFadeSpec) + expandHorizontally(expandFrom = Alignment.Start),
                exit = fadeOut(InferenceTaskCardUiFadeSpec) + shrinkHorizontally(shrinkTowards = Alignment.Start),
                label = "inference_task_history_edit_check",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnifiedCheckbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() }
                    )
                    Spacer(Modifier.width(8.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = record.taskType,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val runModeLabel = InferenceBackendLabels.cardBackendLabel(record.backend, record.modelPipeline)
                InferenceTaskStatusAndBackendTags(
                    modifier = Modifier.padding(top = 4.dp),
                    backendOrPipeline = runModeLabel,
                    success = record.success,
                    partialSuccess = record.partialSuccess,
                    failureReason = record.failureReason,
                )
                if (subtitleText.isNotBlank()) {
                    DisplayText(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                record.failureReason?.takeIf { record.success == false && it.isNotBlank() }?.let { reason ->
                    DisplayText(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                DisplayText(
                    text = formatCompletedAt(record.completedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val durationStr = formatDuration(record.durationMs)
                DisplayText(
                    text = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.formatHistoryCardMetricsLine(
                        record = record,
                        durationLabel = durationStr,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val modelDesc = CloudPipelineLabel.resolveForTaskListDisplay(
                    record.pipelineDescription,
                    record.modelPipeline,
                    record.backend,
                    record.taskType,
                )
                if (modelDesc.isNotBlank()) {
                    DisplayText(
                        text = "使用模型：$modelDesc",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = (canNavigate || canRetryFailedTranslation || canRerunInboxTriage) && !isEditMode,
                enter = fadeIn(InferenceTaskCardUiFadeSpec) + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut(InferenceTaskCardUiFadeSpec) + shrinkHorizontally(shrinkTowards = Alignment.End),
                label = "inference_task_history_navigate",
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    if (canRerunInboxTriage) {
                        UnifiedCapsuleButton(
                            onClick = onRerunInboxTriage,
                            icon = Icons.Default.Refresh,
                            text = "重新分流",
                            cliId = "home.inbox.triage",
                        )
                    }
                    if (canRetryFailedTranslation) {
                        if (canRerunInboxTriage) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        UnifiedCapsuleButton(
                            onClick = onRetryFailedTranslation,
                            icon = Icons.Default.Refresh,
                            text = "重试失败部分",
                            cliId = "settings.inference.retry_translation",
                        )
                    }
                    if (canNavigate) {
                        if (canRetryFailedTranslation || canRerunInboxTriage) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        UnifiedCapsuleButton(
                            onClick = onNavigateGo,
                            icon = navigateButtonIcon,
                            text = navigateButtonText,
                            cliId = "panel.show.ai_insight_scope".takeIf { record.taskType == "AI 速览" },
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = canShowProfileChange && !isEditMode,
                enter = fadeIn(InferenceTaskCardUiFadeSpec) + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut(InferenceTaskCardUiFadeSpec) + shrinkHorizontally(shrinkTowards = Alignment.End),
                label = "inference_task_history_profile_change",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(8.dp))
                    UnifiedCapsuleButton(
                        onClick = { showProfileChangeDialog = true },
                        icon = Icons.AutoMirrored.Filled.CompareArrows,
                        text = "查看变化",
                        cliId = "settings.inference.profile_change",
                    )
                }
            }
        }
    }
}

@Composable
internal fun InterruptedTaskCard(
    descriptor: InterruptedTaskDescriptor,
    onRetry: () -> Unit,
    onDelete: () -> Unit = {},
    isEditMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {}
) {
    UnifiedCard(
        onClick = { if (isEditMode) onToggleSelect() },
        onLongClick = { if (!isEditMode) onDelete() },
        animateContentSize = true,
        modifier = Modifier
            .testTag("interrupted_task_${descriptor.taskId}")
            .cliHit("settings.inference.remove_interrupted.${descriptor.taskId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = isEditMode,
                enter = fadeIn(InferenceTaskCardUiFadeSpec) + expandHorizontally(expandFrom = Alignment.Start),
                exit = fadeOut(InferenceTaskCardUiFadeSpec) + shrinkHorizontally(shrinkTowards = Alignment.Start),
                label = "interrupted_task_edit_check",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnifiedCheckbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() }
                    )
                    Spacer(Modifier.width(8.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = descriptor.taskType,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                InferenceTaskStatusAndBackendTags(
                    modifier = Modifier.testTag("interrupted_status_${descriptor.taskId}"),
                    backendOrPipeline = InferenceBackendLabels.interruptedTaskBackendLabel(descriptor.slot),
                    customStatusContent = { TaskStatusPendingRetryLabel() },
                )
                descriptor.articleTitle?.takeIf { it.isNotBlank() }?.let { title ->
                    Spacer(modifier = Modifier.height(4.dp))
                    DisplayText(
                        text = if (descriptor.taskType == "AI 搜索") "搜索词：$title" else title.replace("Main Lite", "Main"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                descriptor.failureReason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Spacer(modifier = Modifier.height(4.dp))
                    DisplayText(
                        text = "原因：$reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("interrupted_reason_${descriptor.taskId}"),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            AnimatedVisibility(
                visible = !isEditMode,
                enter = fadeIn(InferenceTaskCardUiFadeSpec) + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut(InferenceTaskCardUiFadeSpec) + shrinkHorizontally(shrinkTowards = Alignment.End),
                label = "interrupted_task_retry",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(8.dp))
                    UnifiedCapsuleButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("interrupted_retry_${descriptor.taskId}"),
                        icon = Icons.Default.Refresh,
                        text = "重试",
                        cliId = "settings.inference.retry_interrupted",
                    )
                }
            }
        }
    }
}

internal fun sortInterruptedTasks(
    tasks: List<InterruptedTaskDescriptor>,
): List<InterruptedTaskDescriptor> =
    tasks.sortedWith(
        compareByDescending<InterruptedTaskDescriptor> { it.failedAt ?: 0L }
            .thenBy { it.taskType }
            .thenBy { it.taskId }
    )

private fun noOpHistoryClick() {}

private fun formatCompletedAt(completedAtMs: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(completedAtMs))
}

private fun formatDuration(ms: Long): String {
    if (ms < 1000) return "${ms}ms"
    val sec = ms / 1000
    val min = sec / 60
    return if (min > 0) "${min} 分 ${sec % 60} 秒" else "${sec} 秒"
}

