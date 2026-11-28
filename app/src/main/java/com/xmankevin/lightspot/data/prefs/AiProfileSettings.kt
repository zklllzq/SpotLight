package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
enum class AiProfileDebounceTier(val debounceMs: Long) {
    IMMEDIATE(0L),
    STANDARD(30_000L),
    POWER_SAVE(300_000L),
    MANUAL_ONLY(Long.MAX_VALUE),
}

enum class AiProfileDailyCapTier(val maxAutoIncrementsPerDay: Int?) {
    UNLIMITED(null),
    LOOSE(5),
    STANDARD(3),
    MINIMAL(1),
}

data class AiProfileSettingsSnapshot(
    val debounceTier: AiProfileDebounceTier = AiProfileDebounceTier.STANDARD,
    val dailyCapTier: AiProfileDailyCapTier = AiProfileDailyCapTier.STANDARD,
    val autoIncrementsToday: Int = 0,
) {
    val debounceMs: Long get() = debounceTier.debounceMs

    companion object {
        fun default() = AiProfileSettingsSnapshot()
    }
}

fun AiProfileRefreshTrigger.isProfileRefreshCapExempt(): Boolean = when (this) {
    AiProfileRefreshTrigger.ManualRefresh,
    AiProfileRefreshTrigger.DailyBeforeInboxTriage,
    AiProfileRefreshTrigger.FullAfterClassification,
    AiProfileRefreshTrigger.AfterCleanup,
    -> true
    else -> false
}

fun shouldBlockAutoProfileRefreshForSettings(
    trigger: AiProfileRefreshTrigger,
    settings: AiProfileSettingsSnapshot,
): Boolean {
    if (trigger.isProfileRefreshCapExempt()) return false
    if (settings.debounceTier == AiProfileDebounceTier.MANUAL_ONLY) return true
    val cap = settings.dailyCapTier.maxAutoIncrementsPerDay ?: return false
    return settings.autoIncrementsToday >= cap
}

/** 当日自动增量刷新已达用户设定上限（「不限」档位恒为 false）。 */
fun isAiProfileDailyCapExhausted(settings: AiProfileSettingsSnapshot): Boolean {
    val cap = settings.dailyCapTier.maxAutoIncrementsPerDay ?: return false
    return settings.autoIncrementsToday >= cap
}

fun AiProfileDebounceTier.displayLabel(): String = when (this) {
    AiProfileDebounceTier.IMMEDIATE -> "立即"
    AiProfileDebounceTier.STANDARD -> "标准（30 秒）"
    AiProfileDebounceTier.POWER_SAVE -> "省电（5 分钟）"
    AiProfileDebounceTier.MANUAL_ONLY -> "仅手动"
}

fun AiProfileDailyCapTier.displayLabel(): String = when (this) {
    AiProfileDailyCapTier.UNLIMITED -> "不限"
    AiProfileDailyCapTier.LOOSE -> "宽松（5 次/日）"
    AiProfileDailyCapTier.STANDARD -> "标准（3 次/日）"
    AiProfileDailyCapTier.MINIMAL -> "最少（1 次/日）"
}
