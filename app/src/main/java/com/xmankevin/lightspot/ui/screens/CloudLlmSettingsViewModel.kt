package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.engine.LlmEngineOperations
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 云端大模型设置页 ViewModel：Screen 只订本 VM，不直读 [AppContainer]。
 * Activity 级作用域（横屏切换子页不丢状态）。
 */
class CloudLlmSettingsViewModel(
    private val deepSeekDataStore: DeepSeekDataStore,
    private val volcEngineTtsDataStore: VolcEngineTtsDataStore,
    private val llmEngine: LlmEngineOperations,
) : ViewModel() {

    val deepSeekApiKey: StateFlow<String> = deepSeekDataStore.apiKey
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val deepSeekApiKeyHistory: StateFlow<Set<String>> = deepSeekDataStore.apiKeyHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val deepSeekBalanceCache: StateFlow<String> = deepSeekDataStore.balanceCache
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val volcApiKey: StateFlow<String> = volcEngineTtsDataStore.apiKey
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val volcAppId: StateFlow<String> = volcEngineTtsDataStore.appId
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val volcAccessKey: StateFlow<String> = volcEngineTtsDataStore.accessKey
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val volcInstanceId: StateFlow<String> = volcEngineTtsDataStore.instanceId
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val volcApiKeyHistory: StateFlow<Set<String>> = volcEngineTtsDataStore.apiKeyHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _balanceQueryLoading = MutableStateFlow(false)
    val balanceQueryLoading: StateFlow<Boolean> = _balanceQueryLoading.asStateFlow()

    private val _balanceQueryMessage = MutableStateFlow<String?>(null)
    val balanceQueryMessage: StateFlow<String?> = _balanceQueryMessage.asStateFlow()

    fun queryBalance() {
        viewModelScope.launch {
            _balanceQueryLoading.value = true
            _balanceQueryMessage.value = null
            val key = deepSeekDataStore.getEffectiveApiKey()
            llmEngine.getBalance(key)
                .onSuccess { resp ->
                    val formatted = DeepSeekCallGuard.formatBalanceResponse(resp)
                    if (formatted.isNotBlank()) {
                        deepSeekDataStore.setBalanceCache(formatted)
                    }
                    _balanceQueryMessage.value = formatted
                }
                .onFailure {
                    _balanceQueryMessage.value = "查询失败: ${it.message}"
                }
            _balanceQueryLoading.value = false
        }
    }

    fun setDeepSeekApiKey(key: String, onDone: () -> Unit) {
        viewModelScope.launch {
            deepSeekDataStore.setApiKey(key)
            onDone()
        }
    }

    fun setDeepSeekBalanceCache(formatted: String) {
        viewModelScope.launch {
            deepSeekDataStore.setBalanceCache(formatted)
        }
    }

    fun removeDeepSeekFromHistory(key: String, onDone: () -> Unit) {
        viewModelScope.launch {
            deepSeekDataStore.removeFromApiKeyHistory(key)
            onDone()
        }
    }

    fun setVolcAccount(
        apiKey: String,
        appId: String,
        accessKey: String,
        instanceId: String,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            volcEngineTtsDataStore.setAccount(
                VolcEngineTtsDataStore.SavedAccount(apiKey, appId, accessKey, instanceId),
            )
            onDone()
        }
    }

    fun restoreVolcAccount(
        account: VolcEngineTtsDataStore.SavedAccount,
        onDone: (VolcEngineTtsDataStore.SavedAccount) -> Unit,
    ) {
        viewModelScope.launch {
            onDone(volcEngineTtsDataStore.restoreAccount(account))
        }
    }

    fun removeVolcFromHistory(key: String, onDone: () -> Unit) {
        viewModelScope.launch {
            volcEngineTtsDataStore.removeFromApiKeyHistory(key)
            onDone()
        }
    }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CloudLlmSettingsViewModel(
                        deepSeekDataStore = AppContainer.deepSeekDataStore,
                        volcEngineTtsDataStore = AppContainer.volcEngineTtsDataStore,
                        llmEngine = LlmEngineOperations(AppContainer.llmTaskRouter),
                    ) as T
            }
    }
}
