package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.core.migration.ColdStartMigrationFailurePolicy
import com.xmankevin.lightspot.core.migration.MigrationFailureKind
import com.xmankevin.lightspot.core.migration.MigrationPublicUi
import com.xmankevin.lightspot.core.migration.MigrationRunningUserMessage

/**
 * Debug调试页「升级页预览」假数据。只喂 [com.xmankevin.lightspot.ui.screens.startup.DatabaseUpgradeScreen] 看布局，禁止接引擎 / 写账本。
 */
internal object DatabaseUpgradeDebugPreview {
    val inProgress = MigrationPublicUi(
        blockingHome = true,
        percent = 42,
        message = MigrationRunningUserMessage,
        phase = "Running",
        failed = false,
        canRetry = false,
        completedUnits = 3,
        totalUnits = 8,
        showProgressChrome = true,
        runId = "debug-upgrade-ui-preview",
    )
    val failedRetry = failedPreview(
        kind = MigrationFailureKind.RECOVERABLE,
        canRetry = true,
    )
    val failedStall = failedPreview(
        kind = MigrationFailureKind.STALL,
        canRetry = true,
    )
    val failedPermanent = failedPreview(
        kind = MigrationFailureKind.PERMANENT,
        canRetry = false,
    )
    val failedInsufficientSpace = failedPreview(
        kind = MigrationFailureKind.INSUFFICIENT_SPACE,
        canRetry = false,
    )

    private fun failedPreview(
        kind: MigrationFailureKind,
        canRetry: Boolean,
    ) = MigrationPublicUi(
        blockingHome = true,
        percent = 42,
        message = ColdStartMigrationFailurePolicy.userMessage(kind),
        phase = "Failed",
        failed = true,
        failureKind = kind,
        canRetry = canRetry,
        completedUnits = 3,
        totalUnits = 8,
        showProgressChrome = true,
        runId = "debug-upgrade-ui-preview",
    )
}
