package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.core.migration.MigrationPublicUi
import com.xmankevin.lightspot.ui.unified.EntryAnchorStore
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.LocalEntryScope
import com.xmankevin.lightspot.ui.screens.startup.DatabaseUpgradeScreen
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardTextToTrailingSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.data.prefs.CloudInferenceDebugMode
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch
import com.xmankevin.lightspot.ui.unified.chrome.rememberGlowGatedAction
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DebugSettingsScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    onHdrVerificationClick: () -> Unit,
    onLiveVerificationClick: () -> Unit,
    onDebugInboxAnomalyScenario: (DebugInboxAnomalyScenario) -> Unit,
    viewModel: DebugSettingsViewModel = viewModel(factory = DebugSettingsViewModel.Factory()),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var pullPreviewMenuExpanded by remember { mutableStateOf(false) }
    var autoPreviewMenuExpanded by remember { mutableStateOf(false) }
    var podcastStrategyMenuExpanded by remember { mutableStateOf(false) }
    var openClChunkWarmupBusy by remember { mutableStateOf(false) }
    var openClChunkWarmupStatus by remember { mutableStateOf<String?>(null) }
    var saveRecentLogBusy by remember { mutableStateOf(false) }
    var upgradePreviewUi by remember { mutableStateOf<MigrationPublicUi?>(null) }
    val debugPullPreview by viewModel.debugPullPreview.collectAsStateWithLifecycle()
    val debugAutoPreview by viewModel.debugAutoPreview.collectAsStateWithLifecycle()
    val debugResumeRehearsal by viewModel.debugResumeRehearsal.collectAsStateWithLifecycle()
    val articleImageForceFailure by viewModel.articleImageForceFailure.collectAsStateWithLifecycle()
    val entryScope = LocalEntryScope.current
    val cloudInferenceDebugMode by viewModel.cloudInferenceDebugMode.collectAsStateWithLifecycle()
    val podcastCloudDisplayName by viewModel.podcastCloudDisplayName.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubpageLazyScaffold(
            title = "Debug调试",
            onBack = {
                if (upgradePreviewUi != null) {
                    upgradePreviewUi = null
                } else {
                    onBack()
                }
            },
            listState = listState,
            backToTopCliId = "list.top.debug_settings",
            listModifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                focusManager.clearFocus()
                pullPreviewMenuExpanded = false
                autoPreviewMenuExpanded = false
                podcastStrategyMenuExpanded = false
            },
        ) {
            val previewCardKeys = listOf(
                "hdr_verification_entry_card",
                "live_verification_entry_card",
                "debug_upgrade_ui_preview_card",
                "debug_anomaly_card",
            )
            val refreshCardKeys = listOf(
                "debug_pull_preview_card",
                "debug_auto_preview_card",
                "debug_resume_rehearsal_card",
            )
            val articleImageCardKeys = listOf("debug_article_image_failure_card")
            val advancedCardKeys = listOf(
                "debug_opencl_chunk_warmup_card",
                "debug_save_recent_log_card",
            )
            item(key = "preview_debug_section_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "preview_debug_section_label") {
                UnifiedSectionLabelItem(
                    text = "界面预览调试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "hdr_verification_entry_card") {
                UnifiedCard(
                    onClick = rememberGlowGatedAction {
                        FluxGrowOriginStore.noteOpenedAnchor(
                            EntryAnchorStore.scoped(entryScope, "hdr_verification"),
                        )
                        onHdrVerificationClick()
                    },
                    anchorKey = "hdr_verification",
                    groupPosition = moreSettingsDebugCardPosition(
                        previewCardKeys,
                        "hdr_verification_entry_card",
                    ),
                    cliId = "debug.hdr.verification",
                ) {
                    UnifiedCardRow(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    text = "HDR 验证",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                DisplayText(
                                    text = "用来看图片、视频和按压光晕。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailing = {
                            UnifiedIcon(
                                image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    )
                }
            }
            item(key = "live_verification_entry_card") {
                UnifiedCard(
                    onClick = rememberGlowGatedAction {
                        FluxGrowOriginStore.noteOpenedAnchor(
                            EntryAnchorStore.scoped(entryScope, "live_verification"),
                        )
                        onLiveVerificationClick()
                    },
                    anchorKey = "live_verification",
                    groupPosition = moreSettingsDebugCardPosition(
                        previewCardKeys,
                        "live_verification_entry_card",
                    ),
                    cliId = "debug.live.verification",
                ) {
                    UnifiedCardRow(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    text = "实况照片验证",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                DisplayText(
                                    text = "用来看各家实况照片样本，以及长按播放。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailing = {
                            UnifiedIcon(
                                image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    )
                }
            }
            item(key = "debug_upgrade_ui_preview_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(
                        previewCardKeys,
                        "debug_upgrade_ui_preview_card",
                    ),
                ) {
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
                                text = "升级页预览",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            DisplayText(
                                text = "只看升级页的样子，不写入数据库。点下面的按钮，看进行中或失败的样子。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            UnifiedCapsuleButton(
                                onClick = {
                                    upgradePreviewUi = DatabaseUpgradeDebugPreview.inProgress
                                },
                                icon = Icons.Default.Sync,
                                text = "进行中",
                                cliId = "debug.upgrade_preview.inProgress",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    upgradePreviewUi = DatabaseUpgradeDebugPreview.failedRetry
                                },
                                icon = Icons.Default.Refresh,
                                text = "失败待重试",
                                cliId = "debug.upgrade_preview.failedRetry",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    upgradePreviewUi = DatabaseUpgradeDebugPreview.failedStall
                                },
                                icon = Icons.Default.Schedule,
                                text = "似乎卡住",
                                cliId = "debug.upgrade_preview.failedStall",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    upgradePreviewUi = DatabaseUpgradeDebugPreview.failedPermanent
                                },
                                icon = Icons.Default.Close,
                                text = "无法继续",
                                cliId = "debug.upgrade_preview.failedPermanent",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    upgradePreviewUi = DatabaseUpgradeDebugPreview.failedInsufficientSpace
                                },
                                icon = Icons.Default.Storage,
                                text = "空间不足",
                                cliId = "debug.upgrade_preview.failedInsufficientSpace",
                            )
                        }
                    }
                }
            }
                item(key = "debug_anomaly_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(
                        previewCardKeys,
                        "debug_anomaly_card",
                    ),
                ) {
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
                                text = "AI 分流分组调试",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            DisplayText(
                                text = "注入和正式列表相同的异常组，标题下带五条来源和五个时间点。骤增可以已读、忽略，反转和辟谣可以已读。忽略记在议题目录里，可以取消忽略。注入只在本次进程有效，杀进程后消失。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            UnifiedCapsuleButton(
                                onClick = {
                                    onDebugInboxAnomalyScenario(DebugInboxAnomalyScenario.SURGE)
                                },
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                text = "话题骤增",
                                cliId = "debug.heap.SURGE",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    onDebugInboxAnomalyScenario(DebugInboxAnomalyScenario.REVERSAL)
                                },
                                icon = Icons.Default.SwapHoriz,
                                text = "结论反转",
                                cliId = "debug.heap.REVERSAL",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    onDebugInboxAnomalyScenario(DebugInboxAnomalyScenario.DEBUNK)
                                },
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                text = "辟谣",
                                cliId = "debug.heap.DEBUNK",
                            )
                            UnifiedCapsuleButton(
                                onClick = {
                                    onDebugInboxAnomalyScenario(DebugInboxAnomalyScenario.CLEAR)
                                },
                                icon = Icons.Default.Delete,
                                text = "清空",
                                cliId = "debug.heap.CLEAR",
                            )
                        }
                    }
                }
            }
            item(key = "refresh_debug_section_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "refresh_debug_section_label") {
                UnifiedSectionLabelItem(
                    text = "资讯刷新调试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "debug_pull_preview_card") {
                MoreSettingsDebugRefreshPreviewRow(
                    label = "下拉刷新预览",
                    description = "关闭时走真实下拉。其他选项只演胶囊，不更新资讯，也不跑分流。",
                    mode = debugPullPreview,
                    menuExpanded = pullPreviewMenuExpanded,
                    onMenuExpandedChange = { pullPreviewMenuExpanded = it },
                    onSelect = viewModel::setDebugPullPreview,
                    groupPosition = moreSettingsDebugCardPosition(refreshCardKeys, "debug_pull_preview_card"),
                    cliId = "settings.more.pull_preview",
                )
            }
            item(key = "debug_auto_preview_card") {
                MoreSettingsDebugRefreshPreviewRow(
                    label = "自动刷新演练",
                    description = "关闭时，启动和回前台满 30 分钟仍走真实刷新。其他选项只演胶囊：满 30 分钟的自动刷新按这里演，不拉资讯，也不跑分流。",
                    mode = debugAutoPreview,
                    menuExpanded = autoPreviewMenuExpanded,
                    onMenuExpandedChange = { autoPreviewMenuExpanded = it },
                    onSelect = viewModel::setDebugAutoPreview,
                    groupPosition = moreSettingsDebugCardPosition(refreshCardKeys, "debug_auto_preview_card"),
                    cliId = "settings.more.auto_preview",
                )
            }
            item(key = "debug_resume_rehearsal_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(refreshCardKeys, "debug_resume_rehearsal_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                text = "回前台演练",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.size(4.dp))
                            DisplayText(
                                text = "打开后，每次从后台回到前台，都按「自动刷新演练」演一遍。自动刷新演练选关闭时，这个开关不会代替真实刷新。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = debugResumeRehearsal,
                            onCheckedChange = viewModel::setDebugResumeRehearsal,
                            cliId = "settings.more.resume_rehearsal",
                        )
                    }
                }
            }
            item(key = "article_image_debug_section_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "article_image_debug_section_label") {
                UnifiedSectionLabelItem(
                    text = "正文图片调试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "debug_article_image_failure_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(
                        articleImageCardKeys,
                        "debug_article_image_failure_card",
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                text = "正文图片按加载失败显示",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.size(4.dp))
                            DisplayText(
                                text = "打开后，资讯正文里单独成块的图片不读缓存、不联网下载，直接显示「外部打开」按钮；地址能在应用内播放的视频显示「播放」。段落里的小图和表格里的图不受影响，后台缓存照常。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = articleImageForceFailure,
                            onCheckedChange = viewModel::setArticleImageForceFailure,
                            cliId = "settings.more.article_image_failure",
                        )
                    }
                }
            }
            item(key = "content_generation_debug_section_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "content_generation_debug_section_label") {
                UnifiedSectionLabelItem(
                    text = "内容生成调试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "debug_podcast_strategy_card") {
                val plusVolcengine = CloudPipelineLabel.podcastDebugMenuPlusVolcengine(podcastCloudDisplayName)
                val podcastStrategyOptions = listOf(
                    CloudInferenceDebugMode.DEEPSEEK_PLUS_DOUBAO to plusVolcengine,
                    CloudInferenceDebugMode.DOUBAO_ONLY to "仅火山引擎",
                )
                UnifiedMenuSettingRow(
                    label = "播客生成策略",
                    selectedText = podcastStrategyOptions.find { it.first == cloudInferenceDebugMode }?.second
                        ?: plusVolcengine,
                    description = "只影响之后新建、并且使用云端大模型的播客。已经开始或正在排队的任务不会改。",
                    onCardClick = { podcastStrategyMenuExpanded = true },
                    groupPosition = UnifiedCardGroupPosition.Single,
                    cliId = "settings.podcast.cloud_inference",
                ) {
                    UnifiedMenu(
                        expanded = podcastStrategyMenuExpanded,
                        onDismissRequest = { podcastStrategyMenuExpanded = false },
                    ) {
                        podcastStrategyOptions.forEach { (value, label) ->
                            UnifiedMenuItem(
                                text = { DisplayText(label) },
                                onClick = {
                                    podcastStrategyMenuExpanded = false
                                    viewModel.setCloudInferenceDebugMode(value)
                                },
                                selected = cloudInferenceDebugMode == value,
                                cliId = "settings.podcast.cloud_inference.option." + value.name,
                            )
                        }
                    }
                }
            }
            item(key = "advanced_debug_section_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "advanced_debug_section_label") {
                UnifiedSectionLabelItem(
                    text = "高级调试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "debug_opencl_chunk_warmup_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(
                        advancedCardKeys,
                        "debug_opencl_chunk_warmup_card",
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        UnifiedCardRow(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            leading = {
                                Column {
                                    DisplayText(
                                        text = "OpenCL 分块冷编译",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    DisplayText(
                                        text = "强制用 OpenCL 加载主模型，按 1、2、4，一直到 512 逐块预编译并写入磁盘。日志标记是 lightspot_mnn_jni 和 debugChunkWarmup。可能要几分钟，不要杀掉进程。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    openClChunkWarmupStatus?.let { status ->
                                        DisplayText(
                                            text = status,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            },
                            trailing = {
                                UnifiedCapsuleButton(
                                    cliId = "debug.opencl.chunk_warmup",
                                    onClick = {
                                        if (openClChunkWarmupBusy) return@UnifiedCapsuleButton
                                        openClChunkWarmupBusy = true
                                        openClChunkWarmupStatus = "进行中。请看推理任务列表。"
                                        scope.launch {
                                            val result = debugOpenClChunkWarmupWithTelemetry(context) {
                                                viewModel.debugOpenClSerialChunkWarmup()
                                            }
                                            openClChunkWarmupBusy = false
                                            openClChunkWarmupStatus = debugWarmupUserCopy(result.first) + "\n" + result.second
                                        }
                                    },
                                    icon = Icons.Default.Memory,
                                    text = if (openClChunkWarmupBusy) "编译中⋯" else "开始串行编译",
                                    enabled = !openClChunkWarmupBusy,
                                    loading = openClChunkWarmupBusy,
                                    loadingText = "编译中⋯",
                                )
                            },
                        )
                    }
                }
            }
            item(key = "debug_save_recent_log_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = moreSettingsDebugCardPosition(
                        advancedCardKeys,
                        "debug_save_recent_log_card",
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        UnifiedCardRow(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            leading = {
                                Column {
                                    DisplayText(
                                        text = "保存近期日志",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    DisplayText(
                                        text = "把近 24 小时的日志打包到系统下载目录。保存成功后，清空本机会话。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            },
                            trailing = {
                                UnifiedCapsuleButton(
                                    onClick = {
                                        if (saveRecentLogBusy) return@UnifiedCapsuleButton
                                        saveRecentLogBusy = true
                                        scope.launch {
                                            val result = debugExportRecentSession(context)
                                            saveRecentLogBusy = false
                                            showDisplayToast(context, result.message, Toast.LENGTH_SHORT)
                                        }
                                    },
                                    icon = Icons.Default.Save,
                                    text = if (saveRecentLogBusy) "保存中⋯" else "保存",
                                    enabled = !saveRecentLogBusy,
                                    loading = saveRecentLogBusy,
                                    loadingText = "保存中⋯",
                                    cliId = "debug.log.save",
                                )
                            },
                        )
                    }
                }
            }
        }
        val previewUi = upgradePreviewUi
        if (previewUi != null) {
            UnifiedBackHandler {
                upgradePreviewUi = null
            }
            DatabaseUpgradeScreen(
                ui = previewUi,
                onRetry = { upgradePreviewUi = DatabaseUpgradeDebugPreview.inProgress },
                onExit = { upgradePreviewUi = null },
            )
        }
    }
}
