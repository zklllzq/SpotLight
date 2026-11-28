package com.xmankevin.lightspot.ui.screens

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.data.prefs.ModelSlot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ── Main Lite（第二套主模型权重）导入 / 删除流程；与 [LlmSettingsViewModel] 同包扩展（OpenCL 预编译仍在 VM 本体） ──

internal fun LlmSettingsViewModel.setImportMainLiteTarget(slot: ModelSlot) {
    _state.update { it.copy(importMainLiteTarget = slot) }
}

internal fun LlmSettingsViewModel.deployMainLiteFromUri(uri: Uri) {
    val slot = _state.value.importMainLiteTarget
    viewModelScope.launch(exceptionHandler) {
        val ok = onDeviceLlmManager.deployMainLiteFromMnnUri(uri, slot)
        val errorMsg = if (!ok) {
            onDeviceLlmDataStore.deployError(slot).first()
                ?: "部署失败（请用 zip 完整目录或有效 MNN 包）"
        } else null
        val softOpenClHint = if (ok) {
            onDeviceLlmDataStore.deployStageMessageForMainLite(slot).first()
                ?.takeIf { it.contains("OpenCL 预编译失败") }
        } else null
        _state.update {
            it.copy(
                toastMessage = when {
                    !ok -> errorMsg
                    softOpenClHint != null -> "部署完成（$softOpenClHint）"
                    _state.value.openClSupported -> "部署完成（含 OpenCL 分块冷编译）"
                    else -> "部署完成"
                }
            )
        }
        refreshDeploymentState()
    }
}

internal fun LlmSettingsViewModel.requestDeleteMainLite(slot: ModelSlot) {
    _state.update { it.copy(deleteMainLiteTarget = slot) }
}

internal fun LlmSettingsViewModel.dismissDeleteMainLiteDialog() {
    _state.update { it.copy(deleteMainLiteTarget = null) }
}

internal fun LlmSettingsViewModel.confirmDeleteMainLite() {
    val slot = _state.value.deleteMainLiteTarget ?: return
    viewModelScope.launch(exceptionHandler) {
        val ok = onDeviceLlmManager.cleanupMainLite(slot)
        if (ok) {
            llmEngine.clearMmapCacheForSlot(slot, isMainLitePath = true)
        }
        _state.update {
            it.copy(
                deleteMainLiteTarget = null,
                toastMessage = if (ok) "已删除" else "删除失败"
            )
        }
        if (ok) refreshDeploymentState()
    }
}
