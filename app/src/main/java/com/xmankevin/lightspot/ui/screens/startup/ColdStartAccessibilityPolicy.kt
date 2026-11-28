package com.xmankevin.lightspot.ui.screens.startup

/**
 * 冷启动壳无障碍与进度展示策略：阶段变化才 live 播报；百分比仅在进度条聚焦时可读。
 */
object ColdStartAccessibilityPolicy {
    const val MIN_ACTION_SIZE_DP = 48
    const val BRAND_CONTENT_DESCRIPTION = "聚光灯"

    fun shouldLiveAnnouncePhase(previousPhase: String?, newPhase: String): Boolean {
        if (newPhase.isBlank()) return false
        return previousPhase != newPhase
    }

    fun progressBarDescription(percent: Int): String = "升级进度 $percent%"

    fun liveAnnouncement(phaseLabel: String): String = phaseLabel

    fun quantityLabel(completedUnits: Int, totalUnits: Int): String =
        "已处理 $completedUnits / 总量 $totalUnits"

    fun isReduceMotion(animatorDurationScale: Float): Boolean = animatorDurationScale == 0f

    fun shouldShowProgressChrome(phase: String, failed: Boolean): Boolean {
        if (failed) return true
        return phase == "Running" || phase == "Validating" || phase == "Cleaning"
    }
}
