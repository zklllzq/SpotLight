package com.xmankevin.lightspot.core.migration

/**
 * 冷启动单一表面：检查未结束不得组首页；检查阶段不得展示升级页。
 * 升级页 chrome 仅 Running / Validating / Cleaning / Failed；
 * 一旦已经展示过升级页，重试期的 Planning 也必须留在升级页，禁止拆掉后再组一次。
 */
enum class ColdStartSurface {
    HOLD_SPLASH,
    UPGRADE,
    HOME,
}

object ColdStartHomeGate {
    fun surface(
        showProgressChrome: Boolean,
        failed: Boolean,
        blockingHome: Boolean,
        phase: String,
        terminalSuccess: Boolean,
    ): ColdStartSurface = when {
        failed || showProgressChrome -> ColdStartSurface.UPGRADE
        terminalSuccess -> ColdStartSurface.HOME
        phase == "Succeeded" && !blockingHome -> ColdStartSurface.HOME
        else -> ColdStartSurface.HOLD_SPLASH
    }

    fun shouldShowUpgradeChrome(state: MigrationUiState, latched: Boolean): Boolean = when (state) {
        is MigrationUiState.Failed,
        is MigrationUiState.Running,
        is MigrationUiState.Validating,
        is MigrationUiState.Cleaning,
        -> true
        is MigrationUiState.Planning -> latched
        MigrationUiState.Idle,
        MigrationUiState.Succeeded,
        -> false
    }
}
