package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedImportExportProgressDialog
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold

@Composable
fun ConfigImportExportScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
    onImportSuccessDoBeforeFinish: suspend () -> Unit = {},
    viewModel: ConfigImportExportViewModel = viewModel(factory = ConfigImportExportViewModel.Factory()),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolvedScrollState = scrollState
    var showProgressDialog by remember { mutableStateOf(false) }
    var isExportProgress by remember { mutableStateOf(true) }
    var progressPercent by remember { mutableIntStateOf(0) }
    var progressStageLabel by remember { mutableStateOf<String?>(null) }

    val sink = remember {
        object : ConfigImportExportProgressSink {
            override fun onStart(isExport: Boolean) {
                showProgressDialog = true
                isExportProgress = isExport
                progressPercent = 0
                progressStageLabel = null
            }

            override fun onProgress(stage: String, percent: Int) {
                progressPercent = maxOf(progressPercent, percent.coerceIn(0, 100))
                progressStageLabel = stage
            }

            override fun onFinish(isExport: Boolean, message: String) {
                showDisplayToast(context, message, Toast.LENGTH_SHORT)
                showProgressDialog = false
                progressStageLabel = null
            }

            override fun onError(isExport: Boolean, message: String) {
                showDisplayToast(context, message, Toast.LENGTH_SHORT)
                showProgressDialog = false
                progressStageLabel = null
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.importFromUri(
            context = context,
            uri = uri,
            callerScope = scope,
            sink = sink,
            onImportSuccessDoBeforeFinish = onImportSuccessDoBeforeFinish,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubpageScaffold(
            title = "个人配置导入/导出",
            onBack = onBack,
            scrollState = resolvedScrollState,
            backToTopCliId = "list.top.config_import_export",
        ) {
            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Single) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    DisplayText(
                        text = "配置导入导出",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    DisplayText(
                        text = "导出当前个人设置为文件，或从文件导入并覆盖本地设置。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                UnifiedCapsuleButton(
                    onClick = {
                        viewModel.exportToDownloads(
                            context = context,
                            callerScope = scope,
                            sink = sink,
                        )
                    },
                    icon = Icons.Default.FileDownload,
                    text = "导出配置",
                    cliId = "settings.config.export",
                )
                UnifiedCapsuleButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "application/zip", "application/x-zip-compressed", "*/*")
                        )
                    },
                    icon = Icons.Default.FileUpload,
                    text = "导入配置",
                    cliId = "settings.config.import",
                )
                    }
                }
            }
        }
        if (showProgressDialog) {
            UnifiedImportExportProgressDialog(
                isExport = isExportProgress,
                progressPercent = progressPercent,
                stageLabel = progressStageLabel,
            )
        }
    }
}
