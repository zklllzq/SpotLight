package com.xmankevin.lightspot.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupPhase
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupPolicy
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import kotlinx.coroutines.delay

/**
 * 清理数据页的二次确认弹窗与资讯缓存清理进度 / 重启倒计时弹窗。
 * 显隐完全由 [DataCleanupState] 的 confirm* / feedCachePhase 驱动，页面主体只负责卡片列表。
 */
@Composable
internal fun DataCleanupDialogs(
    uiState: DataCleanupState,
    viewModel: DataCleanupViewModel,
) {
    val context = LocalContext.current
    if (uiState.confirmMmapTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissMmapConfirm() },
            text = "确定要清除 mmap 推理缓存吗？将保留 OpenCL 分块预编译缓存，下次推理仅重新 warmup 权重映射。",
            onConfirm = { viewModel.clearMmapCache() }
        )
    }
    if (uiState.confirmVectorTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissVectorConfirm() },
            text = "确定要清除向量数据库吗？需重新预向量化以恢复 AI 搜索。",
            onConfirm = { viewModel.clearVectorStore() }
        )
    }
    if (uiState.confirmNotInterestedVectorTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissNotInterestedVectorConfirm() },
            text = "确定要清除不感兴趣专属向量数据吗？AI 分流中基于不感兴趣语义的软权重将暂时失效，直至对应条目再次完成预向量化与副本写入。",
            onConfirm = { viewModel.clearNotInterestedVectorStore() }
        )
    }
    if (uiState.confirmDeployTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissDeployConfirm() },
            text = "确定要重置部署状态吗？将删除端侧模型文件并清除 mmap / OpenCL 分块冷编译缓存，需重新导入模型。",
            onConfirm = { viewModel.resetDeploymentState() }
        )
    }
    if (uiState.confirmInferenceHistoryTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissInferenceHistoryConfirm() },
            text = "确定要清空全部推理任务历史记录吗？此操作不可恢复。",
            onConfirm = { viewModel.clearInferenceTaskHistory() }
        )
    }
    if (uiState.confirmTranslationTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissTranslationConfirm() },
            text = "确定要清除所有译文缓存吗？再次打开文章时将重新翻译。此操作不可恢复。",
            onConfirm = { viewModel.clearTranslationCache() }
        )
    }
    if (uiState.confirmInsightTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissInsightConfirm() },
            text = "确定要清除全部已保存的 AI 速览数据吗？（非系统缓存目录）首页与文章页的速览将需重新生成，不影响 AI 分流结果。此操作不可恢复。",
            onConfirm = { viewModel.clearArticleInsightData() }
        )
    }
    if (uiState.confirmAiProfileTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissAiProfileConfirm() },
            text = "确定要清除 AI 画像吗？关注主题字面匹配快照会保留，画像将在下次触发条件满足时重新生成。",
            onConfirm = { viewModel.clearAiUserProfile() }
        )
    }
    if (uiState.confirmPodcastTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissPodcastConfirm() },
            text = "确定要清除所有播客缓存与播客列表吗？此操作不可恢复。",
            onConfirm = { viewModel.clearPodcastData() }
        )
    }
    if (uiState.confirmFeedCacheTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissFeedCacheConfirm() },
            text = FeedCacheCleanupPolicy.CONFIRM_COPY,
            onConfirm = { viewModel.clearFeedCache(context) }
        )
    }
    if (uiState.confirmInboxTriageTarget) {
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { viewModel.dismissInboxTriageConfirm() },
            text = "将删除全部分流结果与分组习惯，首页回到普通列表。此操作不可恢复。",
            onConfirm = { viewModel.clearInboxTriageCache() }
        )
    }
    val processPhase = uiState.feedCachePhase
    if (processPhase == FeedCacheCleanupPhase.Working || processPhase == FeedCacheCleanupPhase.Countdown) {
        LaunchedEffect(processPhase) {
            if (processPhase != FeedCacheCleanupPhase.Countdown) return@LaunchedEffect
            while (viewModel.state.value.feedCacheCountdownSec > 0) {
                delay(1000)
                viewModel.tickFeedCacheCountdown()
            }
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (launch != null) context.startActivity(launch)
            (context as? Activity)?.finishAffinity()
        }
        UnifiedDialog(
            onDismissRequest = {},
            title = FeedCacheCleanupPolicy.RESTART_TITLE,
            showDismissButton = false,
            onConfirm = null,
            confirmText = "",
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val body = if (processPhase == FeedCacheCleanupPhase.Working) {
                    uiState.feedCacheProgressLabel.ifBlank { FeedCacheCleanupPolicy.WORKING_TEXT }
                } else {
                    "清理完成，将在 ${uiState.feedCacheCountdownSec} 秒后重启"
                }
                DisplayText(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LinearProgressIndicator(
                    progress = {
                        if (processPhase == FeedCacheCleanupPhase.Working) {
                            uiState.feedCacheProgress.coerceIn(0f, 1f)
                        } else {
                            val total = FeedCacheCleanupPolicy.countdownSeconds().coerceAtLeast(1)
                            1f - uiState.feedCacheCountdownSec.toFloat() / total.toFloat()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }
    }
}
