package com.xmankevin.lightspot

import android.app.Activity
import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.panel.PanelCoordinatorViewModel
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import kotlinx.coroutines.CoroutineScope

/**
 * 把壳层真实手势链（切 TAB / 开设置页 / 关文章 / 关面板 / 路由观察 / 队列观察 / 按 link 开文章）绑到
 * [com.xmankevin.lightspot.cli.CliHost]。命令只打既有完整链路，禁止另写 selectedTab / openSubPage 赋值。
 */
@Composable
internal fun BindCliHostToAppShell(
    context: Activity,
    composeView: View,
    scope: CoroutineScope,
    homeListState: LazyListState,
    applyTabSelection: (Int) -> Unit,
    useNavigationRail: Boolean,
    navVm: AppShellNavigationViewModel,
    articleSession: ArticleSessionViewModel,
    panelCoordinator: PanelCoordinatorViewModel,
    viewModel: HomeViewModel,
    darkTheme: Boolean,
) {
    SideEffect {
        val activity = context
        com.xmankevin.lightspot.cli.CliHost.windowView = composeView
        com.xmankevin.lightspot.cli.CliHost.uiScope = scope
        com.xmankevin.lightspot.cli.CliHitTargets.registerScroller(homeListState, "home")
        com.xmankevin.lightspot.cli.CliHost.homeFeedList = homeListState
        com.xmankevin.lightspot.cli.CliHost.selectTab = applyTabSelection
        com.xmankevin.lightspot.cli.CliHost.selectSettingsPage = { page ->
            if (!useNavigationRail) {
                com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart()
            }
            navVm.openSubPage(page)
        }
        com.xmankevin.lightspot.cli.CliHost.closeArticle = { articleSession.closeArticle() }
        com.xmankevin.lightspot.cli.CliHost.dismissPanel = {
            panelCoordinator.requestDismiss()
        }
        com.xmankevin.lightspot.cli.CliHost.currentRoute = {
            navVm.formatCliRoute(
                homeNewsL2Sub = navVm.homeNewsL2CliSub(),
                searchViewportVisible = com.xmankevin.lightspot.cli.CliHitTargets.viewport("ai_search_result") != null,
                topicHeapVisible = com.xmankevin.lightspot.cli.CliHitTargets.viewport("topic_heap") != null,
            )
        }
        com.xmankevin.lightspot.cli.CliHost.currentArticleLink = {
            articleSession.article.value.selectedArticle?.link
        }
        com.xmankevin.lightspot.cli.CliHost.uiVisible = { true }
        com.xmankevin.lightspot.cli.CliHost.moveTaskToBack = {
            activity.moveTaskToBack(true)
        }
        com.xmankevin.lightspot.cli.CliHost.bringToFront = {
            activity.startActivity(
                android.content.Intent(context, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }
        com.xmankevin.lightspot.cli.CliHost.scheduleHomeInsight = {
            viewModel.scheduleAiInsightForFeedItems(viewModel.state.value.feed.items)
        }
        com.xmankevin.lightspot.cli.CliHost.observeQueue = {
            val q = AppContainer.inferenceTaskCoordinator.queueState.value
            com.xmankevin.lightspot.cli.CliObserveHub.queueFromTasks(
                running = q.runningTasks.map { task ->
                    com.xmankevin.lightspot.cli.CliObserveHub.taskRow(
                        if (task.isBackgroundBatch) "bg" else "fg",
                        task.taskType,
                        task.backend,
                        task.taskId,
                        task.articleLink,
                    )
                },
                queued = q.queuedTasks.map { task ->
                    com.xmankevin.lightspot.cli.CliObserveHub.taskRow(
                        if (task.isBackgroundBatch) "bg" else "fg",
                        task.taskType,
                        task.backend,
                        task.taskId,
                        task.articleLink,
                    )
                },
            )
        }
        com.xmankevin.lightspot.cli.CliHost.openArticleByLink = { link ->
            val item = viewModel.state.value.feed.items.firstOrNull { it.link == link }
            if (item == null) {
                false
            } else {
                articleSession.openArticle(item, darkTheme)
                true
            }
        }
        bindDebugTts(context)
    }
}
