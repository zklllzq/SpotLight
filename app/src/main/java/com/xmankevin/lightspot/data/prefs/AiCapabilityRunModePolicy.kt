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
    // 播客「始终使用云端 / 无网络时端侧」的云端是豆包，不走 DeepSeek。
    // 只有「端云协同」用 DeepSeek 写稿，再交给系统朗读。
    val cloudReady = if (podcast) availability.volcReady else availability.deepSeekReady
    return when (choice) {
        ModelChoice.ALWAYS_ON_DEVICE -> onDevice
        ModelChoice.ON_DEVICE_WHEN_OFFLINE -> onDevice && cloudReady
        ModelChoice.CLOUD_ONLY -> cloudReady
        ModelChoice.CLOUD_TEXT_SYSTEM_TTS -> podcast && availability.deepSeekReady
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

/** 总开关打不开时的提示。AI 搜索只认 DeepSeek 和 Embedding，不认 Main。 */
fun aiCapabilityEnableBlockedMessage(rowId: String): String = when (rowId) {
    "semantic_search" -> "需要先配置 DeepSeek 密钥，或导入 Embedding 模型"
    "podcast" -> "需要先配置豆包账号或 DeepSeek 密钥，或导入 Main 模型"
    else -> "需要先配置 DeepSeek 密钥，或导入 Main 模型"
}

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
    val missingOnDevice = if (rowId == "semantic_search") {
        "需要先导入 Embedding 模型"
    } else {
        "需要先导入 Main 模型"
    }
    return when (choice) {
        ModelChoice.ALWAYS_ON_DEVICE -> missingOnDevice
        ModelChoice.ON_DEVICE_WHEN_OFFLINE -> when {
            !onDevice -> missingOnDevice
            podcast && !availability.volcReady -> "需要先配置豆包账号"
            !podcast && !availability.deepSeekReady -> "需要先配置 DeepSeek 密钥"
            else -> "当前不能使用这个运行方式"
        }
        ModelChoice.CLOUD_ONLY -> when {
            podcast && !availability.volcReady -> "需要先配置豆包账号"
            !podcast && !availability.deepSeekReady -> "需要先配置 DeepSeek 密钥"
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
