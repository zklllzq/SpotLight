package com.xmankevin.lightspot.data.llm.aisearch

data class AiSearchCapabilityDecision(
    val allowed: Boolean,
    val toast: String? = null,
    val fallbackToCloud: Boolean = false,
)

fun canSelectOnDeviceAiSearch(
    variant: AiSearchSetting,
    embedDeployed: Boolean,
    mainDeployed: Boolean,
): AiSearchCapabilityDecision {
    return when (variant) {
        AiSearchSetting.CLOUD -> AiSearchCapabilityDecision(allowed = true)
        AiSearchSetting.EMBEDDING -> if (embedDeployed) {
            AiSearchCapabilityDecision(allowed = true)
        } else {
            AiSearchCapabilityDecision(allowed = false, toast = "需要先导入 Embedding 模型")
        }
        AiSearchSetting.EMBEDDING_PLUS_MAIN -> when {
            embedDeployed && mainDeployed -> AiSearchCapabilityDecision(allowed = true)
            !embedDeployed && !mainDeployed -> AiSearchCapabilityDecision(
                allowed = false,
                toast = "需要先导入 Embedding 模型和 Main 模型",
            )
            !embedDeployed -> AiSearchCapabilityDecision(allowed = false, toast = "需要先导入 Embedding 模型")
            else -> AiSearchCapabilityDecision(allowed = false, toast = "需要先导入 Main 模型")
        }
    }
}

fun downgradeOnDeviceAfterUndeploy(
    currentOnDevice: Boolean,
    variant: AiSearchSetting,
    embedDeployed: Boolean,
    mainDeployed: Boolean,
): Boolean {
    if (!currentOnDevice) return false
    return !canSelectOnDeviceAiSearch(variant, embedDeployed, mainDeployed).allowed
}

fun aiSearchOnDeviceVariantLabel(setting: AiSearchSetting): String = when (setting) {
    AiSearchSetting.EMBEDDING -> "Embedding"
    AiSearchSetting.EMBEDDING_PLUS_MAIN -> "Embedding 和 Main"
    AiSearchSetting.CLOUD -> "云端"
}

fun parseAiSearchOnDeviceVariant(raw: String?): AiSearchSetting = when (raw) {
    "embedding_plus_main" -> AiSearchSetting.EMBEDDING_PLUS_MAIN
    "embedding" -> AiSearchSetting.EMBEDDING
    else -> AiSearchSetting.EMBEDDING
}

fun persistAiSearchOnDeviceVariant(setting: AiSearchSetting): String = when (setting) {
    AiSearchSetting.EMBEDDING_PLUS_MAIN -> "embedding_plus_main"
    else -> "embedding"
}
