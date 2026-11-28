package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.business.UnifiedDeleteCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold

private enum class CloudHistoryKind {
    DeepSeekKey,
    VolcKey,
}

@Composable
fun CloudLlmSettingsScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
    viewModel: CloudLlmSettingsViewModel = viewModel(factory = CloudLlmSettingsViewModel.Factory()),
) {
    val context = LocalContext.current
    val apiKey by viewModel.deepSeekApiKey.collectAsStateWithLifecycle()
    val history by viewModel.deepSeekApiKeyHistory.collectAsStateWithLifecycle()
    val balanceCache by viewModel.deepSeekBalanceCache.collectAsStateWithLifecycle()
    val balanceQueryLoading by viewModel.balanceQueryLoading.collectAsStateWithLifecycle()
    val balanceQueryMessage by viewModel.balanceQueryMessage.collectAsStateWithLifecycle()
    val effectiveKeyForInput = DeepSeekDataStore.effectiveApiKey(apiKey)
    var inputKey by remember { mutableStateOf(effectiveKeyForInput) }
    val displayBalance: String = if (DeepSeekDataStore.effectiveApiKey(apiKey).isBlank()) {
        ""
    } else {
        balanceQueryMessage ?: balanceCache
    }

    val volcApiKey by viewModel.volcApiKey.collectAsStateWithLifecycle()
    val volcHistory by viewModel.volcApiKeyHistory.collectAsStateWithLifecycle()
    val volcAppId by viewModel.volcAppId.collectAsStateWithLifecycle()
    val volcAccessKey by viewModel.volcAccessKey.collectAsStateWithLifecycle()
    val volcInstanceId by viewModel.volcInstanceId.collectAsStateWithLifecycle()
    val effectiveVolcKey = volcApiKey
    var volcInputKey by remember { mutableStateOf(effectiveVolcKey) }
    var volcInputAppId by remember { mutableStateOf(volcAppId) }
    var volcInputAccessKey by remember { mutableStateOf(volcAccessKey) }
    var volcInputInstanceId by remember { mutableStateOf(volcInstanceId) }
    var pendingHistoryDelete by remember { mutableStateOf<Pair<String, CloudHistoryKind>?>(null) }

    /** 历史记录：DeepSeek Key、火山 Key 合并展示（新改动在前） */
    val historyItems = remember(history, volcHistory) {
        buildList {
            history.forEach { add(it to CloudHistoryKind.DeepSeekKey) }
            volcHistory.forEach { add(it to CloudHistoryKind.VolcKey) }
        }.reversed()
    }

    LaunchedEffect(apiKey) { inputKey = DeepSeekDataStore.effectiveApiKey(apiKey) }
    LaunchedEffect(volcApiKey) { volcInputKey = volcApiKey }
    LaunchedEffect(volcAppId) { volcInputAppId = volcAppId }
    LaunchedEffect(volcAccessKey) { volcInputAccessKey = volcAccessKey }
    LaunchedEffect(volcInstanceId) { volcInputInstanceId = volcInstanceId }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    SettingsSubpageScaffold(
        title = "云端大模型",
        onBack = onBack,
        scrollState = scrollState,
        backToTopCliId = "list.top.cloud_llm",
        scrollModifier = Modifier.clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
            focusManager.clearFocus()
            keyboardController?.hide()
        },
    ) {
        UnifiedSectionLabel(text = "DeepSeek", modifier = Modifier.fillMaxWidth().padding(start = 8.dp))
        UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.First) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                DisplayText(
                    "API Key",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                UnifiedFormField(
                    value = inputKey,
                    onValueChange = { inputKey = it },
                    label = null,
                    placeholder = "sk-...",
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "settings.cloud.deepseek.field",
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UnifiedCapsuleButton(
                        onClick = {
                            viewModel.setDeepSeekApiKey(inputKey.trim()) {
                                showDisplayToast(context, "已保存", Toast.LENGTH_SHORT)
                            }
                        },
                        icon = Icons.Default.Save,
                        text = "保存",
                        cliId = "settings.cloud.deepseek.key",
                    )
                }
            }
        }
        UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Last) {
            UnifiedCardRow(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                leading = {
                    Column {
                        DisplayText(
                            "当前余额",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (displayBalance.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            DisplayText(
                                displayBalance,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3
                            )
                        }
                    }
                },
                trailing = {
                    UnifiedCapsuleButton(
                        onClick = { viewModel.queryBalance() },
                        icon = Icons.Default.AccountBalance,
                        text = "查询余额",
                        enabled = DeepSeekDataStore.effectiveApiKey(apiKey).isNotBlank(),
                        loading = balanceQueryLoading,
                        loadingText = "查询中⋯",
                        cliId = "settings.llm.balance",
                    )
                }
            )
        }
        UnifiedSectionLabel(
            text = "火山引擎豆包语音",
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
            isFirstSection = false
        )
        UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Single) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                DisplayText(
                    "账号配置",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                UnifiedFormField(
                    value = volcInputKey,
                    onValueChange = { volcInputKey = it },
                    label = null,
                    placeholder = "API Key",
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "settings.cloud.volc.field",
                )
                Spacer(Modifier.height(8.dp))
                UnifiedFormField(
                    value = volcInputAppId,
                    onValueChange = { volcInputAppId = it },
                    label = null,
                    placeholder = "应用编号",
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "settings.cloud.volc.app_id",
                )
                Spacer(Modifier.height(8.dp))
                UnifiedFormField(
                    value = volcInputAccessKey,
                    onValueChange = { volcInputAccessKey = it },
                    label = null,
                    placeholder = "访问密钥",
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "settings.cloud.volc.access_key",
                )
                Spacer(Modifier.height(8.dp))
                UnifiedFormField(
                    value = volcInputInstanceId,
                    onValueChange = { volcInputInstanceId = it },
                    label = null,
                    placeholder = "实例号",
                    leadingIcon = Icons.Default.Key,
                    modifier = Modifier.fillMaxWidth(),
                    cliId = "settings.cloud.volc.instance_id",
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UnifiedCapsuleButton(
                        onClick = {
                            viewModel.setVolcAccount(
                                volcInputKey.trim(),
                                volcInputAppId.trim(),
                                volcInputAccessKey.trim(),
                                volcInputInstanceId.trim(),
                            ) {
                                showDisplayToast(context, "已保存", Toast.LENGTH_SHORT)
                            }
                        },
                        icon = Icons.Default.Save,
                        text = "保存",
                        cliId = "settings.cloud.volc.key",
                    )
                }
            }
        }
        if (historyItems.isNotEmpty()) {
            UnifiedSectionLabel(text = "历史 API Key", modifier = Modifier.fillMaxWidth().padding(start = 8.dp), isFirstSection = false)
            historyItems.forEachIndexed { index, (key, kind) ->
                val volcAccount = if (kind == CloudHistoryKind.VolcKey) {
                    VolcEngineTtsDataStore.SavedAccount.decode(key)
                } else {
                    null
                }
                val shown = volcAccount?.apiKey ?: key
                val source = when (kind) {
                    CloudHistoryKind.DeepSeekKey -> "DeepSeek"
                    CloudHistoryKind.VolcKey -> "火山引擎豆包语音"
                }
                val masked =
                    if (shown.length > 12) shown.take(8) + "..." + shown.takeLast(4) else shown
                val groupPos = when {
                    historyItems.size == 1 -> UnifiedCardGroupPosition.Single
                    index == 0 -> UnifiedCardGroupPosition.First
                    index == historyItems.size - 1 -> UnifiedCardGroupPosition.Last
                    else -> UnifiedCardGroupPosition.Middle
                }
                UnifiedCard(onClick = {}, groupPosition = groupPos) {
                    UnifiedCardRow(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    masked,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                DisplayText(
                                    source,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnifiedCapsuleButton(
                                    cliId = "settings.cloud.history.apply.$index",
                                    onClick = {
                                        when (kind) {
                                            CloudHistoryKind.DeepSeekKey -> {
                                                viewModel.setDeepSeekApiKey(key) {
                                                    inputKey = key
                                                    showDisplayToast(context, "已恢复", Toast.LENGTH_SHORT)
                                                }
                                            }
                                            CloudHistoryKind.VolcKey -> {
                                                val account = volcAccount ?: return@UnifiedCapsuleButton
                                                viewModel.restoreVolcAccount(account) { applied ->
                                                    volcInputKey = applied.apiKey
                                                    volcInputAppId = applied.appId
                                                    volcInputAccessKey = applied.accessKey
                                                    volcInputInstanceId = applied.instanceId
                                                    showDisplayToast(context, "已恢复", Toast.LENGTH_SHORT)
                                                }
                                            }
                                        }
                                    },
                                    icon = Icons.Default.Restore,
                                    text = "恢复"
                                )
                                UnifiedDeleteCapsuleButton(
                                    onClick = { pendingHistoryDelete = key to kind },
                                    cliId = "settings.cloud.history.delete.$index",
                                )
                            }
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    pendingHistoryDelete?.let { (key, kind) ->
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { pendingHistoryDelete = null },
            text = "确定要从历史记录中删除该 API Key 吗？",
            onConfirm = {
                pendingHistoryDelete = null
                when (kind) {
                    CloudHistoryKind.DeepSeekKey ->
                        viewModel.removeDeepSeekFromHistory(key) {
                            showDisplayToast(context, "已删除", Toast.LENGTH_SHORT)
                        }
                    CloudHistoryKind.VolcKey ->
                        viewModel.removeVolcFromHistory(key) {
                            showDisplayToast(context, "已删除", Toast.LENGTH_SHORT)
                        }
                }
            },
        )
    }
}
