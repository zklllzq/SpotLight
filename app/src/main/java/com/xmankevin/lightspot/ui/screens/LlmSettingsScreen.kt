package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.data.prefs.OnDeviceBackendRowVisibility
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardTextToTrailingSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import kotlinx.coroutines.launch

internal enum class LlmDeleteDialogKind {
    MainSlot,
}

internal data class LlmDeleteDialogState(
    val kind: LlmDeleteDialogKind,
    val slot: ModelSlot? = null,
)

internal fun resolveLlmDeleteDialogState(state: LlmSettingsUiState): LlmDeleteDialogState? =
    when {
        state.deleteSlotTarget != null -> LlmDeleteDialogState(LlmDeleteDialogKind.MainSlot, state.deleteSlotTarget)
        else -> null
    }

@Composable
fun LlmSettingsScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
    viewModel: LlmSettingsViewModel = viewModel(factory = LlmSettingsViewModel.Factory())
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            showDisplayToast(context, msg, Toast.LENGTH_SHORT)
            viewModel.clearToast()
        }
    }
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.deployFromUri(uri)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        val scope = rememberCoroutineScope()
        SettingsSubpageScaffold(
            title = "端侧大模型",
            onBack = onBack,
            scrollState = scrollState,
            scrollModifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) {
                focusManager.clearFocus()
                keyboardController?.hide()
                viewModel.dismissModelMenu()
            },
            overlay = { scroll, scrolledPx ->
                UnifiedBackToTop(
                    scrolledPx = scrolledPx,
                    viewportHeight = with(density) { maxHeight.roundToPx() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp),
                    cliId = "list.top.deepseek",
                    onClick = { scope.launch { scroll.scrollTo(0) } },
                )
            },
        ) {
            // 1. 主模型导入：Main（无 Draft / TTS）
            UnifiedSectionLabel(
                text = "主模型导入",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
            )

            val onValidateSummary = remember(viewModel) { { viewModel.validateSlot(ModelSlot.SUMMARY) } }
            val onImportSummary = remember(viewModel, filePickerLauncher) {
                { viewModel.setImportSlotTarget(ModelSlot.SUMMARY); filePickerLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
            }
            val onDeleteSummary = remember(viewModel) { { viewModel.requestDeleteSlot(ModelSlot.SUMMARY) } }
            val onValidateEmbed = remember(viewModel) { { viewModel.validateSlot(ModelSlot.EMBED) } }
            val onImportEmbed = remember(viewModel, filePickerLauncher) {
                { viewModel.setImportSlotTarget(ModelSlot.EMBED); filePickerLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
            }
            val onDeleteEmbed = remember(viewModel) { { viewModel.requestDeleteSlot(ModelSlot.EMBED) } }

            ModelSlotCard(
                slot = ModelSlot.SUMMARY,
                isDeployed = uiState.summaryDeployed,
                modelName = uiState.summaryName,
                progress = uiState.summaryProgress,
                stageMessage = uiState.summaryStage,
                isValidating = uiState.validatingSlot == ModelSlot.SUMMARY && !uiState.validatingMainLite,
                groupPosition = UnifiedCardGroupPosition.Single,
                onValidate = onValidateSummary,
                onImport = onImportSummary,
                onRequestDelete = onDeleteSummary,
                showOpenClWarmup = uiState.openClSupported && uiState.summaryDeployed,
                openClWarmupBusy = uiState.openClWarmupMainBusy,
                onOpenClWarmup = { viewModel.requestOpenClChunkWarmup(isMainLite = false) },
            )
            // 2. 其他模型导入：Embedding
            UnifiedSectionLabel(
                text = "其他模型导入",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false
            )
            ModelSlotCard(
                slot = ModelSlot.EMBED,
                isDeployed = uiState.embedDeployed,
                modelName = uiState.embedName,
                progress = uiState.embedProgress,
                stageMessage = uiState.embedStage,
                isValidating = uiState.validatingSlot == ModelSlot.EMBED,
                groupPosition = UnifiedCardGroupPosition.Single,
                onValidate = onValidateEmbed,
                onImport = onImportEmbed,
                onRequestDelete = onDeleteEmbed
            )

            // 3. 模型设置：联网搜索 +（Debug）Attention 等（不依赖是否已导入模型，始终展示）
            val showBackendRows = OnDeviceBackendRowVisibility.shouldShowBackendRows(
                uiState.openClSupportKnown,
                uiState.openClSupported,
            )
            val modelSettingCards = remember(showBackendRows) {
                buildList {
                    add("websearch")
                    add("model_residency")
                    if (showBackendRows) add("embedding_backend")
                    add("prevec_foreground")
                }
            }
            val modelSettingCardCount = modelSettingCards.size
            fun modelSettingGroupPosition(id: String): UnifiedCardGroupPosition {
                val idx = modelSettingCards.indexOf(id)
                return if (idx >= 0) groupPositionOf(idx, modelSettingCardCount) else UnifiedCardGroupPosition.Single
            }

            UnifiedSectionLabel(
                text = "模型设置",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false
            )

            UnifiedCard(onClick = {}, groupPosition = modelSettingGroupPosition("websearch")) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        DisplayText(
                            "联网搜索",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        DisplayText(
                            "打开后，摘要展望、异常提醒和云端播客文案会联网补充。端侧播客不搜。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                    UnifiedSwitch(
                        checked = uiState.webSearchEnabled,
                        onCheckedChange = { viewModel.setWebSearchEnabled(it) },
                        cliId = "settings.llm.web_search",
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = modelSettingGroupPosition("model_residency")) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        DisplayText(
                            "后台预加载并常驻（仅 CPU）",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        DisplayText(
                            "打开后 CPU 推理可预热常驻，OpenCL 不常驻。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.modelResidencyEnabled && !uiState.cpuResidencyConfigDemand) {
                            Spacer(Modifier.height(4.dp))
                            DisplayText(
                                com.xmankevin.lightspot.data.llm.residency.ResidencyCpuDemandPolicy.NO_DEMAND_HINT,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                    UnifiedSwitch(
                        checked = uiState.modelResidencyEnabled,
                        onCheckedChange = { viewModel.setModelResidencyEnabled(it) },
                        cliId = "settings.llm.residency",
                    )
                }
            }

            if (showBackendRows) {
                UnifiedMenuSettingRow(
                    label = "向量化后端",
                    selectedText = EmbeddingBackendMode.label(uiState.embeddingBackendMode),
                    description = "控制 AI 搜索/预向量化的 Embedding 执行后端。",
                    errorText = uiState.embeddingBackendFailureHint?.takeIf { it.isNotBlank() },
                    onCardClick = { viewModel.toggleModelMenu("embedding_backend::mode") },
                    groupPosition = modelSettingGroupPosition("embedding_backend"),
                    cliId = "settings.llm.embedding_backend",
                ) {
                    UnifiedMenu(
                        expanded = uiState.modelMenuExpandedKey == "embedding_backend::mode",
                        onDismissRequest = { viewModel.dismissModelMenu() },
                    ) {
                        UnifiedMenuItem(
                            text = { DisplayText(EmbeddingBackendMode.label(EmbeddingBackendMode.AUTO)) },
                            onClick = { viewModel.setEmbeddingBackendMode(EmbeddingBackendMode.AUTO) },
                            selected = uiState.embeddingBackendMode == EmbeddingBackendMode.AUTO,
                            cliId = "settings.llm.embedding_backend.option.${EmbeddingBackendMode.AUTO}",
                        )
                            if (uiState.hexagonSupported) {
                                UnifiedMenuItem(
                                    text = { DisplayText(EmbeddingBackendMode.label(EmbeddingBackendMode.HEXAGON)) },
                                    onClick = { viewModel.setEmbeddingBackendMode(EmbeddingBackendMode.HEXAGON) },
                                    selected = uiState.embeddingBackendMode == EmbeddingBackendMode.HEXAGON,
                                    cliId = "settings.llm.embedding_backend.option.${EmbeddingBackendMode.HEXAGON}",
                                )
                            }
                            if (uiState.openClSupported) {
                            UnifiedMenuItem(
                                text = { DisplayText(EmbeddingBackendMode.label(EmbeddingBackendMode.OPENCL)) },
                                onClick = { viewModel.setEmbeddingBackendMode(EmbeddingBackendMode.OPENCL) },
                                selected = uiState.embeddingBackendMode == EmbeddingBackendMode.OPENCL,
                                cliId = "settings.llm.embedding_backend.option.${EmbeddingBackendMode.OPENCL}",
                            )
                        }
                        UnifiedMenuItem(
                            text = { DisplayText(EmbeddingBackendMode.label(EmbeddingBackendMode.CPU)) },
                            onClick = { viewModel.setEmbeddingBackendMode(EmbeddingBackendMode.CPU) },
                            selected = uiState.embeddingBackendMode == EmbeddingBackendMode.CPU,
                            cliId = "settings.llm.embedding_backend.option.${EmbeddingBackendMode.CPU}",
                        )
                    }
                }
            }

            UnifiedCard(onClick = {}, groupPosition = modelSettingGroupPosition("prevec_foreground")) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        DisplayText(
                            "前台继续预向量化",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        DisplayText(
                            "默认关闭：应用前台可见时预向量化暂停。开启后以最低占用继续（单线程、避开超大核、最低优先级），让位于应用内所有操作。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                    UnifiedSwitch(
                        checked = uiState.preVecForegroundAllowed,
                        onCheckedChange = { viewModel.setPreVecForegroundAllowed(it) },
                        cliId = "settings.llm.prevec_foreground",
                    )
                }
            }

        }
        resolveLlmDeleteDialogState(uiState)?.let { dialogState ->
            when (dialogState.kind) {
                LlmDeleteDialogKind.MainSlot -> {
                    val slot = dialogState.slot ?: return@let
                    val deleteMainText = if (slot == ModelSlot.SUMMARY) {
                        "将删除 Main 模型文件与主模型配置，并清除该槽位 Main 的 mmap / OpenCL 分块冷编译缓存。"
                    } else {
                        "确定要删除「${slot.displayName}」吗？将清除该槽位 mmap 缓存。"
                    }
                    UnifiedDeleteConfirmDialog(
                        onDismissRequest = { viewModel.dismissDeleteDialog() },
                        text = deleteMainText,
                        onConfirm = { viewModel.confirmDeleteSlot() }
                    )
                }
            }
        }
    }
}
