package com.xmankevin.lightspot.data.insight.triage
enum class HomeFeedListMode {
    ORDINARY,
    AI,
}

const val HOME_FEED_LIST_MODE_AI_VALUE = "ai"
const val HOME_FEED_LIST_MODE_ORDINARY_VALUE = "ordinary"

/** 无键或未知值默认普通列表，禁止默认进 AI。 */
fun parseHomeFeedListMode(stored: String?): HomeFeedListMode {
    val value = stored?.trim().orEmpty()
    if (value.equals(HOME_FEED_LIST_MODE_AI_VALUE, ignoreCase = true)) {
        return HomeFeedListMode.AI
    }
    return HomeFeedListMode.ORDINARY
}

fun HomeFeedListMode.toStorageValue(): String? = when (this) {
    HomeFeedListMode.AI -> HOME_FEED_LIST_MODE_AI_VALUE
    HomeFeedListMode.ORDINARY -> null
}

/** 配置导出必须写明两种值，导入方才能把对端的 AI 模式改回普通；读回走 [parseHomeFeedListMode]。 */
fun HomeFeedListMode.exportValue(): String = toStorageValue() ?: HOME_FEED_LIST_MODE_ORDINARY_VALUE

/** 能力未开时列表只能是普通模式，禁止停在 AI 分流列表。 */
fun HomeFeedListMode.orOrdinaryIfDisabled(capabilityEnabled: Boolean): HomeFeedListMode =
    if (capabilityEnabled) this else HomeFeedListMode.ORDINARY
