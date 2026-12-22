package com.xmankevin.lightspot.ui.screens

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.MergedCapabilityGroups
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OnDeviceBackendRowVisibility
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.engine.clearAllMmapCache
import com.xmankevin.lightspot.data.llm.syncBackgroundPreVectorizationStateWithEmbeddingDeployment
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.xmankevin.lightspot.data.prefs.AiCapabilityRunModeCoordinator
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceAllowed
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceBlockMessage
import com.xmankevin.lightspot.data.prefs.aiCapabilityEnableBlockedMessage
import com.xmankevin.lightspot.data.prefs.aiCapabilityFirstAllowedChoice

class LlmSettingsViewModel(
    private val deepSeekDataStore: DeepSeekDataStore,
    private val volcEngineTtsDataStore: com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore,
    internal val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    internal val onDeviceLlmManager: OnDeviceLlmManager,
    internal val llmEngine: LlmEngineOperations,
    private val appContext: android.content.Context,
    private val resetPreVecLanesForBackendChange: (String) -> Unit,
) : ViewModel() {
    companion object {
        private const val TAG = "LlmSettingsVM"
        val mergedCapabilityGroups: Map<String, List<AiCapability>> = MergedCapabilityGroups.byId

        fun capabilitiesForRowId(id: String): List<AiCapability> = when {
            id.startsWith("capability_group:") ->
                mergedCapabilityGroups[id.removePrefix("capability_group:")].orEmpty()
            id.startsWith("capability:") ->
                listOfNotNull(AiCapability.fromKey(id.removePrefix("capability:")))
            id == "multi" -> listOf(AiCapability.MULTI_SUMMARY)
            id == "favorite" -> listOf(AiCapability.FAVORITE_SUMMARY)
            id == "translation" -> listOf(AiCapability.TRANSLATION)
            id == "topic_classify" -> listOf(AiCapability.AI_TOPIC_CLASSIFY)
            id == "semantic_search" -> listOf(AiCapability.SEMANTIC_SEARCH)
            id == "podcast" -> listOf(AiCapability.PODCAST)
            else -> emptyList()
        }

        fun isCloudModelPickerEnabled(choice: String?): Boolean =
            choice == ModelChoice.CLOUD_ONLY ||
                choice == ModelChoice.CLOUD_TEXT_SYSTEM_TTS ||
                choice == ModelChoice.ON_DEVICE_WHEN_OFFLINE

        fun cloudModelLabelForRow(id: String, state: LlmSettingsUiState): String {
            if (id == "podcast" &&
                state.capabilityChoices[AiCapability.PODCAST.key] == ModelChoice.CLOUD_ONLY
            ) {
                return "豆包播客大模型"
            }
            val cap = capabilitiesForRowId(id).firstOrNull() ?: return DeepSeekModel.DISPLAY_V4_FLASH
            return DeepSeekModel.displayNameForModelId(
                state.capabilityCloudModels[cap.key] ?: CloudModelResolver.modelIdForCapability(cap)
            )
        }

        fun cloudPickerEnabledForRow(rowId: String, currentChoice: String?, state: LlmSettingsUiState): Boolean {
            val caps = capabilitiesForRowId(rowId)
            if (caps.isEmpty()) return isCloudModelPickerEnabled(currentChoice ?: ModelChoice.CLOUD_ONLY)
            return caps.any { cap ->
                isCloudModelPickerEnabled(state.capabilityChoices[cap.key] ?: cap.defaultChoice)
            }
        }
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LlmSettingsViewModel(
                        AppContainer.deepSeekDataStore,
                        AppContainer.volcEngineTtsDataStore,
                        AppContainer.onDeviceLlmDataStore,
                        AppContainer.onDeviceLlmManager,
                        LlmEngineOperations(AppContainer.llmTaskRouter),
                        AppContainer.appContext,
                        { AppContainer.preVecScheduler.resetFailedLanesForBackendSettingChange(it) },
                    ) as T
            }
    }

    internal val exceptionHandler = CoroutineExceptionHandler { _, t -> Log.e(TAG, "Unhandled", t) }

    internal val _state = MutableStateFlow(LlmSettingsUiState())
    val state: StateFlow<LlmSettingsUiState> = _state.asStateFlow()

    /** AI 能力页：任一槽位部署后触发 Embedding 加载（Screen 不直调 Router）。 */
    suspend fun ensureEmbeddingLoaded() {
        withContext(Dispatchers.IO) {
            try {
                llmEngine.ensureEmbeddingLoaded()
            } catch (_: Exception) { }
        }
    }

    init {
        // ── Observe DeepSeek DataStore flows ──
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.apiKey.collect { key ->
                _state.update {
                    it.copy(
                        apiKey = key,
                        inputKey = DeepSeekDataStore.effectiveApiKey(key)
                    )
                }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.apiKeyHistory.collect { history ->
                _state.update { it.copy(apiKeyHistory = history) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.balanceCache.collect { cache ->
                _state.update { s ->
                    s.copy(
                        balanceCache = cache,
                        balanceInfo = if (cache.isNotBlank()) cache else s.balanceInfo
                    )
                }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            volcEngineTtsDataStore.apiKey.collect { key ->
                _state.update { it.copy(volcApiKey = key) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            volcEngineTtsDataStore.appId.collect { value ->
                _state.update { it.copy(volcAppId = value) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            volcEngineTtsDataStore.accessKey.collect { value ->
                _state.update { it.copy(volcAccessKey = value) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            volcEngineTtsDataStore.instanceId.collect { value ->
                _state.update { it.copy(volcInstanceId = value) }
            }
        }

        // ── Observe on-device slot progress/stage flows ──
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployProgress(ModelSlot.SUMMARY).collect { p ->
                _state.update { it.copy(summaryProgress = p) }
                refreshDeploymentState()
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployProgress(ModelSlot.EMBED).collect { p ->
                _state.update { it.copy(embedProgress = p) }
                refreshDeploymentState()
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployStageMessage(ModelSlot.SUMMARY).collect { msg ->
                _state.update { it.copy(summaryStage = msg) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployStageMessage(ModelSlot.EMBED).collect { msg ->
                _state.update { it.copy(embedStage = msg) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployProgressForMainLite(ModelSlot.SUMMARY).collect { p ->
                _state.update { it.copy(summaryMainLiteProgress = p) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.deployStageMessageForMainLite(ModelSlot.SUMMARY).collect { msg ->
                _state.update { it.copy(summaryMainLiteStage = msg) }
            }
        }

        // ── Observe model choice flows ──
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoiceMultiSummary.collect { c ->
                _state.update { it.copy(choiceMulti = c) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoiceFavoriteSummary.collect { c ->
                _state.update { it.copy(choiceFavorite = c) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoiceTranslation.collect { c ->
                _state.update { it.copy(choiceTranslation = c) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoiceTopicClassify.collect { c ->
                _state.update { it.copy(choiceTopicClassify = c) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoiceSemanticSearch.collect { c ->
                _state.update { it.copy(choiceSemanticSearch = c) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.aiSearchOnDeviceVariant.collect { v ->
                _state.update { it.copy(aiSearchOnDeviceVariant = v) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelChoicePodcast.collect { c ->
                _state.update { it.copy(choicePodcast = c) }
            }
        }
        val settingsCapabilities = AiCapability.entries
        settingsCapabilities.forEach { capability ->
            viewModelScope.launch(exceptionHandler) {
                onDeviceLlmDataStore.modelChoiceForCapability(capability).collect { choice ->
                    _state.update { state ->
                        state.copy(capabilityChoices = state.capabilityChoices + (capability.key to choice))
                    }
                }
            }
        }
        settingsCapabilities.forEach { capability ->
            viewModelScope.launch(exceptionHandler) {
                onDeviceLlmDataStore.forcedLevelForCapability(capability).collect { level ->
                    _state.update { state ->
                        state.copy(capabilityForcedLevels = state.capabilityForcedLevels + (capability.key to level))
                    }
                }
            }
        }
        settingsCapabilities.forEach { capability ->
            viewModelScope.launch(exceptionHandler) {
                onDeviceLlmDataStore.cloudModelForCapability(capability).collect { modelId ->
                    _state.update { state ->
                        if (modelId == null) {
                            state.copy(capabilityCloudModels = state.capabilityCloudModels - capability.key)
                        } else {
                            state.copy(capabilityCloudModels = state.capabilityCloudModels + (capability.key to modelId))
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                onDeviceLlmDataStore.openClSupportKnown,
                onDeviceLlmDataStore.openClSupported,
            ) { known, supported -> known to supported }.collect { (known, supported) ->
                _state.update { it.copy(openClSupportKnown = known, openClSupported = supported) }
                if (OnDeviceBackendRowVisibility.shouldPersistCpu(known, supported)) {
                    onDeviceLlmDataStore.persistCpuOnlyBackends()
                }
            }
        }
        viewModelScope.launch {
            onDeviceLlmDataStore.hexagonSupported.collect { supported ->
                _state.update { it.copy(hexagonSupported = supported) }
            }
        }
        viewModelScope.launch {
            onDeviceLlmDataStore.openClProbeRaw.collect { raw ->
                val reason = raw?.takeIf { it.startsWith("unsupported:") }?.removePrefix("unsupported:")
                _state.update { it.copy(openClUnsupportedReason = reason) }
            }
        }
        listOf(
            "multi" to AiCapability.MULTI_SUMMARY,
            "favorite" to AiCapability.FAVORITE_SUMMARY,
            "translation" to AiCapability.TRANSLATION,
            "topic_classify" to AiCapability.AI_TOPIC_CLASSIFY,
            "semantic_search" to AiCapability.SEMANTIC_SEARCH,
            "podcast" to AiCapability.PODCAST,
        ).forEach { (rowId, cap) ->
            viewModelScope.launch(exceptionHandler) {
                onDeviceLlmDataStore.llmVariantResolvedForCapability(cap).collect { v ->
                    _state.update { s -> s.copy(llmVariantByRowId = s.llmVariantByRowId + (rowId to v)) }
                }
            }
        }
        LlmSettingsViewModel.mergedCapabilityGroups.keys.forEach { gid ->
            viewModelScope.launch(exceptionHandler) {
                onDeviceLlmDataStore.llmVariantForGroup(gid).collect { v ->
                    val rowId = "capability_group:$gid"
                    _state.update { s -> s.copy(llmVariantByRowId = s.llmVariantByRowId + (rowId to v)) }
                }
            }
        }

        // 各能力行「上次非 DISABLED 选择」初始快照（开关关闭时运行方式仍显示用户设定值）
        viewModelScope.launch(exceptionHandler) {
            val map = mutableMapOf<String, String>()
            listOf(
                "multi" to AiCapability.MULTI_SUMMARY,
                "favorite" to AiCapability.FAVORITE_SUMMARY,
                "translation" to AiCapability.TRANSLATION,
                "topic_classify" to AiCapability.AI_TOPIC_CLASSIFY,
                "semantic_search" to AiCapability.SEMANTIC_SEARCH,
                "podcast" to AiCapability.PODCAST,
            ).forEach { (rowId, cap) ->
                map[rowId] = onDeviceLlmDataStore.getLastModelChoiceForCapability(cap)
            }
            map["capability:${AiCapability.AI_USER_PROFILE.key}"] =
                onDeviceLlmDataStore.getLastModelChoiceForCapability(AiCapability.AI_USER_PROFILE)
            mergedCapabilityGroups.forEach { (gid, caps) ->
                val lasts = caps.map { onDeviceLlmDataStore.getLastModelChoiceForCapability(it) }.distinct()
                map["capability_group:$gid"] = if (lasts.size == 1) lasts.first() else ModelChoice.CLOUD_ONLY
            }
            _state.update { it.copy(lastChoiceByRowId = map) }
        }

        // ── Observe web search toggle ──
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.webSearchEnabled.collect { enabled ->
                _state.update { it.copy(webSearchEnabled = enabled) }
            }
        }

        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.autoCleanMmapOnGarbage.collect { enabled ->
                _state.update { it.copy(autoCleanMmapOnGarbage = enabled) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.modelResidencyEnabled.collect { enabled ->
                _state.update { it.copy(modelResidencyEnabled = enabled) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.cpuResidencyConfigDemand.collect { demand ->
                _state.update { it.copy(cpuResidencyConfigDemand = demand) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.embeddingBackendMode.collect { mode ->
                _state.update { it.copy(embeddingBackendMode = mode) }
            }
        }
        viewModelScope.launch(exceptionHandler) {
            onDeviceLlmDataStore.preVecForegroundAllowed.collect { allowed ->
                _state.update { it.copy(preVecForegroundAllowed = allowed) }
            }
        }
        // 加载失败提示：预向量化车道 Failed 原因贯通到设置页（产品目标 4）。
        viewModelScope.launch(exceptionHandler) {
            com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().backgroundPreVectorizationState.collect { prevec ->
                val hint = listOf(prevec.standard, prevec.enhancement)
                    .firstOrNull {
                        it.status == com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus.Failed &&
                            !it.failureReason.isNullOrBlank()
                    }
                    ?.failureReason
                _state.update { it.copy(embeddingBackendFailureHint = hint) }
            }
        }

        // ── Initial deployment state check ──
        viewModelScope.launch(exceptionHandler) { refreshDeploymentState() }
    }

    // ── DeepSeek actions ──

    fun updateInputKey(value: String) {
        _state.update { it.copy(inputKey = value) }
    }

    fun saveApiKey() {
        val key = _state.value.inputKey.trim()
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.setApiKey(key)
            _state.update { it.copy(toastMessage = "已保存") }
        }
    }

    fun restoreHistoryKey(key: String) {
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.setApiKey(key)
            _state.update { it.copy(inputKey = key, toastMessage = "已恢复") }
        }
    }

    fun removeHistoryKey(key: String) {
        viewModelScope.launch(exceptionHandler) {
            deepSeekDataStore.removeFromApiKeyHistory(key)
        }
    }

    fun queryBalance() {
        _state.update { it.copy(loadingBalance = true, balanceInfo = null) }
        viewModelScope.launch(exceptionHandler) {
            val key = deepSeekDataStore.getEffectiveApiKey()
            llmEngine.getBalance(key)
                .onSuccess { resp ->
                    val formatted = DeepSeekCallGuard.formatBalanceResponse(resp)
                    _state.update { it.copy(balanceInfo = formatted, loadingBalance = false) }
                    if (formatted.isNotBlank()) {
                        deepSeekDataStore.setBalanceCache(formatted)
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(balanceInfo = "查询失败: ${e.message}", loadingBalance = false)
                    }
                }
        }
    }

    // ── On-device slot actions ──

    fun setImportSlotTarget(slot: ModelSlot) {
        _state.update { it.copy(importSlotTarget = slot) }
    }

    fun deployFromUri(uri: Uri) {
        val slot = _state.value.importSlotTarget
        viewModelScope.launch(exceptionHandler) {
            // 检测是否为 zip 文件：优先检查 MIME type，其次检查文件名和 URI
            val context = appContext
            val mimeType = try {
                context.contentResolver.getType(uri) ?: ""
            } catch (e: Exception) {
                Log.w("LlmSettingsViewModel", "deployFromUri: failed to get MIME type for $uri", e)
                ""
            }
            val fileName = uri.lastPathSegment ?: ""
            val uriString = uri.toString()
            
            // 多种方式检测 zip 文件
            val isZip = mimeType.contains("zip", ignoreCase = true) || 
                       mimeType.contains("application/x-zip", ignoreCase = true) ||
                       mimeType.contains("application/zip", ignoreCase = true) ||
                       fileName.endsWith(".zip", ignoreCase = true) ||
                       uriString.endsWith(".zip", ignoreCase = true) ||
                       uriString.contains(".zip", ignoreCase = true)
            
            Log.d("LlmSettingsViewModel", "deployFromUri: uri=$uri, mimeType=$mimeType, fileName=$fileName, isZip=$isZip")
            
            // MNN 模型支持 zip 包（包含 MNN 目录结构）或直接目录
            val ok = if (isZip) {
                onDeviceLlmManager.deployFromZipUri(uri, slot)
            } else {
                onDeviceLlmManager.deployFromMnnUri(uri, slot)
            }
            val errorMsg = if (!ok) {
                onDeviceLlmDataStore.deployError(slot).first() ?: "部署失败"
            } else null
            val softOpenClHint = if (ok && slot == ModelSlot.SUMMARY) {
                onDeviceLlmDataStore.deployStageMessage(slot).first()
                    ?.takeIf { it.contains("OpenCL 预编译失败") }
            } else null
            _state.update {
                it.copy(toastMessage = when {
                    !ok -> "${slot.displayName}${errorMsg ?: "部署失败"}"
                    softOpenClHint != null -> "${slot.displayName}部署完成（$softOpenClHint）"
                    slot == ModelSlot.SUMMARY && _state.value.openClSupported ->
                        "${slot.displayName}部署完成（含 OpenCL 分块冷编译）"
                    else -> "${slot.displayName}部署完成"
                })
            }
        }
    }

    /** 校验指定槽位主模型/Embedding/Reranker 能否成功加载（不包含 Draft）。仅当该槽位已部署时有效。耗时操作在 IO 线程执行，避免主线程卡顿。 */
    fun validateSlot(slot: ModelSlot) {
        _state.update { it.copy(validatingSlot = slot, validatingMainLite = false) }
        viewModelScope.launch(exceptionHandler) {
            if (!onDeviceLlmManager.isModelDeployed(slot)) {
                _state.update {
                    it.copy(validatingSlot = null, validatingMainLite = false, toastMessage = "请先部署${slot.displayName}")
                }
                return@launch
            }
            val path = onDeviceLlmManager.getDeployedModelPath(slot)
            val message = withContext(Dispatchers.IO) {
                val loadOk = try {
                    llmEngine.validateSlotLoad(slot)
                } catch (e: Exception) {
                    Log.e("LlmSettingsViewModel", "validateSlot: exception for slot=$slot", e)
                    false
                }
                if (loadOk) {
                    val message = if (slot == ModelSlot.SUMMARY) {
                        val dynamicShape = path?.let { InferenceBackendLabels.checkModelDynamicShape(it) }
                        val dynamicShapeNote = when (dynamicShape) {
                            true -> "；支持动态形状"
                            false -> "；不支持动态形状"
                            null -> "；动态形状检测未完成（主模型已能加载）"
                        }
                        "${slot.displayName}加载校验通过$dynamicShapeNote"
                    } else {
                        "${slot.displayName}加载校验通过"
                    }
                    message
                } else {
                    val fileInfo = path?.let { "文件: ${java.io.File(it).name}" } ?: ""
                    "${slot.displayName}加载失败${if (fileInfo.isNotEmpty()) "，$fileInfo" else ""}。请检查模型文件完整性或查看日志"
                }
            }
            // 校验后保留 OpenCL 分块冷编译 cachefile，不再整目录 wipe mmap
            _state.update {
                it.copy(validatingSlot = null, validatingMainLite = false, toastMessage = message)
            }
        }
    }

    /** 校验 Main Lite 单路权重。 */
    fun validateMainLiteSlot(slot: ModelSlot) {
        if (slot == ModelSlot.EMBED) return
        _state.update { it.copy(validatingSlot = slot, validatingMainLite = true) }
        viewModelScope.launch(exceptionHandler) {
            if (!onDeviceLlmManager.isMainLiteDeployed(slot)) {
                _state.update {
                    it.copy(validatingSlot = null, validatingMainLite = false, toastMessage = "请先部署 Main")
                }
                return@launch
            }
            val litePath = onDeviceLlmManager.getDeployedMainLitePath(slot)
            if (litePath == null) {
                _state.update {
                    it.copy(validatingSlot = null, validatingMainLite = false, toastMessage = "未找到模型路径")
                }
                return@launch
            }
            val message = withContext(Dispatchers.IO) {
                val ok = try {
                    llmEngine.validateDraftLoad(slot)
                } catch (e: Exception) {
                    Log.e("LlmSettingsViewModel", "validateMainLiteSlot: exception for slot=$slot", e)
                    false
                }
                if (ok) {
                    val draftDynamicShape = InferenceBackendLabels.checkModelDynamicShape(litePath)
                    val draftShapeNote = when (draftDynamicShape) {
                        true -> "；支持动态形状"
                        false -> "；不支持动态形状"
                        null -> "；动态形状检测未完成"
                    }
                    "${slot.displayName} 加载校验通过$draftShapeNote"
                } else {
                    "${slot.displayName} 加载失败，请检查文件或日志"
                }
            }
            // 校验后保留 OpenCL 分块冷编译 cachefile
            _state.update {
                it.copy(validatingSlot = null, validatingMainLite = false, toastMessage = message)
            }
        }
    }

    fun requestDeleteSlot(slot: ModelSlot) {
        _state.update { it.copy(deleteSlotTarget = slot) }
    }

    fun dismissDeleteDialog() {
        _state.update { it.copy(deleteSlotTarget = null) }
    }

    fun confirmDeleteSlot() {
        val slot = _state.value.deleteSlotTarget ?: return
        viewModelScope.launch(exceptionHandler) {
            val ok = onDeviceLlmManager.cleanupMainModelOnly(slot)
            if (ok) {
                // 仅清 Main 对应 mmap（含 OpenCL cachefile），保留 Main Lite 冷编译缓存
                llmEngine.clearMmapCacheForSlot(
                    slot,
                    isMainLitePath = if (slot == ModelSlot.SUMMARY) false else null,
                )
            }
            val message = when {
                !ok -> "删除失败"
                slot == ModelSlot.SUMMARY -> "Main 模型已删除"
                else -> "已删除"
            }
            _state.update {
                it.copy(
                    deleteSlotTarget = null,
                    toastMessage = message
                )
            }
            if (ok) refreshDeploymentState()
        }
    }

    /** 已部署 Main / Main Lite：手动触发 OpenCL 分块冷编译写盘。 */
    fun requestOpenClChunkWarmup(isMainLite: Boolean) {
        viewModelScope.launch(exceptionHandler) {
            if (!_state.value.openClSupported) {
                _state.update {
                    it.copy(toastMessage = "本机不支持 OpenCL，无法预编译")
                }
                return@launch
            }
            val path = if (isMainLite) {
                onDeviceLlmManager.getDeployedMainLitePath(ModelSlot.SUMMARY)
            } else {
                onDeviceLlmManager.getDeployedModelPath(ModelSlot.SUMMARY)
            }
            if (path == null) {
                _state.update {
                    it.copy(toastMessage = "请先部署 Main")
                }
                return@launch
            }
            _state.update {
                if (isMainLite) it.copy(openClWarmupMainLiteBusy = true)
                else it.copy(openClWarmupMainBusy = true)
            }
            val result = withContext(Dispatchers.IO) {
                llmEngine.openClSerialChunkWarmupForImport(
                    modelPath = path,
                    isMainLite = isMainLite,
                )
            }
            _state.update {
                it.copy(
                    openClWarmupMainBusy = false,
                    openClWarmupMainLiteBusy = false,
                    toastMessage = if (result.startsWith("ok")) {
                        "Main OpenCL 预编译完成"
                    } else {
                        "OpenCL 预编译失败：$result"
                    },
                )
            }
        }
    }

    // ── Web search toggle ──

    fun setWebSearchEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { onDeviceLlmDataStore.setWebSearchEnabled(enabled) }
    }

    fun setModelResidencyEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { onDeviceLlmDataStore.setModelResidencyEnabled(enabled) }
    }

    fun setEmbeddingBackendMode(mode: String) {
        _state.update { it.copy(modelMenuExpandedKey = null) }
        viewModelScope.launch(exceptionHandler) {
            withContext(Dispatchers.IO) {
                // 1) 档位写入与 UI 反馈立即生效，不排在 Embedding 互斥锁后
                //（CONCESSION 档 encode 单 chunk 可持锁 10–30s，旧实现导致菜单点击「概率性无响应」）。
                onDeviceLlmDataStore.setEmbeddingBackendMode(mode)
                com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().refreshPreVectorizationPipelineLabelsForConfiguredMode()
                // 2) 重置 Failed / 带原因暂停的车道并重启调度（产品目标 4 决策）。
                resetPreVecLanesForBackendChange("embedding-mode-changed")
                // 3) 尽力即时卸载不匹配后端（有界 5s）；拿不到锁则跳过——
                //    所有加载路径（ensureEmbeddingLoaded / ensureEmbeddingLoadedForPreVectorization）
                //    均有 mismatch 自检，下一批/下一次搜索会自行 unload+reload，无正确性损失。
                EmbeddingNpuGate.withBoundedEmbeddingLockOrNull(timeoutMs = 5_000L) {
                    llmEngine.unloadEmbeddingIfBackendMismatch(mode)
                }
            }
        }
    }

    /** 「前台继续预向量化」开关；门控经端侧设置 DataStore Flow 自动生效。 */
    fun setPreVecForegroundAllowed(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { onDeviceLlmDataStore.setPreVecForegroundAllowed(enabled) }
    }

    fun setAutoCleanMmapOnGarbage(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { onDeviceLlmDataStore.setAutoCleanMmapOnGarbage(enabled) }
    }

    fun clearMmapCache() {
        viewModelScope.launch(exceptionHandler) {
            val deleted = withContext(Dispatchers.IO) { llmEngine.clearAllMmapCache() }
            _state.update {
                it.copy(toastMessage = if (deleted) {
                    "mmap 已清除（已保留 OpenCL 分块预编译缓存），下次推理将重新 warmup"
                } else {
                    "mmap 缓存目录不存在或清除失败"
                })
            }
        }
    }

    // ── Model choice actions ──

    /**
     * 该行切到 [choice] 还缺哪些端侧模型（显示名）；不需要端侧时为空。
     * Main（含轻量版）是否就绪由 [aiCapabilityChoiceBlockMessage] 判定；这里只补语义搜索「向量 + Main」档位的 Main。
     */
    private suspend fun missingModelsForChoice(id: String, choice: String): List<String> {
        val needOnDevice = choice == ModelChoice.ALWAYS_ON_DEVICE || choice == ModelChoice.ON_DEVICE_WHEN_OFFLINE
        if (!needOnDevice || id != "semantic_search") return emptyList()
        val variant = com.xmankevin.lightspot.data.llm.aisearch.parseAiSearchOnDeviceVariant(
            onDeviceLlmDataStore.getAiSearchOnDeviceVariant(),
        )
        val requiredSlots = when (variant) {
            com.xmankevin.lightspot.data.llm.aisearch.AiSearchSetting.EMBEDDING_PLUS_MAIN ->
                listOf(ModelSlot.EMBED to "Embedding", ModelSlot.SUMMARY to "Main")
            else -> listOf(ModelSlot.EMBED to "Embedding")
        }
        return requiredSlots
            .filter { (slot, _) -> !onDeviceLlmManager.isModelDeployed(slot) }
            .map { (_, name) -> name }
    }

    fun setModelChoice(id: String, choice: String) {
        viewModelScope.launch(exceptionHandler) { applyModelChoice(id, choice) }
    }

    /** 被拦下时写提示并返回 false；写入成功返回 true。 */
    private suspend fun applyModelChoice(id: String, choice: String): Boolean {
        val availability = _state.value.runAvailability()
        if (choice != ModelChoice.DISABLED) {
            val blocked = aiCapabilityChoiceBlockMessage(id, choice, availability)
            if (blocked != null) {
                _state.update { it.copy(toastMessage = blocked, modelMenuExpandedKey = null) }
                rejectCapabilitySwitch(id)
                return false
            }
        }
        val missing = missingModelsForChoice(id, choice)
        if (missing.isNotEmpty()) {
            _state.update {
                it.copy(toastMessage = "需要先导入 ${missing.joinToString("、")} 模型", modelMenuExpandedKey = null)
            }
            rejectCapabilitySwitch(id)
            return false
        }
        // 单一写入口：记上次选项（开关恢复用）、规范化、同步路由快照。
        val caps = capabilitiesForRowId(id)
        caps.forEach { capability ->
            onDeviceLlmDataStore.setModelChoiceForCapability(capability, choice)
        }
        _state.update {
            it.copy(
                modelMenuExpandedKey = null,
                capabilityChoices = it.capabilityChoices + caps.associate { capability -> capability.key to choice },
                lastChoiceByRowId = if (choice != ModelChoice.DISABLED) {
                    it.lastChoiceByRowId + (id to choice)
                } else it.lastChoiceByRowId,
            )
        }
        return true
    }

    fun setAiSearchOnDeviceVariant(variantRaw: String) {
        viewModelScope.launch(exceptionHandler) {
            val variant = com.xmankevin.lightspot.data.llm.aisearch.parseAiSearchOnDeviceVariant(variantRaw)
            val decision = com.xmankevin.lightspot.data.llm.aisearch.canSelectOnDeviceAiSearch(
                variant = variant,
                embedDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED),
                mainDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.SUMMARY),
            )
            if (!decision.allowed) {
                _state.update { it.copy(toastMessage = decision.toast, modelMenuExpandedKey = null) }
                return@launch
            }
            onDeviceLlmDataStore.setAiSearchOnDeviceVariant(
                com.xmankevin.lightspot.data.llm.aisearch.persistAiSearchOnDeviceVariant(variant),
            )
            _state.update { it.copy(modelMenuExpandedKey = null) }
        }
    }

    private fun rejectCapabilitySwitch(id: String) {
        _state.update { state ->
            val next = (state.capabilitySwitchEpoch[id] ?: 0) + 1
            state.copy(capabilitySwitchEpoch = state.capabilitySwitchEpoch + (id to next))
        }
    }

    /** 7.7 开关重新开启时恢复上次非 DISABLED choice；group 内 last 不一致时回退 CLOUD_ONLY。 */
    fun restoreLastModelChoice(id: String) {
        viewModelScope.launch(exceptionHandler) {
            val caps = capabilitiesForRowId(id)
            if (caps.isEmpty()) {
                _state.update { it.copy(modelMenuExpandedKey = null) }
                rejectCapabilitySwitch(id)
                return@launch
            }
            val lasts = caps.map { onDeviceLlmDataStore.getLastModelChoiceForCapability(it) }.distinct()
            val preferred = if (lasts.size == 1) lasts.first() else ModelChoice.CLOUD_ONLY
            val availability = _state.value.runAvailability()
            val restored = preferred.takeIf { aiCapabilityChoiceAllowed(id, it, availability) }
                ?: aiCapabilityFirstAllowedChoice(id, availability)
            if (restored == null) {
                _state.update { it.copy(toastMessage = aiCapabilityEnableBlockedMessage(id), modelMenuExpandedKey = null) }
                rejectCapabilitySwitch(id)
                return@launch
            }
            // 开关只管开/关：上次是端侧但模型未导入时，另有可用运行方式就改用那一种并说明；菜单里直接选端侧仍须先导入。
            val missing = missingModelsForChoice(id, restored)
            if (missing.isEmpty()) {
                if (!applyModelChoice(id, restored)) rejectCapabilitySwitch(id)
                return@launch
            }
            val fallback = aiCapabilityFirstAllowedChoice(id, availability)
            if (fallback == null || fallback == restored) {
                _state.update {
                    it.copy(toastMessage = "需要先导入 ${missing.joinToString("、")} 模型", modelMenuExpandedKey = null)
                }
                rejectCapabilitySwitch(id)
                return@launch
            }
            if (applyModelChoice(id, fallback)) {
                _state.update {
                    it.copy(toastMessage = "未导入 ${missing.joinToString("、")} 模型，已按「${aiCapabilityChoiceLabel(fallback)}」开启")
                }
            } else {
                rejectCapabilitySwitch(id)
            }
        }
    }

    /** 设置某能力或分组的端侧档位（0=自动，1–5；分组内全部能力同步）。 */
    fun setForcedLevel(id: String, level: Int) {
        viewModelScope.launch(exceptionHandler) {
            val v = ForcedBackendTier.coerce(level)
            when {
                id.startsWith("capability_group:") -> {
                    val groupId = id.removePrefix("capability_group:")
                    mergedCapabilityGroups[groupId]?.forEach { cap ->
                        onDeviceLlmDataStore.setForcedLevelForCapability(cap, v)
                    }
                }
                id.startsWith("capability:") -> {
                    AiCapability.fromKey(id.removePrefix("capability:"))?.let { cap ->
                        onDeviceLlmDataStore.setForcedLevelForCapability(cap, v)
                    }
                }
                else -> {
                    val cap = when (id) {
                        "multi" -> AiCapability.MULTI_SUMMARY
                        "favorite" -> AiCapability.FAVORITE_SUMMARY
                        "translation" -> AiCapability.TRANSLATION
                        "topic_classify" -> AiCapability.AI_TOPIC_CLASSIFY
                        "semantic_search" -> AiCapability.SEMANTIC_SEARCH
                        "podcast" -> AiCapability.PODCAST
                        else -> null
                    }
                    cap?.let { onDeviceLlmDataStore.setForcedLevelForCapability(it, v) }
                }
            }
            _state.update { it.copy(modelMenuExpandedKey = null) }
        }
    }

    /** 设置某能力或分组的云端 DeepSeek 档位（Pro / Flash）。 */
    fun setCloudModel(id: String, modelId: String) {
        viewModelScope.launch(exceptionHandler) {
            capabilitiesForRowId(id).forEach { cap ->
                onDeviceLlmDataStore.setCloudModelForCapability(cap, modelId)
            }
            _state.update { it.copy(modelMenuExpandedKey = null) }
        }
    }

    /** 端侧模型变体：Main 或 Main Lite（行 id 规则同 [setModelChoice]）。 */
    fun setLlmVariant(id: String, variant: String) {
        viewModelScope.launch(exceptionHandler) {
            when {
                id.startsWith("capability_group:") -> {
                    val groupId = id.removePrefix("capability_group:")
                    onDeviceLlmDataStore.setLlmVariantForGroup(groupId, variant)
                }
                else -> {
                    val cap = when (id) {
                        "multi" -> AiCapability.MULTI_SUMMARY
                        "favorite" -> AiCapability.FAVORITE_SUMMARY
                        "translation" -> AiCapability.TRANSLATION
                        "topic_classify" -> AiCapability.AI_TOPIC_CLASSIFY
                        "semantic_search" -> AiCapability.SEMANTIC_SEARCH
                        "podcast" -> AiCapability.PODCAST
                        else -> null
                    }
                    cap?.let { onDeviceLlmDataStore.setLlmVariantForCapability(it, variant) }
                }
            }
            _state.update { it.copy(modelMenuExpandedKey = null) }
        }
    }

    fun toggleModelMenu(id: String) {
        _state.update {
            it.copy(modelMenuExpandedKey = if (it.modelMenuExpandedKey == id) null else id)
        }
    }

    fun dismissModelMenu() {
        _state.update { it.copy(modelMenuExpandedKey = null) }
    }


    // ── Toast ──

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    // ── Internal ──

    internal suspend fun refreshDeploymentState() {
        val sDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.SUMMARY)
        val eDeployed = onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED)
        val sName = onDeviceLlmDataStore.getModelName(ModelSlot.SUMMARY)
        val eName = onDeviceLlmDataStore.getModelName(ModelSlot.EMBED)
        val sMainLiteDeployed = onDeviceLlmManager.isMainLiteDeployed(ModelSlot.SUMMARY)
        val sMainLiteName = onDeviceLlmDataStore.getMainLiteName(ModelSlot.SUMMARY)

        _state.update {
            it.copy(
                summaryDeployed = sDeployed,
                embedDeployed = eDeployed,
                deploymentStateReady = true,
                summaryName = sName,
                embedName = eName,
                summaryMainLiteDeployed = sMainLiteDeployed,
                summaryMainLiteName = sMainLiteName,
            )
        }
        com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().updateBackgroundPreVectorizationState { current ->
            syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
                state = current,
                embedDeployed = eDeployed
            )
        }
        reconcileCapabilityRunModes()
    }

    /** 删模型等不经部署进度的变化在这里补一次；密钥变化由进程级 [AiCapabilityRunModeCoordinator] 观察。 */
    private suspend fun reconcileCapabilityRunModes() {
        AiCapabilityRunModeCoordinator.reconcileNow(
            deepSeekDataStore = deepSeekDataStore,
            volcEngineTtsDataStore = volcEngineTtsDataStore,
            onDeviceLlmManager = onDeviceLlmManager,
            onDeviceLlmDataStore = onDeviceLlmDataStore,
        )
    }
}
