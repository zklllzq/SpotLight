package com.xmankevin.lightspot.data.prefs

import androidx.datastore.preferences.core.Preferences

/**
 * 每能力 [ModelChoice] 的读取归一：能力键优先，回退旧版按功能键（含 `semantic_hybrid` /
 * `cloud_rewrite_tts_on_device` 等历史值的归一），非播客能力拒收 [ModelChoice.CLOUD_TEXT_SYSTEM_TTS]。
 * 纯 [Preferences] 读侧规则，不写库。
 */

/** 非播客能力不接受 [ModelChoice.CLOUD_TEXT_SYSTEM_TTS]（配置导入污染时归一）。 */
internal fun OnDeviceLlmDataStore.normalizeChoiceForCapability(capability: AiCapability, choice: String): String =
    when {
        capability != AiCapability.PODCAST && choice == ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> ModelChoice.CLOUD_ONLY
        // 旧版语义搜索「混合」档：导入老配置时仍可能出现
        capability == AiCapability.SEMANTIC_SEARCH && choice == "semantic_hybrid" -> ModelChoice.ON_DEVICE_WHEN_OFFLINE
        else -> choice
    }

internal fun OnDeviceLlmDataStore.readModelChoiceFromPrefs(prefs: Preferences, capability: AiCapability): String? {
    prefs[OnDeviceLlmDataStore.capabilityModelChoiceKey(capability)]?.let { return it }
    return when (capability) {
        AiCapability.MULTI_SUMMARY -> prefs[OnDeviceLlmDataStore.MODEL_CHOICE_MULTI_SUMMARY]
        AiCapability.FAVORITE_SUMMARY -> prefs[OnDeviceLlmDataStore.MODEL_CHOICE_FAVORITE_SUMMARY]
        AiCapability.TRANSLATION -> prefs[OnDeviceLlmDataStore.MODEL_CHOICE_TRANSLATION]
        AiCapability.AI_TOPIC_CLASSIFY -> prefs[OnDeviceLlmDataStore.MODEL_CHOICE_TOPIC_CLASSIFY]
        AiCapability.SEMANTIC_SEARCH -> when (val v = prefs[OnDeviceLlmDataStore.MODEL_CHOICE_SEMANTIC_SEARCH]) {
            "semantic_hybrid" -> ModelChoice.ON_DEVICE_WHEN_OFFLINE
            else -> v
        }
        AiCapability.PODCAST -> prefs[OnDeviceLlmDataStore.MODEL_CHOICE_PODCAST]?.let { raw ->
            if (raw == ModelChoice.CLOUD_REWRITE_TTS_ON_DEVICE) ModelChoice.CLOUD_ONLY else raw
        }
        else -> null
    }
}

internal fun OnDeviceLlmDataStore.resolveModelChoice(prefs: Preferences, capability: AiCapability): String {
    val raw = readModelChoiceFromPrefs(prefs, capability) ?: capability.defaultChoice
    return normalizeChoiceForCapability(capability, raw)
}
