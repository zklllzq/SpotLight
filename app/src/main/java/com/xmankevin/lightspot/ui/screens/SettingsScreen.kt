package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.animatedSettingsEntryContainerColor
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.unified.reportEntryListViewport
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.chrome.rememberGlowGatedAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.debugpack.debugSettingsEntryPresent
import com.xmankevin.lightspot.debugpack.debugSettingsListItem
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraLegendPalette
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraLegendItem
import com.xmankevin.lightspot.ui.unified.UnifiedHabitSummaryCard
import com.xmankevin.lightspot.ui.unified.UnifiedOdometerDurationText
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import kotlinx.coroutines.awaitCancellation

@Composable
fun SettingsScreen(
    /** 滚动内容底部留白：底部 Tab + 与 Tab 间距 16dp + 导航栏 inset */
    contentPaddingBottom: Dp = 16.dp,
    selectedSubPage: String? = null,
    onCloudLlmClick: () -> Unit = {},
    onOnDeviceLlmClick: () -> Unit = {},
    onAiCapabilitySettingsClick: () -> Unit = {},
    onPodcastPersonalizationClick: () -> Unit = {},
    onInferenceTasksClick: () -> Unit = {},
    onMyAiProfileClick: () -> Unit = {},
    onRssClick: () -> Unit = {},
    onTopicClassificationClick: () -> Unit = {},
    onMoreSettingsClick: () -> Unit = {},
    onDebugSettingsClick: () -> Unit = {},
    onReadLaterClick: () -> Unit = {},
    onNotInterestedClick: () -> Unit = {},
    onWatchlistClick: () -> Unit = {},
    onQuestionBoxClick: () -> Unit = {},
    onBriefBuilderClick: () -> Unit = {},
    onConfigImportExportClick: () -> Unit = {},
    onDataCleanupClick: () -> Unit = {},
    onPermissionCheckClick: () -> Unit = {},
    blendTopBarWithNavigationRail: Boolean = false,
    /** 竖屏子页盖住主列表：时长不刷新、极光停住；返回开始的那一刻恢复。 */
    coveredBySubPage: Boolean = false,
    /** 父级设置列表滚动态；横竖屏复用同一实例可避免旋转换 call site 回顶（问题3）。 */
    listState: LazyListState = rememberLazyListState(),
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory()),
) {
    val paneActive = LocalPaneActive.current
    val studyShown = paneActive && !coveredBySubPage
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(studyShown, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.setStudyVisible(studyShown)
            try {
                awaitCancellation()
            } finally {
                viewModel.setStudyVisible(false)
            }
        }
    }
    val durationSubtitle by viewModel.durationSubtitle.collectAsStateWithLifecycle()
    val habitSummary by viewModel.habitSummary.collectAsStateWithLifecycle()
    UnifiedTopBarPageShell(
        blendWithNavigationRail = blendTopBarWithNavigationRail,
        reportShellChrome = paneActive,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                blendWithNavigationRail = blendTopBarWithNavigationRail,
                title = "书房",
                subtitleContent = {
                    UnifiedOdometerDurationText(
                        text = "累计使用 $durationSubtitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .padding(top = 6.dp),
                    )
                },
            )
        },
        overlay = { _ ->
            UnifiedBackToTop(
                listState = listState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.settings",
            )
        },
        content = { topBarHeight ->
            ProvideUnifiedListScroll(listState = listState, enableCardPool = true, surface = "settings_main") {
                com.xmankevin.lightspot.ui.unified.ReportEntryListOrder(
                    listId = com.xmankevin.lightspot.ui.unified.EntryAnchorStore.LIST_SETTINGS,
                    listState = listState,
                )
                androidx.compose.runtime.CompositionLocalProvider(
                    com.xmankevin.lightspot.ui.unified.LocalEntryListId provides
                        com.xmankevin.lightspot.ui.unified.EntryAnchorStore.LIST_SETTINGS,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .reportEntryListViewport(com.xmankevin.lightspot.ui.unified.EntryAnchorStore.LIST_SETTINGS)
                            .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground()),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            end = 16.dp,
                            bottom = contentPaddingBottom + pageBottomEdgeClearance(),
                        ),
                    ) {
                        item(key = "my_ai_profile") {
                            if (habitSummary.generated) {
                                UnifiedHabitSummaryCard(
                                    kicker = habitSummary.kicker,
                                    title = habitSummary.summary.ifBlank { "画像已生成" },
                                    subtitle = habitSummary.changeLine,
                                    readCount = "${habitSummary.readCount}",
                                    depth = "${"%.0f".format(habitSummary.averageDepth * 100)}%",
                                    blindSpotCount = "${habitSummary.blindSpotCount}",
                                    legend = habitSummary.legend.map { item ->
                                        UnifiedAuroraLegendItem(
                                            label = item.label,
                                            color = UnifiedAuroraLegendPalette[
                                                item.colorIndex % UnifiedAuroraLegendPalette.size
                                            ],
                                        )
                                    },
                                    onClick = onMyAiProfileClick,
                                    animateAurora = studyShown,
                                    modifier = Modifier
                                        .cliHit("nav.settings.my_ai_profile")
                                        .testTag("my_ai_profile_entry")
                                        .animateItem(placementSpec = ListItemPlacementAnimationSpec),
                                )
                            } else {
                                SettingsEntry(
                                    title = "我的习惯",
                                    icon = Icons.AiUserProfile,
                                    onClick = onMyAiProfileClick,
                                    pageKey = "my_ai_profile",
                                    groupPosition = UnifiedCardGroupPosition.Single,
                                    testTag = "my_ai_profile_entry",
                                    selected = selectedSubPage == "my_ai_profile",
                                    modifier = Modifier.animateItem(placementSpec = ListItemPlacementAnimationSpec),
                                )
                            }
                        }
                        item(key = "section_llm") {
                            UnifiedSectionLabel(
                                text = "大模型与推理",
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                                isFirstSection = false,
                            )
                        }
                        item(key = "cloud_llm") {
                            SettingsEntry(
                                title = "云端大模型",
                                icon = Icons.Outlined.Cloud,
                                onClick = onCloudLlmClick,
                                pageKey = "cloud_llm",
                                groupPosition = UnifiedCardGroupPosition.First,
                                selected = selectedSubPage == "cloud_llm",
                            )
                        }
                        item(key = "on_device_llm") {
                            SettingsEntry(
                                title = "端侧大模型",
                                icon = Icons.Outlined.Memory,
                                onClick = onOnDeviceLlmClick,
                                pageKey = "deepseek",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                selected = selectedSubPage == "deepseek",
                            )
                        }
                        item(key = "ai_capability_settings") {
                            SettingsEntry(
                                title = "AI 能力管理",
                                icon = Icons.Outlined.Tune,
                                onClick = onAiCapabilitySettingsClick,
                                pageKey = "ai_capability_settings",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                testTag = "ai_capability_settings_entry",
                                selected = selectedSubPage == "ai_capability_settings",
                            )
                        }
                        item(key = "inference_tasks") {
                            SettingsEntry(
                                title = "推理任务列表",
                                icon = Icons.Default.PendingActions,
                                onClick = onInferenceTasksClick,
                                pageKey = "inference_tasks",
                                groupPosition = UnifiedCardGroupPosition.Last,
                                testTag = "inference_tasks_entry",
                                selected = selectedSubPage == "inference_tasks",
                            )
                        }
                        item(key = "section_feed") {
                            UnifiedSectionLabel(
                                text = "资讯关注",
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                                isFirstSection = false,
                            )
                        }
                        item(key = "rss") {
                            SettingsEntry(
                                title = "RSS 订阅",
                                icon = Icons.Default.RssFeed,
                                onClick = onRssClick,
                                pageKey = "rss",
                                groupPosition = UnifiedCardGroupPosition.First,
                                selected = selectedSubPage == "rss",
                            )
                        }
                        item(key = "podcast_personalization") {
                            SettingsEntry(
                                title = "播客个性化",
                                icon = Icons.HearFilled,
                                onClick = onPodcastPersonalizationClick,
                                pageKey = "podcast_personalization",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                selected = selectedSubPage == "podcast_personalization",
                            )
                        }
                        item(key = "topic_classification") {
                            SettingsEntry(
                                title = "关注主题",
                                icon = Icons.AutoMirrored.Filled.Label,
                                onClick = onTopicClassificationClick,
                                pageKey = "topic_classification",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                testTag = "topic_classification_entry",
                                selected = selectedSubPage == "topic_classification",
                            )
                        }
                        item(key = "read_later") {
                            SettingsEntry(
                                title = "稍后阅读",
                                icon = Icons.ReadLater,
                                onClick = onReadLaterClick,
                                pageKey = "read_later",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                selected = selectedSubPage == "read_later",
                            )
                        }
                        item(key = "not_interested") {
                            SettingsEntry(
                                title = "不感兴趣",
                                icon = Icons.Outlined.ThumbDown,
                                onClick = onNotInterestedClick,
                                pageKey = "not_interested",
                                groupPosition = if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                                    UnifiedCardGroupPosition.Middle
                                } else {
                                    UnifiedCardGroupPosition.Last
                                },
                                testTag = "not_interested_entry",
                                selected = selectedSubPage == "not_interested",
                            )
                        }
                        if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                            item(key = "watchlist") {
                                SettingsEntry(
                                    title = "关注对象",
                                    icon = Icons.Default.Security,
                                    onClick = onWatchlistClick,
                                    pageKey = "watchlist",
                                    groupPosition = UnifiedCardGroupPosition.Middle,
                                    selected = selectedSubPage == "watchlist",
                                )
                            }
                            item(key = "question_box") {
                                SettingsEntry(
                                    title = "问题盒子",
                                    icon = Icons.QuestionBox,
                                    onClick = onQuestionBoxClick,
                                    pageKey = "question_box",
                                    groupPosition = UnifiedCardGroupPosition.Middle,
                                    testTag = "question_box_entry",
                                    selected = selectedSubPage == "question_box",
                                )
                            }
                            item(key = "brief_builder") {
                                SettingsEntry(
                                    title = "研究简报",
                                    icon = Icons.BriefBuilder,
                                    onClick = onBriefBuilderClick,
                                    pageKey = "brief_builder",
                                    groupPosition = UnifiedCardGroupPosition.Last,
                                    selected = selectedSubPage == "brief_builder",
                                )
                            }
                        }
                        item(key = "section_tools") {
                            UnifiedSectionLabel(
                                text = "其他工具",
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                                isFirstSection = false,
                            )
                        }
                        item(key = "config_import_export") {
                            SettingsEntry(
                                title = "个人配置导入/导出",
                                icon = Icons.Default.FileUpload,
                                onClick = onConfigImportExportClick,
                                pageKey = "config_import_export",
                                groupPosition = UnifiedCardGroupPosition.First,
                                selected = selectedSubPage == "config_import_export",
                            )
                        }
                        item(key = "permission_check") {
                            SettingsEntry(
                                title = "权限检查",
                                icon = Icons.Default.Security,
                                onClick = onPermissionCheckClick,
                                pageKey = "permission_check",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                selected = selectedSubPage == "permission_check",
                            )
                        }
                        item(key = "data_cleanup") {
                            SettingsEntry(
                                title = "清理数据",
                                icon = Icons.Default.DeleteForever,
                                onClick = onDataCleanupClick,
                                pageKey = "data_cleanup",
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                selected = selectedSubPage == "data_cleanup",
                            )
                        }
                        item(key = "more_settings") {
                            SettingsEntry(
                                title = "更多设置",
                                icon = Icons.Outlined.Tune,
                                onClick = onMoreSettingsClick,
                                pageKey = "more_settings",
                                groupPosition = if (debugSettingsEntryPresent) {
                                    UnifiedCardGroupPosition.Middle
                                } else {
                                    UnifiedCardGroupPosition.Last
                                },
                                selected = selectedSubPage == "more_settings",
                            )
                        }
                        debugSettingsListItem(selectedSubPage, onDebugSettingsClick)
                    }
                }
            }
        },
    )
}

@Composable
internal fun SettingsEntry(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    pageKey: String,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    selected: Boolean = false,
    testTag: String? = null,
    modifier: Modifier = Modifier,
) {
    val containerColor = animatedSettingsEntryContainerColor(selected)
    UnifiedCard(
        onClick = rememberGlowGatedAction(onClick),
        modifier = modifier
            .cliHit("nav.settings.$pageKey")
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        groupPosition = groupPosition,
        containerColor = containerColor,
        anchorKey = pageKey,
    ) {
        UnifiedCardRow(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            leading = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UnifiedIcon(
                        image = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    DisplayText(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            trailing = {
                UnifiedIcon(
                    image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}
