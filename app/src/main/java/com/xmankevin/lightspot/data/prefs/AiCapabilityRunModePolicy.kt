package com.xmankevin.lightspot.data.prefs

/** 一项 AI 能力此刻能不能选某种运行方式。 */
data class AiCapabilityRunAvailability(
    val deepSeekReady: Boolean,
    val volcReady: Boolean,
    val mainReady: Boolean,
    val embedReady: Boolean,
)

private fun aiCapabilityOnDeviceReady(rowId: String, availability: AiCapabilityRunAvailability): Boolean =
    if (rowId == "semantic_search") availability.embedReady else availability.mainReady

fun aiCapabilityChoiceAllowed(
    rowId: String,
    choice: String,
    availability: AiCapabilityRunAvailability,
): Boolean {
    val onDevice = aiCapabilityOnDeviceReady(rowId, availability)
    val podcast = rowId == "podcast"
    val cloudText = availability.deepSeekReady
    val podcastVoice = !podcast || availability.volcReady
    return when (choice) {
        ModelChoice.ALWAYS_ON_DEVICE -> onDevice
        ModelChoice.ON_DEVICE_WHEN_OFFLINE -> onDevice && cloudText && podcastVoice
        ModelChoice.CLOUD_ONLY -> cloudText && podcastVoice
        ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> podcast && cloudText
        else -> false
    }
}

private fun aiCapabilityChoices(rowId: String): List<String> = buildList {
    add(ModelChoice.ALWAYS_ON_DEVICE)
    add(ModelChoice.ON_DEVICE_WHEN_OFFLINE)
    add(ModelChoice.CLOUD_ONLY)
    if (rowId == "podcast") add(ModelChoice.CLOUD_TEXT_SYSTEM_TTS)
}

fun aiCapabilityCanEnable(rowId: String, availability: AiCapabilityRunAvailability): Boolean =
    aiCapabilityChoices(rowId).any { aiCapabilityChoiceAllowed(rowId, it, availability) }

fun aiCapabilityFirstAllowedChoice(
    rowId: String,
    availability: AiCapabilityRunAvailability,
): String? = aiCapabilityChoices(rowId).firstOrNull { aiCapabilityChoiceAllowed(rowId, it, availability) }

fun aiCapabilityChoiceBlockMessage(
    rowId: String,
    choice: String,
    availability: AiCapabilityRunAvailability,
): String? {
    if (aiCapabilityChoiceAllowed(rowId, choice, availability)) return null
    val onDevice = aiCapabilityOnDeviceReady(rowId, availability)
    val podcast = rowId == "podcast"
    return when (choice) {
        ModelChoice.ALWAYS_ON_DEVICE -> "需要先导入端侧模型"
        ModelChoice.ON_DEVICE_WHEN_OFFLINE -> when {
            !onDevice -> "需要先导入端侧模型"
            !availability.deepSeekReady -> "需要先配置 DeepSeek 密钥"
            podcast && !availability.volcReady -> "需要先配置火山引擎账号"
            else -> "当前不能使用这个运行方式"
        }
        ModelChoice.CLOUD_ONLY -> when {
            !availability.deepSeekReady -> "需要先配置 DeepSeek 密钥"
            podcast && !availability.volcReady -> "需要先配置火山引擎账号"
            else -> "当前不能使用这个运行方式"
        }
        ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> "需要先配置 DeepSeek 密钥"
        else -> "当前不能使用这个运行方式"
    }
}

/** 能力纠偏时用的设置行 id：语义搜索 / 播客单独，其余按 Main 云端规则。 */
fun aiCapabilityReconcileRowId(capabilityKey: String): String = when (capabilityKey) {
    "semantic_search" -> "semantic_search"
    "podcast" -> "podcast"
    else -> "multi"
}
