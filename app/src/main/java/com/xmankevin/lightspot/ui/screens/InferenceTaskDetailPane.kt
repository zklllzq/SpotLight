package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.ui.unified.SettingsSubpageSystemBack
import androidx.compose.animation.core.FastOutSlowInEasing
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.ui.business.InferenceTaskDetailStatusAndBackendTags
import com.xmankevin.lightspot.util.power.resolveTaskEnergyMWh
import com.xmankevin.lightspot.util.power.readInstantDevicePowerMw
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.rememberScrollStateScrolledPx
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.business.inference.rememberBackgroundPreVecListStructure
import com.xmankevin.lightspot.ui.business.inference.rememberForegroundQueueStructure
import com.xmankevin.lightspot.ui.business.inference.rememberForegroundQueueTask
import com.xmankevin.lightspot.data.llm.orchestration.toPreviewRecord
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.collectAsStateWithBootstrap
import com.xmankevin.lightspot.ui.adaptive.rememberShellColumnScroll
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 推理详情 pageKey 前缀；实际 key 为 "inference:$taskId"。 */
private const val INFERENCE_DETAIL_PAGE_KEY_PREFIX = "inference:"

/** 推理详情 historyRecords 进程级 bootstrap：旋转重挂首帧用上次值兜底，避免 record==null 误 onBack。 */
internal val inferenceDetailHistoryHolder =
    RotationBootstrapHolder<List<InferenceTaskRecord>>(emptyList())
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InferenceTaskDetailPane(
    taskId: String,
    onBack: () -> Unit,
    scrollSaveKey: String,
) {
    val navVm: AppShellNavigationViewModel = viewModel()
    val scroll = rememberShellColumnScroll(scrollSaveKey, navVm.scrollStore)
    val isPaneActive = com.xmankevin.lightspot.ui.adaptive.LocalPaneActive.current
    val viewModel: InferenceTaskListViewModel = viewModel(factory = InferenceTaskListViewModel.Factory())
    val historyRecordsLoaded by viewModel.historyRecords
        .collectAsStateWithBootstrap(holder = inferenceDetailHistoryHolder, shouldCache = { it.isNotEmpty() })
    val historyRecords = InferenceTaskDetailOpenPolicy.resolveHistoryRecords(
        flowValue = historyRecordsLoaded,
        holderValue = inferenceDetailHistoryHolder.lastValue,
    )
    val historyEmissionReceived = historyRecordsLoaded != null
    val liveTask = rememberForegroundQueueTask(taskId)
    val record = remember(taskId, historyRecords, liveTask) {
        historyRecords.find { it.taskId == taskId } ?: liveTask?.toPreviewRecord()
    }
    val pageKey = remember(taskId) { "$INFERENCE_DETAIL_PAGE_KEY_PREFIX$taskId" }
    val presentedOnEnter = remember(pageKey) {
        RotationPageStatePreserver.stateFor(pageKey).presented
    }
    LaunchedEffect(record) {
        if (record != null) {
            RotationPageStatePreserver.stateFor(pageKey).presented = true
        }
    }
    if (record == null) {
        if (InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = presentedOnEnter,
                historyEmissionReceived = historyEmissionReceived,
                recordFound = false,
                hasNonEmptyHistorySnapshot = historyRecords.isNotEmpty(),
            )
        ) {
            // 已有非空历史仍无该 task：真正缺失，退回列表。
            LaunchedEffect(taskId, historyEmissionReceived, historyRecords.size) { onBack() }
        }
        // 历史尚未就绪 / 旋转重挂等待 bootstrap：占位，勿误 onBack。
        Box(Modifier.fillMaxSize())
        return
    }
    if (isPaneActive) {
        SettingsSubpageSystemBack(onBack = onBack, coveredByUpperLayer = false)
    }
    UnifiedTopBarPageShell(
        modifier = Modifier.fillMaxSize(),
        reportShellChrome = true,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = "推理执行情况",
                onBack = onBack,
                backCliHitId = "nav.settings.back",
            )
        },
        overlay = { _ ->
            if (isPaneActive) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val scope = rememberCoroutineScope()
                val density = LocalDensity.current
                UnifiedBackToTop(
                    scrolledPx = rememberScrollStateScrolledPx(scroll),
                    viewportHeight = with(density) { maxHeight.roundToPx() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp),
                    cliId = "list.top.inference_tasks",
                    onClick = { scope.launch { scroll.animateScrollTo(0) } },
                )
            }
            }
        },
        content = { topBarHeight ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground()),
            ) {
                InferenceTaskDetailDashboard(
                    record = record,
                    modifier = Modifier.fillMaxSize(),
                    scrollState = scroll,
                    topScrollPadding = topBarHeight + SettingsSubpageFirstContentTopGap,
                )
            }
        },
    )
}

@Composable
internal fun InferenceTaskDetailDashboard(
    record: InferenceTaskRecord,
    modifier: Modifier = Modifier,
    scrollState: androidx.compose.foundation.ScrollState,
    topScrollPadding: Dp? = null,
) {
    val scroll = scrollState

    val foregroundStructure = rememberForegroundQueueStructure()
    val backgroundPreVecStructure = rememberBackgroundPreVecListStructure()
    val activeTaskCount =
        foregroundStructure.runningTaskIds.size + backgroundPreVecStructure.visibleLanes.size

    val detailMetrics = remember(
        record.taskId,
        record.backend,
        record.taskType,
        record.modelPipeline,
        record.pipelineDescription,
        record.tokensPerSec,
        record.totalTokens,
        record.itemCount,
        record.durationMs,
        record.firstTokenMs,
        record.streamMs,
        record.stageEvents,
    ) {
        com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.resolveDetailMetrics(record)
    }
    val backendMode = remember(record.backend) {
        InferenceBackendLabels.detailBackendMode(record.backend)
    }
    val isTaskRunning = record.success == null
    val powerContext = LocalContext.current
    val isPaneActive = LocalPaneActive.current
    var livePowerMw by remember(record.taskId, isTaskRunning, backendMode) { mutableStateOf<Double?>(null) }
    LaunchedEffect(isPaneActive, isTaskRunning, record.taskId, backendMode) {
        if (!isPaneActive || !isTaskRunning || backendMode != InferenceBackendLabels.DetailBackendMode.OnDevice) {
            livePowerMw = null
            return@LaunchedEffect
        }
        while (true) {
            livePowerMw = readInstantDevicePowerMw(powerContext)
            kotlinx.coroutines.delay(2_000)
        }
    }
    val context = LocalContext.current
    val executionReport = remember(
        record.taskId,
        record.completedAt,
        record.durationMs,
        record.totalTokens,
        record.tokensPerSec,
        record.backend,
        record.stageEvents,
        record.modelPipeline,
        record.pipelineDescription,
        record.executionLogLines,
        record.runtimeSnapshot,
    ) {
        InferenceExecutionReport.buildReport(record, context)
    }
    val logMetadataSummary = remember(
        record.taskId,
        record.completedAt,
        record.backend,
        record.taskType,
        record.durationMs,
        record.modelPipeline,
        record.pipelineDescription,
        record.runtimeSnapshot,
    ) {
        InferenceExecutionReport.formatMetadataSummaryLine(record, context)
    }
    val combinedLogDetailText = remember(
        record.taskId,
        record.completedAt,
        record.executionLogLines,
        record.backend,
        record.durationMs,
        record.runtimeSnapshot,
        record.modelPipeline,
        record.pipelineDescription,
    ) {
        InferenceExecutionReport.formatCombinedLogDetailText(record, context)
    }

    val contentInset = AdaptiveLayoutTokens.SettingsChildPaneContentInset
    val firstTopSpacer = topScrollPadding ?: contentInset
    ProvideUnifiedListScroll(scrollState = scroll, surface = "inference_detail") {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = contentInset),
    ) {
        Spacer(modifier = Modifier.height(firstTopSpacer))
        // 1. Header
        Column(modifier = Modifier.fillMaxWidth()) {
            DisplayText(
                text = record.taskType,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            InferenceTaskDetailStatusAndBackendTags(
                success = record.success,
                partialSuccess = record.partialSuccess,
                backendOrPipeline = InferenceBackendLabels.cardBackendLabel(
                    record.backend,
                    record.modelPipeline,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            val timeStr = remember(record.completedAt) {
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                sdf.format(java.util.Date(record.completedAt))
            }
            DisplayText(
                text = "完成时间：$timeStr",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Metrics Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCard(
                title = detailMetrics.throughputTitle,
                value = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.metricValueForCard(
                    detailMetrics.throughput,
                ),
                label = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.metricLabelForCard(
                    detailMetrics.throughput,
                ),
                onClick = {},
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            val durationS = record.durationMs / 1000.0
            val displayDuration = if (durationS > 0) String.format(java.util.Locale.US, "%.1fs", durationS) else "--"
            MetricCard(
                title = "总共耗时",
                value = displayDuration,
                label = "推理时间",
                onClick = {},
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            MetricCard(
                title = detailMetrics.secondaryTitle,
                value = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.metricValueForCard(
                    detailMetrics.secondary,
                ),
                label = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.metricLabelForCard(
                    detailMetrics.secondary,
                ),
                onClick = {},
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            MetricCard(
                title = if (isTaskRunning && backendMode == InferenceBackendLabels.DetailBackendMode.OnDevice) {
                    "功耗采样"
                } else {
                    "功耗开销"
                },
                value = when {
                    isTaskRunning && backendMode == InferenceBackendLabels.DetailBackendMode.OnDevice -> {
                        livePowerMw?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "—"
                    }
                    durationS > 0 -> {
                        String.format(
                            java.util.Locale.US,
                            "%.2f",
                            resolveTaskEnergyMWh(
                                record = record,
                                context = powerContext,
                                modelPipeline = record.modelPipeline ?: detailMetrics.throughput.modelLabel,
                            ),
                        )
                    }
                    else -> "—"
                },
                label = if (isTaskRunning && backendMode == InferenceBackendLabels.DetailBackendMode.OnDevice) "mW" else "mW·h",
                onClick = {},
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (backendMode) {
            InferenceBackendLabels.DetailBackendMode.PureCloud -> {
                UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        DisplayText(
                            text = "云端 API 分步耗时",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        CloudApiStepCards(record = record)
                    }
                }
            }
            InferenceBackendLabels.DetailBackendMode.Hybrid -> {
                UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        DisplayText(
                            text = "端云协同分步耗时",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        PodcastPipelineStepCards(
                            record = record,
                            resolveStages = { com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge.resolveHybridStagesForRecord(it) },
                        )
                    }
                }
            }
            InferenceBackendLabels.DetailBackendMode.OnDevice -> {
                if (record.taskType.contains("播客")) {
                    UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            DisplayText(
                                text = "端侧播客分步耗时",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            PodcastPipelineStepCards(
                                record = record,
                                resolveStages = {
                                    com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
                                        .resolveOnDeviceStagesForRecord(it)
                                        .orEmpty()
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                } else {
                    UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            DisplayText(
                                text = "端侧推理阶段时间轴",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            InferencePhaseTimeline(record = record)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        DisplayText(
                            text = "推理指标明细",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        InferenceTaskMetricsPanel(record = record, context = context)
                    }
                }
            }
        }

        if (backendMode != InferenceBackendLabels.DetailBackendMode.OnDevice) {
            Spacer(modifier = Modifier.height(12.dp))
            UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    DisplayText(
                        text = "推理指标明细",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    InferenceTaskMetricsPanel(record = record, context = context)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 4. Execution Logs Block
        UnifiedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DisplayText(
                        text = "执行日志",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    UnifiedCapsuleButton(
                        cliId = "settings.inference.copy_log",
                        onClick = {
                            val androidClipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as? android.content.ClipboardManager
                            androidClipboard?.setPrimaryClip(
                                android.content.ClipData.newPlainText("inference_logs", executionReport),
                            )
                            showDisplayToast(
                                context,
                                "完整日志报表(含高级硬件字段)已复制",
                            )
                        },
                        icon = Icons.Default.ContentCopy,
                        text = "复制完整日志",
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                InferenceExecutionLogExpandable(
                    summaryText = logMetadataSummary,
                    detailText = combinedLogDetailText,
                    expandedStateKey = "${record.taskId}_${record.completedAt}_log",
                )
            }
        }
        Spacer(modifier = Modifier.height(contentInset + pageBottomEdgeClearance()))
    }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    UnifiedCard(onClick = {}, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(12.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Top,
        ) {
            DisplayText(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            DisplayText(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (label.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                DisplayText(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
internal fun SegmentedTimelineBar(
    stages: List<Pair<String, Long>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    failedIndices: Set<Int> = emptySet(),
) {
    val totalMs = stages.sumOf { it.second }.coerceAtLeast(1L)
    
    // Task 1: Micro-interactive animation for the segmented bar width
    val animProgress = remember(stages) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(stages) {
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 1000,
                easing = FastOutSlowInEasing
            )
        )
    }

    Column(modifier = modifier) {
        // Track Background bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(animProgress.value)
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                stages.forEachIndexed { index, (_, ms) ->
                    val weight = (ms.toFloat() / totalMs).coerceAtLeast(0.01f)
                    val color = if (index in failedIndices) {
                        MaterialTheme.colorScheme.error
                    } else {
                        colors.getOrElse(index) { MaterialTheme.colorScheme.primary }
                    }
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(color)
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))

        // v14810 优化2：图例按可用宽度动态分行（单行放不下所有阶段时拆成均衡多行）
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxPerRow = com.xmankevin.lightspot.ui.business.timelineLegendMaxItemsPerRow(
                availableWidthDp = maxWidth.value,
            )
            val rowSizes = com.xmankevin.lightspot.ui.business.chunkTimelineLegend(stages.size, maxPerRow)
            var rowStart = 0
            Column(modifier = Modifier.fillMaxWidth()) {
                rowSizes.forEachIndexed { rowIndex, rowSize ->
                    if (rowIndex > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    val start = rowStart
                    rowStart += rowSize
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        stages.drop(start).take(rowSize).forEachIndexed { rowOffset, (label, ms) ->
                            val index = start + rowOffset
                            val failed = index in failedIndices
                            val color = if (failed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                colors.getOrElse(index) { MaterialTheme.colorScheme.primary }
                            }
                            val pct = (ms.toFloat() / totalMs * 100).toInt()

                            // Task 1: Staggered fade-in animation for each legend column
                            val labelAlpha = remember(stages) { androidx.compose.animation.core.Animatable(0f) }
                            LaunchedEffect(stages) {
                                labelAlpha.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = 500,
                                        delayMillis = index * 150 + 400,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                                    )
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .alpha(labelAlpha.value)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(color, shape = androidx.compose.foundation.shape.CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    DisplayText(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (failed) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                DisplayText(
                                    text = com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(ms),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (failed) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                DisplayText(
                                    text = "$pct%",
                                    style = TextStyle(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


