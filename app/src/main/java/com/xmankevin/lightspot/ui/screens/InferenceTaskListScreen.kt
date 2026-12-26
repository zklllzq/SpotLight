package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.ExpandableContentMotion
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.business.BottomToolbarLabeledAction
import com.xmankevin.lightspot.ui.unified.UnifiedBottomCapsuleBar
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.bottomToolbarPortraitListBottomInset
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionDisabledColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import androidx.activity.compose.BackHandler
import com.xmankevin.lightspot.ui.unified.SettingsSubpageSystemBack
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.parseTaskCountProgress
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.ui.business.InferenceTaskDetailStatusAndBackendTags
import com.xmankevin.lightspot.ui.business.InferenceTaskStatusAndBackendTags
import com.xmankevin.lightspot.ui.business.TaskStatusCompletedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusFailedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusNotStartedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusPausedLabel
import com.xmankevin.lightspot.ui.business.TaskStatusPendingRetryLabel
import com.xmankevin.lightspot.ui.business.TaskStatusRunningLabel
import com.xmankevin.lightspot.ui.business.TaskStatusUnavailableLabel
import com.xmankevin.lightspot.util.power.resolveTaskEnergyMWh
import com.xmankevin.lightspot.util.power.readInstantDevicePowerMw
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.ui.business.AiUserProfileChangeDialog
import com.xmankevin.lightspot.ui.business.AiUserProfileChangeDisplayOrder
import com.xmankevin.lightspot.ui.business.computeAiUserProfileChangeDisplayOrder
import com.xmankevin.lightspot.ui.unified.UnifiedAnimatedVisibility
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedCheckbox
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.chrome.LocalBackToTopSuppressed
import com.xmankevin.lightspot.ui.unified.LocalFastScrolling
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.ui.business.inference.rememberActiveQueueTaskIds
import com.xmankevin.lightspot.ui.business.inference.rememberBackgroundPreVecLane
import com.xmankevin.lightspot.ui.business.inference.rememberBackgroundPreVecListStructure
import com.xmankevin.lightspot.ui.business.inference.rememberForegroundQueueStructure
import com.xmankevin.lightspot.data.llm.orchestration.laneState
import com.xmankevin.lightspot.ui.business.inference.rememberForegroundQueueTask
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.ui.unified.chrome.OverlayCompositionFreezeHost
import com.xmankevin.lightspot.ui.unified.chrome.rememberGlowGatedAction
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.collectAsStateWithBootstrap
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.async
import android.os.SystemClock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InferenceTaskListScreen(
    onBack: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenArticleByLink: (String) -> Unit = {},
    onNavigateToAiSearchResult: (List<String>) -> Unit = {},
    onNavigateToAiInsightScope: (List<String>) -> Unit = {},
    /** 成功播客历史卡片点击「前往」时调用，传入对应记录以便拉起该播客全页面；收起/返回时回到推理任务列表。 */
    onNavigateToPodcast: (InferenceTaskRecord) -> Unit = {},
    onRetryInterrupted: (InterruptedTaskDescriptor) -> Unit = {},
    onRetryFailedTranslation: (String) -> Unit = {},
    /** 横竖屏都走子栈 L3（与 HDR / 设置进资讯同一套 ChildPaneStackOverlay）。 */
    onOpenTaskDetail: (String) -> Unit = {},
    /** 子栈 L3 盖住本列表时让位系统返回；null 则读 [LocalSettingsL2SystemBackCovered]。 */
    coveredByUpperLayer: Boolean? = null,
) {
    val isPaneActive = LocalPaneActive.current
    val settingsChildOverlayActive = LocalSettingsChildOverlayActive.current
    val adaptiveInfo = LocalAdaptiveInfo.current
    val isLargeScreen = adaptiveInfo?.canUseDoublePane == true
    val viewModel: InferenceTaskListViewModel = viewModel(factory = InferenceTaskListViewModel.Factory())
    val context = LocalContext.current
    val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
    val displayTitlesByLink by viewModel.displayTitlesByLink.collectAsStateWithLifecycle()
    val existingPodcastEntryIds by viewModel.existingPodcastEntryIds.collectAsStateWithLifecycle()
    val filterPrefs by viewModel.filterPrefs.collectAsStateWithLifecycle()
    val inboxTriageCapabilityEnabled by viewModel.inboxTriageCapabilityEnabled.collectAsStateWithLifecycle()
    val selectedDateLabels = filterPrefs.selectedDateLabels
    val selectedCapabilityKeys = filterPrefs.selectedCapabilityKeys
    val selectedStatusFilter = filterPrefs.selectedStatus
    val selectedCapabilities = remember(selectedCapabilityKeys) {
        selectedCapabilityKeys.mapNotNull { AiCapability.fromKey(it) }.toSet()
    }
    val foregroundStructure = rememberForegroundQueueStructure()
    val backgroundPreVecStructure = rememberBackgroundPreVecListStructure()
    // 仅在前台队列结构（id 列表/顺序）变化时取 snapshot，phase/progress 更新不触发整表重组。
    // running/queued item 内部各自经 rememberForegroundQueueTask(taskId) per-task 订阅自己的 state。
    val foregroundTaskSnap = remember(foregroundStructure) {
        viewModel.snapshotForegroundQueue()
    }
    val foregroundRunningTasks = foregroundTaskSnap.first
    val foregroundQueuedTasks = foregroundTaskSnap.second
    val foregroundTasksById = remember(foregroundTaskSnap) {
        (foregroundRunningTasks + foregroundQueuedTasks).associateBy { it.taskId }
    }
    // 列表已有历史时预热详情 bootstrap，避免子栈详情首帧 loaded=null 误 onBack。
    LaunchedEffect(historyRecords) {
        if (historyRecords.isNotEmpty()) {
            inferenceDetailHistoryHolder.lastValue = historyRecords
        }
    }
    val entryScope = com.xmankevin.lightspot.ui.unified.LocalEntryScope.current
    fun openTaskDetail(taskId: String, seed: InferenceTaskRecord? = null) {
        com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore.noteOpenedAnchor(
            com.xmankevin.lightspot.ui.unified.EntryAnchorStore.scoped(entryScope, taskId),
        )
        NavigationPerfBooster.onNavigationStart()
        if (seed != null) {
            inferenceDetailHistoryHolder.lastValue =
                (listOf(seed) + historyRecords).distinctBy { it.taskId }
        } else if (historyRecords.isNotEmpty()) {
            inferenceDetailHistoryHolder.lastValue = historyRecords
        }
        onOpenTaskDetail(taskId)
    }
    val foregroundRunningIds = foregroundStructure.runningTaskIds
    val foregroundQueuedIds = foregroundStructure.queuedTaskIds
    val backgroundPreVecLanes = backgroundPreVecStructure.visibleLanes
    val interruptedTasksRaw by viewModel.interruptedTasks.collectAsStateWithLifecycle()
    var isEditMode by remember { mutableStateOf(false) }
    /**
     * 进退编辑时卡片高度会变（勾选框/按钮/标签换行）；此窗口内 Lazy placement 用 snap，
     * 让下方卡片立刻跟高，间距不因柔和档弹簧挪位被拉开。
     */
    var editModePlacementSnap by remember { mutableStateOf(false) }
    var editModeToggleSeen by remember { mutableStateOf(false) }
    LaunchedEffect(isEditMode) {
        if (!editModeToggleSeen) {
            editModeToggleSeen = true
            return@LaunchedEffect
        }
        editModePlacementSnap = true
        delay(InferenceTaskListAnimationDurationMs.toLong())
        editModePlacementSnap = false
    }
    /** 已中断任务中选中的 taskId 集合 */
    var selectedTaskIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** 历史记录中选中的记录唯一键集合（taskId+completedAt，避免同一文章多条记录被一并选中/删除） */
    var selectedHistoryRecordKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** 正在执行删除动画的历史记录唯一键，动画结束后再从 DataStore 移除 */
    var pendingRemoveHistoryKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** 正在执行删除动画的已中断任务 taskId，动画结束后再从 DataStore 移除 */
    var pendingRemoveInterruptedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    /**
     * 批量删除确认：overlay 退场后若 [showBulkDeleteConfirm] 卡在 true（entry 已 clear），
     * 再点删除只是赋值 true 无重组，表现为「热区命中、有回调、无弹窗」。
     * 每次打开递增 [bulkDeleteConfirmEpoch]，用 [key] 强制卸掉旧 Host 再挂新 owner。
     */
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var bulkDeleteConfirmEpoch by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val deleteAnimationDurationMs = 300

    var prevRunningCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(foregroundRunningIds.size) {
        val runningCount = foregroundRunningIds.size
        if (runningCount < prevRunningCount) viewModel.notifyRunningCountDecreased()
        prevRunningCount = runningCount
    }
    val activeTaskIds = rememberActiveQueueTaskIds()
    val pendingRemovalIds by viewModel.interruptedPendingRemovalIds.collectAsStateWithLifecycle()
    val interruptedTasks = remember(interruptedTasksRaw, activeTaskIds, historyRecords, pendingRemovalIds) {
        visibleInterruptedTasksForList(
            interrupted = interruptedTasksRaw,
            activeTaskIds = activeTaskIds,
            historyRecords = historyRecords,
            pendingRemovalIds = pendingRemovalIds,
        )
    }
    val interruptedTasksSorted = remember(interruptedTasks) {
        sortInterruptedTasks(interruptedTasks)
    }
    val activeTaskEpochMs = remember(
        foregroundRunningIds.size,
        foregroundQueuedIds.size,
        backgroundPreVecLanes.size,
    ) { System.currentTimeMillis() }
    val dateLabels = remember(
        historyRecords,
        interruptedTasks,
        foregroundRunningTasks,
        foregroundQueuedTasks,
        backgroundPreVecLanes,
    ) {
        collectInferenceTaskDateLabels(
            historyRecords = historyRecords,
            interruptedTasks = interruptedTasks,
            runningTasks = foregroundRunningTasks,
            queuedTasks = foregroundQueuedTasks,
            backgroundLanes = backgroundPreVecLanes,
        )
    }
    val capabilityOptions = remember(
        historyRecords,
        interruptedTasks,
        foregroundRunningTasks,
        foregroundQueuedTasks,
    ) {
        collectInferenceTaskCapabilityOptions(
            historyRecords = historyRecords,
            interruptedTasks = interruptedTasks,
            runningTasks = foregroundRunningTasks,
            queuedTasks = foregroundQueuedTasks,
        )
    }
    val filtered = remember(
        backgroundPreVecLanes,
        foregroundRunningIds,
        foregroundQueuedIds,
        foregroundTasksById,
        interruptedTasksSorted,
        historyRecords,
        selectedDateLabels,
        selectedCapabilities,
        selectedStatusFilter,
        activeTaskEpochMs,
    ) {
        deriveInferenceTaskListFiltered(
            backgroundLanes = backgroundPreVecLanes,
            runningIds = foregroundRunningIds,
            queuedIds = foregroundQueuedIds,
            tasksById = foregroundTasksById,
            interruptedTasksSorted = interruptedTasksSorted,
            historyRecords = historyRecords,
            selectedDateLabels = selectedDateLabels,
            selectedCapabilities = selectedCapabilities,
            selectedStatusFilter = selectedStatusFilter,
            activeEpochMs = activeTaskEpochMs,
        )
    }
    val filteredBackgroundLanes = filtered.backgroundLanes
    val filteredRunningIds = filtered.runningIds
    val filteredQueuedIds = filtered.queuedIds
    val filteredInterruptedTasks = filtered.interruptedTasks
    val filteredHistoryRecords = filtered.historyRecords

    val taskListState = listState
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    val hasBackgroundTasks = backgroundPreVecLanes.isNotEmpty()
    val hasAnyContent = hasBackgroundTasks ||
        foregroundRunningIds.isNotEmpty() ||
        foregroundQueuedIds.isNotEmpty() ||
        interruptedTasks.isNotEmpty() ||
        historyRecords.isNotEmpty()
    val hasFilteredContent = filtered.hasAny

    val backgroundLaneKeys = remember(filteredBackgroundLanes) { filteredBackgroundLanes.map { it.key } }
    val interruptedIds = remember(filteredInterruptedTasks) { filteredInterruptedTasks.map { it.taskId } }
    val filteredHistoryRecordKeys = remember(filteredHistoryRecords, historyRecords) {
        filteredHistoryRecords.map { viewModel.recordKey(it) }
    }
    val historyRecordByKey = remember(historyRecords) {
        historyRecords.associateBy { viewModel.recordKey(it) }
    }
    val interruptedTaskById = remember(filteredInterruptedTasks, interruptedTasksSorted) {
        (filteredInterruptedTasks + interruptedTasksSorted).associateBy { it.taskId }
    }
    val listRows = remember(
        backgroundLaneKeys,
        filteredRunningIds,
        filteredQueuedIds,
        interruptedIds,
        filteredHistoryRecords,
    ) {
        buildInferenceTaskListRows(
            backgroundLaneKeys = backgroundLaneKeys,
            filteredRunningIds = filteredRunningIds,
            filteredQueuedIds = filteredQueuedIds,
            interruptedIds = interruptedIds,
            filteredHistoryRecords = filteredHistoryRecords,
            recordKeyOf = { viewModel.recordKey(it) },
        )
    }
    val listMotionPolicy = rememberInferenceTaskListMotionPolicy(
        rowLazyKeys = listRows.map { it.lazyKey },
        forceSnapPlacement = editModePlacementSnap,
        listState = taskListState,
    )

    val exitEditMode = {
        isEditMode = false
        selectedTaskIds = emptySet()
        selectedHistoryRecordKeys = emptySet()
    }
    // 数据源更新后同帧清除 pendingRemove*，使底部 padding 与列表内容一次收起到最终位置，避免位移两次
    LaunchedEffect(historyRecords, interruptedTasks, pendingRemoveHistoryKeys, pendingRemoveInterruptedIds) {
        if (pendingRemoveHistoryKeys.isEmpty() && pendingRemoveInterruptedIds.isEmpty()) return@LaunchedEffect
        val currentRecordKeys = historyRecords.map { viewModel.recordKey(it) }.toSet()
        val currentInterruptedIds = interruptedTasks.map { it.taskId }.toSet()
        if (pendingRemoveHistoryKeys.none { it in currentRecordKeys } && pendingRemoveInterruptedIds.none { it in currentInterruptedIds }) {
            pendingRemoveHistoryKeys = emptySet()
            pendingRemoveInterruptedIds = emptySet()
        }
    }
    SettingsSubpageSystemBack(
        onBack = onBack,
        enabled = isPaneActive,
        coveredByUpperLayer = coveredByUpperLayer,
    )
    BackHandler(enabled = isEditMode) { exitEditMode() }

    val allHistoryRecordKeys = historyRecords.map { viewModel.recordKey(it) }.toSet()
    val allSelected = (interruptedTasks.isEmpty() || selectedTaskIds.containsAll(interruptedTasks.map { it.taskId }.toSet())) &&
        (historyRecords.isEmpty() || selectedHistoryRecordKeys.containsAll(allHistoryRecordKeys))
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val editModeListBottomInset = bottomToolbarPortraitListBottomInset(navBarBottom, contentGap = 16.dp)
    val canDeleteSelection = selectedTaskIds.isNotEmpty() || selectedHistoryRecordKeys.isNotEmpty()

    fun performBulkDelete() {
        val toRemoveInterrupted = selectedTaskIds.intersect(
            interruptedTasks.map { it.taskId }.toSet(),
        )
        pendingRemoveHistoryKeys = selectedHistoryRecordKeys
        pendingRemoveInterruptedIds = toRemoveInterrupted
        scope.launch {
            kotlinx.coroutines.delay(deleteAnimationDurationMs.toLong())
            viewModel.removeHistoryAndInterrupted(
                pendingRemoveHistoryKeys,
                pendingRemoveInterruptedIds,
            )
            selectedTaskIds = emptySet()
            selectedHistoryRecordKeys = emptySet()
            isEditMode = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalBackToTopSuppressed provides settingsChildOverlayActive,
        ) {
        UnifiedTopBarPageShell(
            backplateAlpha = topBarBackplateAlphaValue,
            modifier = Modifier.fillMaxSize(),
            // 仅停 shell chrome 注册（避免与 L3 详情 shell 抢采样源）；顶栏照常绘制，
            // 由 detailEnter 滑入的详情页正常盖住。与其它 L2→L3（SettingsL2Content /
            // ChildPaneStackOverlay / ArticleDetailOverlay）一致；提前隐藏会在滑入的 ~300ms
            // 里露出「列表顶栏凭空消失」。
            reportShellChrome = !settingsChildOverlayActive,
            topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = "推理任务列表",
                onBack = if (isEditMode) exitEditMode else onBack,
                backCliHitId = "nav.settings.back",
                backIcon = if (isEditMode) Icons.Default.Close else null,
                belowToolbarContent = if (hasAnyContent) {
                    {
                        InferenceTaskListFilterDropdownBar(
                            selectedDateLabels = selectedDateLabels,
                            selectedCapabilities = selectedCapabilities,
                            selectedStatus = selectedStatusFilter,
                            dateLabels = dateLabels,
                            capabilityOptions = capabilityOptions,
                            onDateToggle = viewModel::toggleDateLabel,
                            onCapabilityToggle = viewModel::toggleCapability,
                            onStatusSelected = viewModel::setStatusFilter,
                        )
                    }
                } else {
                    null
                },
                actions = {
                    if (historyRecords.isNotEmpty() || interruptedTasks.isNotEmpty()) {
                        AnimatedContent(
                            targetState = isEditMode,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing))
                                    .togetherWith(fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing)))
                            },
                            label = "editDoneButton"
                        ) { editing ->
                            UnifiedCircleButton(
                                onClick = {
                                    isEditMode = !isEditMode
                                    if (!isEditMode) {
                                    selectedTaskIds = emptySet()
                                    selectedHistoryRecordKeys = emptySet()
                                }
                                },
                                icon = if (editing) Icons.Default.Check else Icons.Default.Edit,
                                contentDescription = if (editing) "完成" else "编辑",
                                cliId = "settings.inference.edit",
                            )
                        }
                    }
                }
            )
        },
        overlay = { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                val listBackToTopVisible = hasAnyContent && hasFilteredContent && isPaneActive
                if (listBackToTopVisible) {
                    UnifiedBackToTop(
                        listState = taskListState,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp),
                        cliId = "list.top.inference_tasks",
                        itemSizeLedgerKey = filterPrefs to isEditMode,
                        onShowToolbar = null,
                    )
                }
                InferenceTaskListEditModeActionBar(
                    visible = isEditMode,
                    allSelected = allSelected,
                    canDeleteSelection = canDeleteSelection,
                    onToggleSelectAll = {
                        if (allSelected) {
                            selectedTaskIds = emptySet()
                            selectedHistoryRecordKeys = emptySet()
                        } else {
                            selectedTaskIds = interruptedTasks.map { it.taskId }.toSet()
                            selectedHistoryRecordKeys = allHistoryRecordKeys
                        }
                    },
                    onDeleteSelected = {
                        bulkDeleteConfirmEpoch += 1
                        showBulkDeleteConfirm = true
                        android.util.Log.i(
                            "LightSpot/InferenceEdit",
                            "bulk_delete_confirm_show epoch=$bulkDeleteConfirmEpoch",
                        )
                    },
                    onDeleteWithEmptySelection = {
                        android.util.Log.i("LightSpot/InferenceEdit", "bulk_delete_empty_selection")
                        showDisplayToast(context, "请先选择要删除的记录", Toast.LENGTH_SHORT)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        },
        content = { topBarHeight ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .fillMaxWidth()
                .testTag("inference_task_list_screen")
                .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .fillMaxWidth()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { }
            ) {
                    val taskListContent = @Composable { boxModifier: Modifier ->
                        Box(modifier = boxModifier) {
                        // 仅当「有待删项且数据源尚未更新」时保留底部占位，数据更新后与列表同帧收起 padding，避免位移两次
                        val pendingRemovesStillInList = (pendingRemoveHistoryKeys.isNotEmpty() && pendingRemoveHistoryKeys.any { key -> historyRecords.any { viewModel.recordKey(it) == key } }) ||
                            (pendingRemoveInterruptedIds.isNotEmpty() && pendingRemoveInterruptedIds.any { id -> interruptedTasks.any { it.taskId == id } })
                        val keepBottomPaddingForPendingRemove = (pendingRemoveHistoryKeys.isNotEmpty() || pendingRemoveInterruptedIds.isNotEmpty()) && pendingRemovesStillInList
                        val listContentPadding = PaddingValues(
                            top = topBarHeight + SettingsSubpageFirstContentTopGap,
                            start = 16.dp,
                            end = 16.dp,
                            bottom = (if (isEditMode || keepBottomPaddingForPendingRemove) {
                                editModeListBottomInset
                            } else {
                                16.dp
                            }) + pageBottomEdgeClearance(),
                        )
                        // 推理任务列表也接入统一快速滚动检测，用于控制图片/渲染降质，优先保证滑动流畅
                        ProvideUnifiedListScroll(listState = taskListState, surface = "inference_tasks") {
                        Box(modifier = Modifier.fillMaxSize()) {
                        com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(taskListState) { taskId ->
                            listRows.indexOfFirst { it.anchorTaskId() == taskId }.takeIf { it >= 0 }
                        }
                        LazyColumn(
                            state = taskListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = listContentPadding
                        ) {
                            items(
                                listRows,
                                key = { it.lazyKey },
                                contentType = { it.contentType },
                            ) { row ->
                                when (row) {
                                    is InferenceTaskListRow.SectionHeader -> {
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = 0.dp,
                                        ) {
                                            UnifiedSectionLabelItem(
                                                text = row.label,
                                                modifier = inferenceTaskListStaticItemModifier(),
                                            )
                                        }
                                    }
                                    is InferenceTaskListRow.SectionSpacer -> {
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = 0.dp,
                                        ) {
                                            UnifiedSectionLabelSpacerItem(
                                                modifier = inferenceTaskListStaticItemModifier(),
                                            )
                                        }
                                    }
                                    is InferenceTaskListRow.BackgroundLane -> {
                                        val lane = BackgroundPreVecLane.fromKey(row.laneKey) ?: return@items
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = if (row.cardTopSpacing) InferenceTaskListCardSpacing else 0.dp,
                                        ) {
                                            BackgroundPreVecLaneLazyItem(
                                                lane = lane,
                                                taskSnapshot = null,
                                                onRetry = { viewModel.retryFailedBackgroundTask(lane) },
                                            )
                                        }
                                    }
                                    is InferenceTaskListRow.RunningTask -> {
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = if (row.cardTopSpacing) InferenceTaskListCardSpacing else 0.dp,
                                        ) {
                                            ForegroundRunningTaskLazyItem(
                                                taskId = row.taskId,
                                                taskSnapshot = null,
                                                onOpenDetail = { openTaskDetail(row.taskId) },
                                                onCancel = viewModel::cancelForegroundTask,
                                            )
                                        }
                                    }
                                    is InferenceTaskListRow.QueuedTask -> {
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = if (row.cardTopSpacing) InferenceTaskListCardSpacing else 0.dp,
                                        ) {
                                            ForegroundQueuedTaskLazyItem(
                                                taskId = row.taskId,
                                                taskSnapshot = null,
                                                onOpenDetail = { openTaskDetail(row.taskId) },
                                            )
                                        }
                                    }
                                    is InferenceTaskListRow.InterruptedTask -> {
                                        val desc = interruptedTaskById[row.taskId] ?: return@items
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = if (row.cardTopSpacing) InferenceTaskListCardSpacing else 0.dp,
                                        ) {
                                            Box(Modifier.fillMaxWidth()) {
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = row.taskId !in pendingRemoveInterruptedIds,
                                                    exit = slideOutHorizontally(
                                                        targetOffsetX = { -it },
                                                        animationSpec = tween(deleteAnimationDurationMs, easing = FastOutSlowInEasing),
                                                    ) + fadeOut(tween(deleteAnimationDurationMs)),
                                                ) {
                                                    InterruptedTaskCard(
                                                        descriptor = desc,
                                                        onRetry = { onRetryInterrupted(desc) },
                                                        onDelete = {
                                                            viewModel.removeInterrupted(desc.taskId)
                                                        },
                                                        isEditMode = isEditMode,
                                                        isSelected = row.taskId in selectedTaskIds,
                                                        onToggleSelect = {
                                                            selectedTaskIds = if (row.taskId in selectedTaskIds) {
                                                                selectedTaskIds - row.taskId
                                                            } else {
                                                                selectedTaskIds + row.taskId
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    is InferenceTaskListRow.HistoryRecord -> {
                                        val record = historyRecordByKey[row.recordKey] ?: return@items
                                        InferenceTaskListLazyItem(
                                            motion = listMotionPolicy.motionForKey(row.lazyKey),
                                            topSpacing = if (row.cardTopSpacing) InferenceTaskListCardSpacing else 0.dp,
                                        ) {
                                            Box(Modifier.fillMaxWidth()) {
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = row.recordKey !in pendingRemoveHistoryKeys,
                                                    exit = slideOutHorizontally(
                                                        targetOffsetX = { -it },
                                                        animationSpec = tween(deleteAnimationDurationMs, easing = FastOutSlowInEasing),
                                                    ) + fadeOut(tween(deleteAnimationDurationMs)),
                                                ) {
                                                    InferenceTaskHistoryCard(
                                                        inboxTriageCapabilityEnabled = inboxTriageCapabilityEnabled,
                                                        record = record,
                                                        displayTitle = record.articleLink?.let {
                                                            displayTitlesByLink[it] ?: record.articleTitle
                                                        } ?: record.articleTitle,
                                                        podcastEntryExists = if (record.taskType in listOf("文章播客", "每日播客", "话题播客")) {
                                                            record.taskId in existingPodcastEntryIds
                                                        } else {
                                                            true
                                                        },
                                                        onClick = rememberGlowGatedAction {
                                                            openTaskDetail(record.taskId, seed = record)
                                                        },
                                                        onNavigateGo = rememberGlowGatedAction {
                                                            com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore.noteOpenedAnchor(
                                                                com.xmankevin.lightspot.ui.unified.EntryAnchorStore.scoped(entryScope, record.taskId),
                                                            )
                                                            val links = record.searchResultLinks
                                                            when {
                                                                record.taskType in listOf("文章播客", "每日播客", "话题播客") ->
                                                                    onNavigateToPodcast(record)
                                                                record.taskType == "AI 搜索" && !links.isNullOrEmpty() ->
                                                                    onNavigateToAiSearchResult(links)
                                                                record.taskType == "AI 速览" && !record.aiInsightArticleLinks.isNullOrEmpty() ->
                                                                    onNavigateToAiInsightScope(record.aiInsightArticleLinks)
                                                                else -> record.articleLink?.let { link -> onOpenArticleByLink(link) }
                                                            }
                                                        },
                                                        isEditMode = isEditMode,
                                                        isSelected = row.recordKey in selectedHistoryRecordKeys,
                                                        onToggleSelect = {
                                                            selectedHistoryRecordKeys = if (row.recordKey in selectedHistoryRecordKeys) {
                                                                selectedHistoryRecordKeys - row.recordKey
                                                            } else {
                                                                selectedHistoryRecordKeys + row.recordKey
                                                            }
                                                        },
                                                        onRetryFailedTranslation = {
                                                            record.articleLink?.let(onRetryFailedTranslation)
                                                        },
                                                        onRerunInboxTriage = {
                                                            viewModel.forceInboxTriageFromUser()
                                                        },
                                                        onLongClick = {
                                                            isEditMode = true
                                                            selectedHistoryRecordKeys = setOf(row.recordKey)
                                                            selectedTaskIds = emptySet()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        UnifiedAnimatedVisibility(
                            visible = !hasAnyContent || !hasFilteredContent,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topBarHeight + SettingsSubpageFirstContentTopGap),
                            label = "inference_task_list_empty",
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                UnifiedEmptyState(
                                    text = if (!hasAnyContent) "当前没有推理任务" else "无匹配的推理任务",
                                    icon = if (!hasAnyContent) {
                                        Icons.Default.PendingActions
                                    } else {
                                        Icons.Default.FilterList
                                    },
                                )
                            }
                        }
                        }
                    }
                }
            }

                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        OverlayCompositionFreezeHost(
                            // 竖屏推理详情与其它 L3 一样走 ChildPaneStackOverlay；
                            // 勿冻本列表（GPU 冻结退出 blit 会导致返回后 scroll 闪跳）。
                            // 横屏子栈 overlay 仍走 freeze。全局面板是独立 window，不卸树、不走 FreezeHost。
                            freezeActive = settingsChildOverlayActive && isLargeScreen,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            taskListContent(Modifier.fillMaxSize())
                        }
                    }
            }
        }
        },
    )
        }

    if (showBulkDeleteConfirm) {
        key(bulkDeleteConfirmEpoch) {
            UnifiedDeleteConfirmDialog(
                onDismissRequest = {
                    android.util.Log.i(
                        "LightSpot/InferenceEdit",
                        "bulk_delete_confirm_dismiss epoch=$bulkDeleteConfirmEpoch",
                    )
                    showBulkDeleteConfirm = false
                },
                text = "确定要删除所选任务记录吗？仅移除列表记录，不删除已生成的摘要、译文等内容。",
                onConfirm = {
                    android.util.Log.i(
                        "LightSpot/InferenceEdit",
                        "bulk_delete_confirm_ok epoch=$bulkDeleteConfirmEpoch",
                    )
                    showBulkDeleteConfirm = false
                    performBulkDelete()
                },
            )
        }
    }
    }
}

