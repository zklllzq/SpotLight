package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.xmankevin.lightspot.data.article.autocache.ArticleAutoCacheRuntimeScheduler
import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.ConfigExportImportGraph
import com.xmankevin.lightspot.data.prefs.ConfigExportImportRuntime
import com.xmankevin.lightspot.data.prefs.ConfigExportStage
import com.xmankevin.lightspot.data.prefs.ConfigImportStage
import com.xmankevin.lightspot.data.prefs.core.ConfigImportResult
import com.xmankevin.lightspot.service.ConfigExportForegroundService
import com.xmankevin.lightspot.service.ConfigImportForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入/导出进度回调（Screen 只实现 UI 更新，不碰各店枚举）。
 */
interface ConfigImportExportProgressSink {
    fun onStart(isExport: Boolean)
    fun onProgress(stage: String, percent: Int)
    fun onFinish(isExport: Boolean, message: String)
    fun onError(isExport: Boolean, message: String)
}

data class ConfigImportExportViewModelDependencies(
    val runtime: ConfigExportImportRuntime,
)

/**
 * 个人配置导入/导出 ViewModel：各店枚举只在 Graph 装配一次；身体与 Factory 只订运行时口。
 * 导入/导出任务经运行时 appScope + 前台 Service 持有，不随子页 Composable 销毁而取消。
 */
class ConfigImportExportViewModel(
    private val deps: ConfigImportExportViewModelDependencies,
) : ViewModel() {

    private val runtime = deps.runtime

    /**
     * 导入：店清单已收进注入端口；任务体在运行时 appScope 或调用方 scope。
     */
    fun importFromUri(
        context: Context,
        uri: Uri,
        callerScope: CoroutineScope,
        sink: ConfigImportExportProgressSink,
        onImportSuccessDoBeforeFinish: suspend () -> Unit,
    ) {
        val useForegroundGuard = ConfigImportForegroundService.shouldUseForegroundGuard(context, uri)
        val importScope = if (useForegroundGuard) runtime.appScope else callerScope
        importScope.launch {
            sink.onStart(isExport = false)
            val appContext = context.applicationContext
            if (useForegroundGuard) {
                ConfigImportForegroundService.start(appContext)
            }
            try {
                sink.onProgress(ConfigImportStage.PARSE.label, 5)
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        runtime.importFromStream(context, input) { stage, percent ->
                            withContext(Dispatchers.Main.immediate) {
                                sink.onProgress(stage.label, percent)
                            }
                            if (useForegroundGuard) {
                                ConfigImportForegroundService.updateProgress(appContext, stage, percent)
                            }
                        }
                    } ?: ConfigImportResult.Failed
                }
                if (!result.success) {
                    sink.onError(isExport = false, message = "导入失败，配置未覆盖")
                    return@launch
                }
                onImportSuccessDoBeforeFinish()
                sink.onProgress(ConfigImportStage.FINISH.label, 100)
                if (useForegroundGuard) {
                    ConfigImportForegroundService.updateProgress(appContext, ConfigImportStage.FINISH, 100)
                }
                delay(450)
                sink.onFinish(isExport = false, message = result.finishMessage())
                runtime.appScope.launch(Dispatchers.IO) {
                    runtime.backfillCoverImages()
                }
                // v14810 bug6：导入完成立即触发一轮自动缓存（force 绕过节流）
                ArticleAutoCacheRuntimeScheduler.triggerNow(
                    appContext,
                    reason = "config_import",
                    force = true,
                )
            } catch (_: Exception) {
                sink.onError(isExport = false, message = "导入失败，配置未覆盖")
            } finally {
                if (useForegroundGuard) {
                    ConfigImportForegroundService.stopWhenIdle(appContext)
                }
            }
        }
    }

    fun exportToDownloads(
        context: Context,
        callerScope: CoroutineScope,
        sink: ConfigImportExportProgressSink,
    ) {
        callerScope.launch {
            sink.onStart(isExport = true)
            sink.onProgress(ConfigExportStage.PREPARE.label, 0)
            val config = withContext(Dispatchers.IO) { runtime.readFromDataStores() }
            val useForegroundGuard =
                ConfigExportImport.shouldUseForegroundGuardForExport(context, config)
            val exportScope = if (useForegroundGuard) runtime.appScope else callerScope
            exportScope.launch {
                val appContext = context.applicationContext
                if (useForegroundGuard) {
                    ConfigExportForegroundService.start(appContext)
                }
                try {
                    sink.onProgress(ConfigExportStage.PREPARE.label, 15)
                    val fileName = withContext(Dispatchers.IO) {
                        runtime.exportToDownloads(context, config) { stage, percent ->
                            withContext(Dispatchers.Main.immediate) {
                                sink.onProgress(stage.label, percent)
                            }
                            if (useForegroundGuard) {
                                ConfigExportForegroundService.updateProgress(appContext, stage, percent)
                            }
                        }
                    }
                    sink.onProgress(ConfigExportStage.FINISH.label, 100)
                    if (useForegroundGuard) {
                        ConfigExportForegroundService.updateProgress(appContext, ConfigExportStage.FINISH, 100)
                    }
                    if (fileName != null) {
                        delay(450)
                        sink.onFinish(isExport = true, message = "已导出文件「$fileName」")
                    } else {
                        sink.onError(isExport = true, message = "导出失败，请重试")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ConfigImportExport", "导出异常", e)
                    sink.onError(isExport = true, message = "导出失败，请重试")
                } finally {
                    if (useForegroundGuard) {
                        ConfigExportForegroundService.stopWhenIdle(appContext)
                    }
                }
            }
        }
    }

    companion object {
        private fun assemble(): ConfigImportExportViewModelDependencies =
            ConfigImportExportViewModelDependencies(
                runtime = ConfigExportImportGraph.require(),
            )

        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ConfigImportExportViewModel(assemble()) as T
            }
    }
}
