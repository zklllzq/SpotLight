package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.xmankevin.lightspot.ui.screens.FeedState
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.shouldScheduleAiInsightForFeed

/**
 * 首页前台流水线触发：AI 速览批次调度。
 * 分流续跑与 Feed 稳定后自动分流由 VM 内的分流协调器驱动（`InboxTriageCoordinator.driveAutoRun`），不在页面组合里判断。
 * 只读 VM 切片 + 调 VM 决策函数，不持 UI 状态；从 HomeScreen 抽出以让页面只剩布局与交互。
 */
@Composable
internal fun HomeForegroundPipelineEffects(
    viewModel: HomeViewModel,
    feedState: FeedState,
    inboxTriageUi: InboxTriageUiState,
    aiInsightReschedulePending: Boolean,
    homeBatchRunPending: Boolean,
) {
    val inboxAiCandidates = inboxTriageUi.inboxAiCandidates
    val inboxTriageAutoRunKey = inboxTriageUi.triageCandidateKey
    LaunchedEffect(
        feedState.items,
        aiInsightReschedulePending,
        homeBatchRunPending,
        inboxTriageAutoRunKey,
        inboxTriageUi.lastAutoBumpKey,
        inboxTriageUi.running,
        feedState.isRefreshing,
        inboxAiCandidates,
    ) {
        if (feedState.items.isNotEmpty() && (aiInsightReschedulePending || homeBatchRunPending)) {
            viewModel.scheduleAiInsightForFeedItems(feedState.items)
            return@LaunchedEffect
        }
        if (!viewModel.shouldScheduleAiInsightForFeed(
                isRefreshing = feedState.isRefreshing,
                triageRunning = inboxTriageUi.running,
                hasPendingTriageCandidates = inboxAiCandidates.isNotEmpty(),
                candidateKey = inboxTriageAutoRunKey,
                lastAutoBumpKey = inboxTriageUi.lastAutoBumpKey,
            )
        ) {
            return@LaunchedEffect
        }
        viewModel.scheduleAiInsightForFeedItems(feedState.items)
    }
}
