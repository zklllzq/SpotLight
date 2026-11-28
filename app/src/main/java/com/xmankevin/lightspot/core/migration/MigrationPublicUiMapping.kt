package com.xmankevin.lightspot.core.migration

/**
 * [MigrationProgressTracker] 快照 → 升级页 / 导入弹窗的 [MigrationPublicUi] 纯映射；
 * 由 [VersionAwareMigrationEngine] 在发布 UI 时调用，不持有状态。
 */

internal fun MigrationProgressTracker.publicMessage(): String =
    when (val s = state) {
        is MigrationUiState.Planning -> s.label
        is MigrationUiState.Running -> s.label
        is MigrationUiState.Validating -> s.label
        is MigrationUiState.Cleaning -> s.label
        is MigrationUiState.Succeeded -> ""
        is MigrationUiState.Failed -> s.message
        MigrationUiState.Idle -> ""
    }

internal fun MigrationProgressTracker.runningPublicUi(
    blocking: Boolean,
    message: String,
    showProgressChrome: Boolean,
    runId: String?,
): MigrationPublicUi =
    MigrationPublicUi(
        blockingHome = blocking && state !is MigrationUiState.Succeeded,
        percent = overallPercent,
        message = message,
        phase = state.phaseName,
        failed = state is MigrationUiState.Failed,
        completedUnits = completedUnits,
        totalUnits = totalUnits,
        showProgressChrome = showProgressChrome,
        runId = runId,
    )

internal fun succeededPublicUi(runId: String?): MigrationPublicUi =
    MigrationPublicUi(
        blockingHome = false,
        percent = 100,
        message = "",
        phase = "Succeeded",
        showProgressChrome = false,
        runId = runId,
    )

internal fun MigrationProgressTracker.failedPublicUi(
    kind: MigrationFailureKind,
    message: String,
    runId: String?,
): MigrationPublicUi =
    MigrationPublicUi(
        blockingHome = true,
        percent = overallPercent,
        message = ColdStartMigrationFailurePolicy.userMessage(kind),
        detail = ColdStartMigrationFailurePolicy.detail(message, kind).orEmpty(),
        phase = "Failed",
        failed = true,
        failureKind = kind,
        canRetry = kind == MigrationFailureKind.RECOVERABLE || kind == MigrationFailureKind.STALL,
        completedUnits = completedUnits,
        totalUnits = totalUnits,
        showProgressChrome = true,
        runId = runId,
    )
