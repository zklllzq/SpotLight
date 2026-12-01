package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.OnDeviceBackendRowVisibility
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.SectionGroupGap
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardTextToTrailingSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.data.prefs.aiCapabilityCanEnable
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceAllowed

@Composable
fun AiCapabilitySettingsScreen(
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

    LaunchedEffect(uiState.anySlotDeployed) {
        if (uiState.anySlotDeployed) {
            delay(600)
            viewModel.ensureEmbeddingLoaded()
        }
    }

    fun forcedLevelLabel(level: Int) = ForcedBackendTier.label(level)

    val baseRows = aiCapabilityBaseRows(uiState)
    val mergedRows = aiCapabilityMergedRows(uiState)
    val resolvedScrollState = scrollState
    val scope = rememberCoroutineScope()

    SettingsSubpageScaffold(
        modifier = Modifier.testTag("ai_capability_settings_screen"),
        title = "AI 能力管理",
        onBack = onBack,
        scrollState = resolvedScrollState,
        scrollModifier = Modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() }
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
                cliId = "list.top.ai_capability_settings",
                onClick = { scope.launch { scroll.animateScrollTo(0) } },
            )
        },
    ) {
                val showBackendRows = OnDeviceBackendRowVisibility.shouldShowBackendRows(
                    uiState.openClSupportKnown,
                    uiState.openClSupported,
                )

                val renderCapabilityGroup: @Composable (AiCapabilityRow) -> Unit = { item ->
                    val rowLevel = aiCapabilityRowForcedLevel(item, uiState)
                    val choiceExpanded = uiState.modelMenuExpandedKey == "${item.id}::choice"
                    val levelExpanded = uiState.modelMenuExpandedKey == "${item.id}::level"
                    val cloudExpanded = uiState.modelMenuExpandedKey == "${item.id}::cloud"
                    val cloudPickerEnabled = LlmSettingsViewModel.cloudPickerEnabledForRow(
                        rowId = item.id,
                        currentChoice = item.currentChoice,
                        state = uiState,
                    )
                    val cloudModelLabel = LlmSettingsViewModel.cloudModelLabelForRow(item.id, uiState)
                    val enabled = item.currentChoice != null && item.currentChoice != ModelChoice.DISABLED
                    val availability = uiState.runAvailability()
                    val canEnable = aiCapabilityCanEnable(item.id, availability)
                    val displayChoice = if (enabled) item.currentChoice
                        else uiState.lastChoiceByRowId[item.id] ?: ModelChoice.CLOUD_ONLY
                    val runChoiceText = item.choiceLabelOverride ?: aiCapabilityChoiceLabel(displayChoice)
                    // 1/5 First: 标题+副标题+开关（端云都未配置时仍可点开，由 restore 弹 toast）
                    UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.First) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .graphicsLayer { alpha = if (canEnable || enabled) 1f else 0.45f },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                DisplayText(
                                    item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (item.subtitle.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    DisplayText(
                                        item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                            UnifiedSwitch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    if (checked) viewModel.restoreLastModelChoice(item.id)
                                    else viewModel.setModelChoice(item.id, ModelChoice.DISABLED)
                                },
                                cliId = "ai.settings.${item.id}",
                            )
                        }
                    }
                    // 2/5–5/5：能力关闭时整组置灰且不可交互（保留各选项原值）；Column 垂直排列
                    Column(modifier = if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.45f }) {
                        // 2/5 Middle: 运行方式
                        UnifiedMenuSettingRow(
                            label = "运行方式",
                            selectedText = runChoiceText,
                            onCardClick = { if (enabled) viewModel.toggleModelMenu("${item.id}::choice") },
                            groupPosition = UnifiedCardGroupPosition.Middle,
                            cliId = "ai.settings.${item.id}.choice",
                        ) {
                            UnifiedMenu(
                                expanded = choiceExpanded && enabled,
                                onDismissRequest = { viewModel.dismissModelMenu() },
                            ) {
                                val isPodcast = item.id == "podcast"
                                UnifiedMenuItem(
                                    text = { DisplayText("始终使用端侧") },
                                    onClick = { viewModel.setModelChoice(item.id, ModelChoice.ALWAYS_ON_DEVICE) },
                                    selected = item.currentChoice == ModelChoice.ALWAYS_ON_DEVICE,
                                    enabled = aiCapabilityChoiceAllowed(item.id, ModelChoice.ALWAYS_ON_DEVICE, availability),
                                    cliId = "ai.settings.${item.id}.choice.ALWAYS_ON_DEVICE",
                                )
                                UnifiedMenuItem(
                                    text = { DisplayText("无网络时端侧") },
                                    onClick = { viewModel.setModelChoice(item.id, ModelChoice.ON_DEVICE_WHEN_OFFLINE) },
                                    selected = item.currentChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE,
                                    enabled = aiCapabilityChoiceAllowed(item.id, ModelChoice.ON_DEVICE_WHEN_OFFLINE, availability),
                                    cliId = "ai.settings.${item.id}.choice.ON_DEVICE_WHEN_OFFLINE",
                                )
                                UnifiedMenuItem(
                                    text = { DisplayText("始终使用云端") },
                                    onClick = { viewModel.setModelChoice(item.id, ModelChoice.CLOUD_ONLY) },
                                    selected = item.currentChoice == ModelChoice.CLOUD_ONLY,
                                    enabled = aiCapabilityChoiceAllowed(item.id, ModelChoice.CLOUD_ONLY, availability),
                                    cliId = "ai.settings.${item.id}.choice.CLOUD_ONLY",
                                )
                                if (isPodcast) {
                                    UnifiedMenuItem(
                                        text = { DisplayText("端云协同") },
                                        onClick = { viewModel.setModelChoice(item.id, ModelChoice.CLOUD_TEXT_SYSTEM_TTS) },
                                        selected = item.currentChoice == ModelChoice.CLOUD_TEXT_SYSTEM_TTS,
                                        enabled = aiCapabilityChoiceAllowed(item.id, ModelChoice.CLOUD_TEXT_SYSTEM_TTS, availability),
                                        cliId = "ai.settings.${item.id}.choice.CLOUD_TEXT_SYSTEM_TTS",
                                    )
                                }
                            }
                        }
                        val onDeviceChoice = item.currentChoice == ModelChoice.ALWAYS_ON_DEVICE ||
                            item.currentChoice == ModelChoice.ON_DEVICE_WHEN_OFFLINE
                        if (item.id == "semantic_search" && onDeviceChoice) {
                            val variant = com.xmankevin.lightspot.data.llm.aisearch.parseAiSearchOnDeviceVariant(
                                uiState.aiSearchOnDeviceVariant,
                            )
                            val variantExpanded = uiState.modelMenuExpandedKey == "${item.id}::ai_search_variant"
                            UnifiedMenuSettingRow(
                                label = "端侧模型",
                                selectedText = com.xmankevin.lightspot.data.llm.aisearch.aiSearchOnDeviceVariantLabel(variant),
                                onCardClick = { if (enabled) viewModel.toggleModelMenu("${item.id}::ai_search_variant") },
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                cliId = "ai.settings.${item.id}.variant",
                            ) {
                                UnifiedMenu(
                                    expanded = variantExpanded && enabled,
                                    onDismissRequest = { viewModel.dismissModelMenu() },
                                ) {
                                    UnifiedMenuItem(
                                        text = { DisplayText("Embedding") },
                                        onClick = { viewModel.setAiSearchOnDeviceVariant("embedding") },
                                        selected = variant == com.xmankevin.lightspot.data.llm.aisearch.AiSearchSetting.EMBEDDING,
                                        cliId = "ai.settings.${item.id}.variant.embedding",
                                    )
                                    UnifiedMenuItem(
                                        text = { DisplayText("Embedding 和 Main") },
                                        onClick = { viewModel.setAiSearchOnDeviceVariant("embedding_plus_main") },
                                        selected = variant == com.xmankevin.lightspot.data.llm.aisearch.AiSearchSetting.EMBEDDING_PLUS_MAIN,
                                        cliId = "ai.settings.${item.id}.variant.embedding_plus_main",
                                    )
                                }
                            }
                        }
                        if (showBackendRows) {
                            UnifiedMenuSettingRow(
                                label = "端侧后端",
                                selectedText = item.forcedLevelDisplay,
                                onCardClick = { if (enabled) viewModel.toggleModelMenu("${item.id}::level") },
                                groupPosition = UnifiedCardGroupPosition.Middle,
                                cliId = "ai.settings.${item.id}.level",
                            ) {
                                UnifiedMenu(
                                    expanded = levelExpanded && enabled,
                                    onDismissRequest = { viewModel.dismissModelMenu() },
                                ) {
                                    for (l in ForcedBackendTier.exposedSettingsLevels(
                                        openClSupported = uiState.openClSupported,
                                        hexagonSupported = uiState.hexagonSupported,
                                    )) {
                                        UnifiedMenuItem(
                                            text = { DisplayText(forcedLevelLabel(l)) },
                                            onClick = {
                                                viewModel.setForcedLevel(item.id, l)
                                                viewModel.dismissModelMenu()
                                            },
                                            selected = rowLevel == l,
                                            cliId = "ai.settings.${item.id}.level.$l",
                                        )
                                    }
                                }
                            }
                        }
                        // 云侧模型（能力启用但云端不可用时单独置灰；能力关闭时随外层置灰）
                        Box(
                            modifier = when {
                                enabled && cloudPickerEnabled -> Modifier
                                enabled -> Modifier.graphicsLayer { alpha = 0.45f }
                                else -> Modifier
                            },
                        ) {
                            UnifiedMenuSettingRow(
                                label = "云侧模型",
                                selectedText = cloudModelLabel,
                                onCardClick = { if (enabled && cloudPickerEnabled) viewModel.toggleModelMenu("${item.id}::cloud") },
                                groupPosition = UnifiedCardGroupPosition.Last,
                                cliId = "ai.settings.${item.id}.cloud",
                            ) {
                                UnifiedMenu(
                                    expanded = cloudExpanded && enabled && cloudPickerEnabled,
                                    onDismissRequest = { viewModel.dismissModelMenu() },
                                ) {
                                    if (item.id == "podcast" && item.currentChoice == ModelChoice.CLOUD_ONLY) {
                                        UnifiedMenuItem(
                                            text = { DisplayText("豆包播客大模型") },
                                            onClick = { viewModel.dismissModelMenu() },
                                            selected = true,
                                            cliId = "ai.settings.podcast.cloud.doubao_podcast",
                                        )
                                    } else {
                                        UnifiedMenuItem(
                                            text = { DisplayText(DeepSeekModel.DISPLAY_V4_PRO) },
                                            onClick = { viewModel.setCloudModel(item.id, DeepSeekModel.V4_PRO) },
                                            selected = cloudModelLabel == DeepSeekModel.DISPLAY_V4_PRO,
                                            cliId = "ai.settings.${item.id}.cloud.${DeepSeekModel.V4_PRO}",
                                        )
                                        UnifiedMenuItem(
                                            text = { DisplayText(DeepSeekModel.DISPLAY_V4_FLASH) },
                                            onClick = { viewModel.setCloudModel(item.id, DeepSeekModel.V4_FLASH) },
                                            selected = cloudModelLabel == DeepSeekModel.DISPLAY_V4_FLASH,
                                            cliId = "ai.settings.${item.id}.cloud.${DeepSeekModel.V4_FLASH}",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val pageAvailability = uiState.runAvailability()
                val blockedTitles = (baseRows + mergedRows)
                    .filter { !aiCapabilityCanEnable(it.id, pageAvailability) }
                    .map { it.title }
                // 有云端即可开能力时不催 Main；两端皆无时必须提示。禁止「仅 cloud 缺 Main」时刷无关 tip。
                val setupTip = when {
                    blockedTitles.isNotEmpty() ->
                        "${blockedTitles.joinToString("、")}还不能打开：先配置云端密钥，或导入端侧模型。"
                    !pageAvailability.deepSeekReady && !pageAvailability.mainReady ->
                        "还不能使用 AI 能力：先配置云端密钥，或导入端侧模型。"
                    else -> ""
                }
                var lastSetupTip by remember { mutableStateOf(setupTip) }
                LaunchedEffect(setupTip) { if (setupTip.isNotEmpty()) lastSetupTip = setupTip }
                UnifiedTipBanner(
                    visible = uiState.deploymentStateReady && setupTip.isNotEmpty(),
                    text = setupTip.ifEmpty { lastSetupTip },
                    modifier = Modifier.fillMaxWidth(),
                    bottomSpacing = SectionGroupGap,
                    icon = Icons.Default.Info,
                )
                baseRows.forEachIndexed { idx, item ->
                    renderCapabilityGroup(item)
                    if (idx != baseRows.lastIndex) Spacer(Modifier.height(SectionGroupGap))
                }
                Spacer(Modifier.height(SectionGroupGap))
                mergedRows.forEachIndexed { idx, item ->
                    renderCapabilityGroup(item)
                    if (idx != mergedRows.lastIndex) Spacer(Modifier.height(SectionGroupGap))
                }
    }
}
