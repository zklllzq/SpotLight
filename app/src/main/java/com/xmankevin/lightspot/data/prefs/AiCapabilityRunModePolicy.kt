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

/** 端/云配置变化后，把已保存但不再合法的运行方式纠到仍可用的选项；两端都没有则关闭。 */
fun aiCapabilityReconcileChoice(
    rowId: String,
    current: String,
    availability: AiCapabilityRunAvailability,
): String {
    if (current == ModelChoice.DISABLED) return ModelChoice.DISABLED
    if (aiCapabilityChoiceAllowed(rowId, current, availability)) return current

    fun allowed(choice: String): Boolean = aiCapabilityChoiceAllowed(rowId, choice, availability)

    return when (current) {
        ModelChoice.CLOUD_ONLY, ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> when {
            allowed(ModelChoice.ALWAYS_ON_DEVICE) -> ModelChoice.ALWAYS_ON_DEVICE
            current == ModelChoice.CLOUD_TEXT_SYSTEM_TTS && allowed(ModelChoice.CLOUD_ONLY) ->
                ModelChoice.CLOUD_ONLY
            // 播客缺火山账号但 DeepSeek 在：留在云端文本，语音退到系统朗读。
            current == ModelChoice.CLOUD_ONLY && allowed(ModelChoice.CLOUD_TEXT_SYSTEM_TTS) ->
                ModelChoice.CLOUD_TEXT_SYSTEM_TTS
            else -> ModelChoice.DISABLED
        }
        ModelChoice.ON_DEVICE_WHEN_OFFLINE -> when {
            allowed(ModelChoice.ALWAYS_ON_DEVICE) -> ModelChoice.ALWAYS_ON_DEVICE
            allowed(ModelChoice.CLOUD_ONLY) -> ModelChoice.CLOUD_ONLY
            allowed(ModelChoice.CLOUD_TEXT_SYSTEM_TTS) -> ModelChoice.CLOUD_TEXT_SYSTEM_TTS
            else -> ModelChoice.DISABLED
        }
        // 播客火山账号可用时走云端语音，只有 DeepSeek 时才退到系统朗读。
        ModelChoice.ALWAYS_ON_DEVICE -> when {
            allowed(ModelChoice.CLOUD_ONLY) -> ModelChoice.CLOUD_ONLY
            allowed(ModelChoice.CLOUD_TEXT_SYSTEM_TTS) -> ModelChoice.CLOUD_TEXT_SYSTEM_TTS
            else -> ModelChoice.DISABLED
        }
        else -> ModelChoice.DISABLED
    }
}

/** 能力纠偏时用的设置行 id：语义搜索 / 播客单独，其余按 Main 云端规则。 */
fun aiCapabilityReconcileRowId(capabilityKey: String): String = when (capabilityKey) {
    "semantic_search" -> "semantic_search"
    "podcast" -> "podcast"
    else -> "multi"
}
